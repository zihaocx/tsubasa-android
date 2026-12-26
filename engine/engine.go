// Package engine is the Android bridge around the tsubasa VPN client.
//
// It is deliberately thin: connection setup, packet I/O, FEC, calibration and
// re-handshakes all live in the vendored tsubasa package. The only Android
// specific pieces are the VpnService TUN descriptor (tun.OpenFD), the socket
// protection callback, and lifecycle/status callbacks to Kotlin.
package engine

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"net"
	"net/netip"
	"runtime/debug"
	"strings"
	"sync"
	"syscall"
	"time"

	"github.com/AFK-in-RL/tsubasa/crypto"
	"github.com/AFK-in-RL/tsubasa/relay"
	"github.com/AFK-in-RL/tsubasa/tun"
	"github.com/AFK-in-RL/tsubasa/version"
)

// Protector is implemented on the Java side by the VpnService. It must call
// VpnService.protect(fd) for every wire socket before the socket connects.
type Protector interface {
	Protect(fd int) bool
}

// Events receives connection state changes and engine log lines. Calls may come
// from any goroutine and should post to the UI thread themselves if needed.
type Events interface {
	OnState(state string)
	OnLog(line string)
}

type Config struct {
	Name             string   `json:"name"`
	Servers          []string `json:"servers"`
	Password         string   `json:"password"`
	FEC              bool     `json:"fec"`
	FECGen           int      `json:"fecGen"`
	FECMin           int      `json:"fecMin"`
	FECTarget        float64  `json:"fecTarget"`
	HARQ             bool     `json:"harq"`
	Paths            int      `json:"paths"`
	Obfs             bool     `json:"obfs"`
	ObfsPrefix       string   `json:"obfsPrefix"`
	Look             string   `json:"look"`
	LookName         string   `json:"lookName"`
	Transport        string   `json:"transport"`
	WireMtu          int      `json:"wireMtu"`
	Reorder          bool     `json:"reorder"`
	KeepaliveSeconds int      `json:"keepaliveSeconds"`
	HopSeconds       int      `json:"hopSeconds"`
	TunMtu           int      `json:"tunMtu"`
	TunAddr          string   `json:"tunAddr"`
	TunAddr6         string   `json:"tunAddr6"`
	BlockIPv6        bool     `json:"blockIPv6"`
	Calibrate        bool     `json:"calibrate"`
	PMTU             bool     `json:"pmtu"`
}

type session struct {
	cancel    context.CancelFunc
	dev       *tun.Device
	client    *relay.Client
	closeOnce sync.Once
}

func (s *session) closeDevice() {
	s.closeOnce.Do(func() {
		if s.dev != nil {
			_ = s.dev.Close()
		}
	})
}

var (
	sessionMu sync.Mutex
	current   *session
)

// Start opens the VpnService TUN descriptor and runs the tsubasa tunnel. It
// blocks until the tunnel stops or fails. Call it from a background thread.
func Start(configJSON string, tunFD int, protector Protector, events Events) (retErr error) {
	defer func() {
		if r := recover(); r != nil {
			msg := fmt.Sprintf("engine panic: %v", r)
			eventLog(events, msg+"\n"+string(debug.Stack()))
			eventState(events, "error")
			retErr = fmt.Errorf("%s", msg)
		}
	}()
	dev, err := tun.OpenFD(tunFD)
	if err != nil {
		return fmt.Errorf("adopt TUN descriptor: %w", err)
	}
	ctx, cancel := context.WithCancel(context.Background())
	s := &session{cancel: cancel, dev: dev}
	defer func() {
		cancel()
		s.closeDevice()
		sessionMu.Lock()
		if current == s {
			current = nil
		}
		sessionMu.Unlock()
	}()

	// Register the cancellable session before the expensive PSK derivation and
	// before handshake. Stop() must be able to cancel a start still in progress.
	sessionMu.Lock()
	if current != nil {
		sessionMu.Unlock()
		return errors.New("tsubasa engine is already running")
	}
	current = s
	sessionMu.Unlock()

	var cfg Config
	if err := json.Unmarshal([]byte(configJSON), &cfg); err != nil {
		return fmt.Errorf("invalid config JSON: %w", err)
	}
	if strings.TrimSpace(cfg.Password) == "" {
		return errors.New("password is required")
	}
	if len(cfg.Servers) == 0 {
		return errors.New("at least one server is required")
	}
	if cfg.Paths < 1 || cfg.Paths > crypto.MaxPaths {
		cfg.Paths = 1
	}
	if cfg.FECGen <= 0 || cfg.FECGen > 255 {
		cfg.FECGen = 16
	}
	if cfg.WireMtu < 576 || cfg.WireMtu > 9000 {
		cfg.WireMtu = 1452
	}
	if cfg.TunMtu < 576 || cfg.TunMtu > 9000 {
		cfg.TunMtu = 1380
	}
	if cfg.KeepaliveSeconds <= 0 {
		cfg.KeepaliveSeconds = 15
	}
	if cfg.Transport == "" {
		cfg.Transport = "udp"
	}
	if cfg.Transport != "udp" {
		return fmt.Errorf("android engine currently supports udp transport only, got %q", cfg.Transport)
	}
	if cfg.ObfsPrefix == "" {
		cfg.ObfsPrefix = "none"
	}
	switch cfg.Look {
	case "":
	case "quic":
		if cfg.Obfs {
			return errors.New("relay: QUIC look cannot be combined with obfs")
		}
		if strings.TrimSpace(cfg.LookName) == "" {
			return errors.New("relay: QUIC look needs lookName")
		}
	default:
		return fmt.Errorf("relay: invalid look %q", cfg.Look)
	}

	servers, err := parseServers(cfg.Servers)
	if err != nil {
		return err
	}
	policy, err := relay.ParsePolicy("auto")
	if err != nil {
		return err
	}

	// TCP flows are terminated in a userspace stack and carried as tsubasa
	// streams when the server negotiates CapStream (-streams). When it does
	// not, the router passes TCP back to the original packet-mode tunnel.
	streamRouter, err := newTCPStreamRouter(dev, cfg.TunMtu, func(format string, args ...any) {
		eventLog(events, fmt.Sprintf(format, args...))
	})
	if err != nil {
		return err
	}
	defer streamRouter.Close()

	relayCfg := relay.Config{
		PSK:       crypto.DerivePSK(cfg.Password),
		MaxWire:   cfg.WireMtu,
		Policy:    policy,
		Calibrate: cfg.Calibrate,
		FEC: relay.FECConfig{
			Enabled:        cfg.FEC,
			MaxGen:         cfg.FECGen,
			MinRedundancy:  cfg.FECMin,
			ResidualTarget: cfg.FECTarget,
			HARQ:           cfg.HARQ,
		},
		Obfs:       cfg.Obfs,
		ObfsPrefix: cfg.ObfsPrefix,
		Look:       cfg.Look,
		LookName:   cfg.LookName,
		Transport:  "udp",
		Reorder:    cfg.Reorder,
		Router:     streamRouter,
		Paths:      cfg.Paths,
		Hop:        time.Duration(cfg.HopSeconds) * time.Second,
		BlockIPv6:  cfg.BlockIPv6,
		Inner:      innerPrefixes(cfg.TunAddr, cfg.TunAddr6),
		Control:    protectControl(protector),
		Logger:     eventLogger(events),
	}
	relayCfg.Calib.DiscoverMTU = cfg.PMTU
	if err := relayCfg.Validate(); err != nil {
		return err
	}

	if err := ctx.Err(); err != nil {
		return err
	}
	eventLog(events, "connecting to "+strings.Join(cfg.Servers, ", "))

	client := relay.NewTunClient(dev, servers, relayCfg, time.Duration(cfg.KeepaliveSeconds)*time.Second)
	streamRouter.SetClient(client)
	sessionMu.Lock()
	if current == s {
		s.client = client
	}
	sessionMu.Unlock()
	started := make(chan error, 1)
	go func() {
		started <- client.Start(ctx)
	}()

	select {
	case err := <-started:
		if err != nil {
			eventLog(events, "start failed: "+err.Error())
			eventState(events, "error")
			return err
		}
	case <-ctx.Done():
		eventState(events, "disconnected")
		return nil
	case <-time.After(30 * time.Second):
		cancel()
		s.closeDevice()
		eventLog(events, "handshake timeout after 30s")
		eventState(events, "error")
		return errors.New("handshake timeout after 30s")
	}

	eventState(events, "connected")
	if client.StreamsAvailable() {
		eventLog(events, "TCP streams mode enabled")
	} else {
		eventLog(events, "server -streams off: TCP stays in packet mode")
	}
	<-ctx.Done()
	eventState(events, "disconnected")
	return nil
}

// Stop asks the running tunnel to stop. It is safe to call at any time.
func Stop() {
	sessionMu.Lock()
	s := current
	sessionMu.Unlock()
	if s == nil {
		return
	}
	s.cancel()
	s.closeDevice()
}

// Version returns the tsubasa engine and wire-protocol version.
func Version() string {
	return version.Version + " wire " + fmt.Sprint(crypto.Version)
}

// Stats returns a small JSON snapshot for the UI: current latency and the
// cumulative application bytes carried down/up. The UI computes a rate from
// successive BytesDown values.
func Stats() string {
	sessionMu.Lock()
	s := current
	var client *relay.Client
	if s != nil {
		client = s.client
	}
	sessionMu.Unlock()
	if client == nil {
		return "{}"
	}
	st := client.Stats()
	latency := st.LastRTT
	if latency <= 0 {
		latency = st.MinRTT
	}
	type pathStat struct {
		ID          int     `json:"id"`
		Active      bool    `json:"active"`
		MinRttMs    int64   `json:"minRttMs"`
		LossPercent float64 `json:"lossPercent"`
		RateBps     int64   `json:"rateBps"`
	}
	statsPaths := client.Paths()
	paths := make([]pathStat, 0, len(statsPaths))
	activePaths := 0
	for _, p := range statsPaths {
		if p.Active {
			activePaths++
		}
		paths = append(paths, pathStat{
			ID:          int(p.ID),
			Active:      p.Active,
			MinRttMs:    p.MinRTT.Milliseconds(),
			LossPercent: p.Loss * 100,
			RateBps:     int64(p.Rate),
		})
	}
	var jitterSum time.Duration
	var jitterCount int
	for _, p := range statsPaths {
		if p.RTTVar > 0 {
			jitterSum += p.RTTVar
			jitterCount++
		}
	}
	jitter := time.Duration(0)
	if jitterCount > 0 {
		jitter = jitterSum / time.Duration(jitterCount)
	}
	out, err := json.Marshal(struct {
		LatencyMs   int64      `json:"latencyMs"`
		MinRttMs    int64      `json:"minRttMs"`
		LossPercent float64    `json:"lossPercent"`
		ActivePaths int        `json:"activePaths"`
		TotalPaths  int        `json:"totalPaths"`
		BtlBwBps    int64      `json:"btlBwBps"`
		WindowHi    int        `json:"windowHi"`
		Secured     bool       `json:"secured"`
		BytesDown   uint64     `json:"bytesDown"`
		BytesUp     uint64     `json:"bytesUp"`
		Delivered   uint64     `json:"delivered"`
		Recovered   uint64     `json:"recovered"`
		Sent        uint64     `json:"sent"`
		MaxWire     int        `json:"maxWire"`
		JitterMs    int64      `json:"jitterMs"`
		Paths       []pathStat `json:"paths"`
	}{
		LatencyMs:   latency.Milliseconds(),
		MinRttMs:    st.MinRTT.Milliseconds(),
		LossPercent: st.Loss * 100,
		ActivePaths: activePaths,
		TotalPaths:  len(statsPaths),
		BtlBwBps:    int64(st.BtlBw),
		WindowHi:    st.Window.Hi,
		Secured:     st.Secured,
		BytesDown:   st.BytesDown,
		BytesUp:     st.BytesUp,
		Delivered:   st.Delivered,
		Recovered:   st.Recovered,
		Sent:        st.Sent,
		MaxWire:     st.MaxWire,
		JitterMs:    jitter.Milliseconds(),
		Paths:       paths,
	})
	if err != nil {
		return "{}"
	}
	return string(out)
}

func parseServers(values []string) ([]*net.UDPAddr, error) {
	out := make([]*net.UDPAddr, 0, len(values))
	for _, raw := range values {
		host, port, err := net.SplitHostPort(strings.TrimSpace(raw))
		if err != nil {
			return nil, fmt.Errorf("invalid server %q: %w", raw, err)
		}
		addr, err := netip.ParseAddr(host)
		if err != nil {
			return nil, fmt.Errorf("server %q must be a resolved IP address", raw)
		}
		p, err := net.LookupPort("udp", port)
		if err != nil || p < 1 || p > 65535 {
			return nil, fmt.Errorf("invalid server port in %q", raw)
		}
		out = append(out, net.UDPAddrFromAddrPort(netip.AddrPortFrom(addr, uint16(p))))
	}
	return out, nil
}

func innerPrefixes(v4, v6 string) []netip.Prefix {
	var out []netip.Prefix
	for _, raw := range []string{v4, v6} {
		if p, err := netip.ParsePrefix(strings.TrimSpace(raw)); err == nil {
			out = append(out, netip.PrefixFrom(p.Addr(), p.Addr().BitLen()))
		}
	}
	return out
}

func protectControl(protector Protector) func(network, address string, c syscall.RawConn) error {
	return func(network, address string, c syscall.RawConn) error {
		if protector == nil {
			return errors.New("missing VpnService protector")
		}
		var ok bool
		if err := c.Control(func(fd uintptr) {
			ok = protector.Protect(int(fd))
		}); err != nil {
			return err
		}
		if !ok {
			return errors.New("VpnService.protect failed for a wire socket")
		}
		return nil
	}
}

func eventState(events Events, state string) {
	if events != nil {
		events.OnState(state)
	}
}

func eventLog(events Events, line string) {
	if events != nil {
		events.OnLog(line)
	}
}

type logWriter struct{ events Events }

func (w logWriter) Write(p []byte) (int, error) {
	if w.events != nil {
		w.events.OnLog(strings.TrimRight(string(p), "\r\n"))
	}
	return len(p), nil
}

func eventLogger(events Events) *log.Logger {
	if events == nil {
		return nil
	}
	return log.New(logWriter{events: events}, "", 0)
}
