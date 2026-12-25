// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package engine

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"runtime/debug"
	"strconv"
	"sync"

	"github.com/AFK-in-RL/tsubasa/relay"
	"github.com/AFK-in-RL/tsubasa/tun"
	"github.com/sagernet/gvisor/pkg/buffer"
	"github.com/sagernet/gvisor/pkg/tcpip"
	"github.com/sagernet/gvisor/pkg/tcpip/adapters/gonet"
	"github.com/sagernet/gvisor/pkg/tcpip/header"
	"github.com/sagernet/gvisor/pkg/tcpip/link/channel"
	"github.com/sagernet/gvisor/pkg/tcpip/network/ipv4"
	"github.com/sagernet/gvisor/pkg/tcpip/stack"
	"github.com/sagernet/gvisor/pkg/tcpip/transport/tcp"
	"github.com/sagernet/gvisor/pkg/waiter"
)

const (
	streamStackNIC      = 1
	streamStackFlows    = 512
	streamStackMTU      = 1380
	streamStackRecvBuf  = 6 << 20
	streamNetTxQueueCap = 512
)

// tcpStreamRouter is a PacketRouter for the tsubasa TUN client. It takes IPv4
// TCP packets out of the packet-mode path, terminates them in a small gVisor
// TCP stack, and carries every connection over tsubasa streams to the server
// (which must run with -streams). UDP, ICMP and anything else stays on the
// original packet-mode path. If the server did not negotiate CapStream, every
// packet is passed through unchanged and the app behaves exactly as before.
type tcpStreamRouter struct {
	dev    *tun.Device
	client *relay.Client
	logf   func(string, ...any)

	ctx    context.Context
	cancel context.CancelFunc
	stack  *stack.Stack
	ep     *channel.Endpoint
	flows  chan struct{}
	wg     sync.WaitGroup
	once   sync.Once
}

func newTCPStreamRouter(dev *tun.Device, mtu int, logf func(string, ...any)) (*tcpStreamRouter, error) {
	if mtu < 576 || mtu > 9000 {
		mtu = streamStackMTU
	}
	if logf == nil {
		logf = func(string, ...any) {}
	}

	st := stack.New(stack.Options{
		NetworkProtocols:   []stack.NetworkProtocolFactory{ipv4.NewProtocol},
		TransportProtocols: []stack.TransportProtocolFactory{tcp.NewProtocol},
	})
	ep := channel.New(streamNetTxQueueCap, uint32(mtu), "")
	ok := false
	defer func() {
		if !ok {
			ep.Close()
			st.Close()
		}
	}()
	if err := st.CreateNIC(streamStackNIC, ep); err != nil {
		return nil, fmt.Errorf("streams stack: create NIC: %s", err)
	}
	// The TUN carries packets for arbitrary destinations. Answer as a stack
	// local to every IPv4 address, as the packet-mode path does.
	if err := st.SetPromiscuousMode(streamStackNIC, true); err != nil {
		return nil, fmt.Errorf("streams stack: promiscuous mode: %s", err)
	}
	if err := st.SetSpoofing(streamStackNIC, true); err != nil {
		return nil, fmt.Errorf("streams stack: spoofing: %s", err)
	}
	st.SetRouteTable([]tcpip.Route{{Destination: header.IPv4EmptySubnet, NIC: streamStackNIC}})

	sack := tcpip.TCPSACKEnabled(true)
	cc := tcpip.CongestionControlOption("cubic")
	moderate := tcpip.TCPModerateReceiveBufferOption(true)
	rcv := tcpip.TCPReceiveBufferSizeRangeOption{
		Min:     4096,
		Default: streamStackRecvBuf,
		Max:     streamStackRecvBuf,
	}
	for _, opt := range []tcpip.SettableTransportProtocolOption{&sack, &cc, &moderate, &rcv} {
		if err := st.SetTransportProtocolOption(tcp.ProtocolNumber, opt); err != nil {
			return nil, fmt.Errorf("streams stack: TCP option: %s", err)
		}
	}

	ctx, cancel := context.WithCancel(context.Background())
	r := &tcpStreamRouter{
		dev:    dev,
		logf:   logf,
		ctx:    ctx,
		cancel: cancel,
		stack:  st,
		ep:     ep,
		flows:  make(chan struct{}, streamStackFlows),
	}
	fwd := tcp.NewForwarder(st, 0, streamStackFlows, r.onFlow)
	st.SetTransportProtocolHandler(tcp.ProtocolNumber, fwd.HandlePacket)
	ok = true
	r.wg.Add(1)
	go r.pump()
	return r, nil
}

// SetClient wires the relay client after it has been constructed. It must be
// called before the client starts, so no connection can race this assignment.
func (r *tcpStreamRouter) SetClient(client *relay.Client) { r.client = client }

// RouteOutbound is the relay.PacketRouter hook. Returning false removes the
// packet from the packet-mode tunnel after handing it to the TCP stack.
func (r *tcpStreamRouter) RouteOutbound(pkt []byte) bool {
	if r.client == nil || !r.client.StreamsAvailable() {
		return true
	}
	if len(pkt) < 20 || pkt[0]>>4 != 4 || pkt[9] != 6 {
		return true
	}
	// Fragmented TCP is rare on a TUN with a sane MTU; leave it on the packet
	// path so a flow never gets split between the stack and packet mode.
	if pkt[6]&0x3f != 0 || pkt[7] != 0 {
		return true
	}
	r.inject(pkt)
	return false
}

// RouteInbound deliberately leaves all packet-mode replies to the original
// path. Stream replies are handled inside the stream connection itself.
func (r *tcpStreamRouter) RouteInbound(pkt []byte) bool { return true }

func (r *tcpStreamRouter) inject(pkt []byte) {
	// tunApp reuses its read buffer, so hand gVisor a private copy.
	data := append([]byte(nil), pkt...)
	pkb := stack.NewPacketBuffer(stack.PacketBufferOptions{Payload: buffer.MakeWithData(data)})
	r.ep.InjectInbound(header.IPv4ProtocolNumber, pkb)
	pkb.DecRef()
}

// pump writes packets generated by the userspace TCP stack back to the TUN.
// The same device is also written by packet-mode replies; os.File serializes
// the individual writes.
func (r *tcpStreamRouter) pump() {
	defer r.wg.Done()
	defer func() {
		if rec := recover(); rec != nil {
			r.logf("TCP stack pump panic: %v\n%s", rec, debug.Stack())
		}
	}()
	for {
		pkb := r.ep.ReadContext(r.ctx)
		if pkb == nil {
			return
		}
		buf := pkb.ToBuffer()
		pkt := buf.Flatten()
		_, err := r.dev.Write(pkt)
		buf.Release()
		pkb.DecRef()
		if err != nil {
			r.logf("TCP stack -> TUN: %v", err)
			return
		}
	}
}

func (r *tcpStreamRouter) onFlow(req *tcp.ForwarderRequest) {
	defer func() {
		if rec := recover(); rec != nil {
			r.logf("TCP stream request panic: %v\n%s", rec, debug.Stack())
		}
	}()
	select {
	case r.flows <- struct{}{}:
	default:
		req.Complete(true)
		return
	}
	// Capture the four-tuple before Complete releases the request segment:
	// ForwarderRequest.ID dereferences the segment that Complete clears.
	id := req.ID()
	target := net.JoinHostPort(id.LocalAddress.String(), strconv.Itoa(int(id.LocalPort)))
	var wq waiter.Queue
	ep, err := req.CreateEndpoint(&wq)
	if err != nil {
		<-r.flows
		req.Complete(true)
		return
	}
	req.Complete(false)
	r.wg.Add(1)
	go func() {
		defer r.wg.Done()
		defer func() { <-r.flows }()
		local := gonet.NewTCPConn(&wq, ep)
		defer local.Close()
		if r.client == nil {
			return
		}
		stream, err := r.client.OpenStream(target)
		if err != nil {
			r.logf("TCP stream %s: %v", target, err)
			return
		}
		defer stream.Close()
		r.proxy(local, stream)
	}()
}

// proxy copies both directions and propagates half-close. Cancelling the router
// closes both endpoints so Close does not wait for an idle flow.
func (r *tcpStreamRouter) proxy(local, stream net.Conn) {
	stop := context.AfterFunc(r.ctx, func() {
		_ = local.Close()
		_ = stream.Close()
	})
	defer stop()
	done := make(chan struct{}, 2)
	half := func(dst, src net.Conn) {
		if _, err := io.Copy(dst, src); err != nil && !errors.Is(err, net.ErrClosed) {
			_ = dst.Close()
			_ = src.Close()
		} else if cw, ok := dst.(interface{ CloseWrite() error }); ok {
			_ = cw.CloseWrite()
		} else {
			_ = dst.Close()
		}
		done <- struct{}{}
	}
	go half(stream, local)
	go half(local, stream)
	<-done
	<-done
}

func (r *tcpStreamRouter) Close() {
	r.once.Do(func() {
		r.cancel()
		r.ep.Close()
		r.stack.Close()
		r.wg.Wait()
	})
}
