// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

//go:build darwin

package netcfg

import (
	"cmp"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"net"
	"net/netip"
	"os"
	"path/filepath"
	"sync"

	"golang.org/x/sys/unix"
)

// macOS's own: the adapter's address (ifconfig) and DNS (networksetup). A
// Mac is a client here: there is no gateway mode.

// ribSkip says a route of the table is not one to read: a default route
// scoped to an interface, of which every interface with a gateway has one,
// is not the system's default.
func ribSkip(flags int) bool { return flags&unix.RTF_IFSCOPE != 0 }

// SetupTun gives the interface its address and MTU and brings it up. A utun
// is point-to-point: its own address stands for the peer's, and the
// address's subnet is given a route to it, as a broadcast interface has.
func SetupTun(name, addr string, mtu int) error {
	if err := validateInterfaceName(name); err != nil {
		return err
	}
	if err := ValidateMTU(mtu); err != nil {
		return err
	}
	addr, v6, err := tunAddrs4(addr)
	if err != nil {
		return err
	}
	p, err := netip.ParsePrefix(addr)
	if err != nil {
		return fmt.Errorf("netcfg: tun-addr %q: %w", addr, err)
	}
	if !p.Addr().Is4() {
		return fmt.Errorf("netcfg: tun-addr %q is not IPv4", addr)
	}
	own := p.Addr().String()
	mask := net.IP(net.CIDRMask(p.Bits(), 32)).String()
	if _, err := run("ifconfig", name, "inet", own, own, "netmask", mask, "mtu", fmt.Sprint(mtu), "up"); err != nil {
		return err
	}
	// A link-local address, without which the interface has no IPv6 and a
	// route for IPv6 cannot name it ("network is unreachable"): SinkIPv6
	// makes one. Where the system has IPv6 off, there is nothing to sink.
	_, _ = run("ifconfig", name, "inet6", "fe80::1%"+name, "prefixlen", "64")
	if v6.IsValid() {
		if _, err := run("ifconfig", bsdTun6Args(name, v6)...); err != nil {
			return err
		}
	}
	for _, net := range []netip.Prefix{p, v6} {
		if !net.IsValid() || net.Bits() == net.Addr().BitLen() {
			continue
		}
		if err := ribWrite(routeSpec{prefix: net.Masked().String(), iface: name}, false); err != nil && !errors.Is(err, unix.EEXIST) {
			return err
		}
	}
	return nil
}

// SetupGateway is not macOS's.
func SetupGateway(string, TunDevice, []uint16) (func(), error) {
	return nil, errors.New("netcfg: -gateway runs on Linux and FreeBSD")
}

// dnsJournal holds what each network service had for resolvers before
// SetupDNS set its own, until they are put back. It outlives a restart, as
// what networksetup sets does.
const dnsJournal = "/var/db/tsubasa/dns.json"

// asks is who the services are held to by this run.
var asks struct {
	sync.Mutex
	stop func()
}

// SetupDNS makes servers the resolvers of every network service that is on,
// with networksetup(8), and holds them to that. It returns a func that gives each service back what
// it had. A run that is killed leaves its resolvers set, and the journal of
// what was there before: the next run puts that back when it stops.
func SetupDNS(tunName string, servers []netip.Addr) (func(), error) {
	if len(servers) == 0 {
		return func() {}, nil
	}
	if err := validateInterfaceName(tunName); err != nil {
		return nil, err
	}
	if err := validateDNSServers(servers); err != nil {
		return nil, err
	}
	asks.Lock()
	defer asks.Unlock()
	if asks.stop != nil { // in the place of those before, with no moment without
		asks.stop()
		asks.stop = nil
	}
	m := &macDNS{run: run, had: map[string][]string{}, now: func() []string {
		b, _ := os.ReadFile(resolvConf)
		return nameservers(string(b))
	}, keep: func(had map[string][]string) {
		if had == nil {
			_ = os.Remove(dnsJournal)
			return
		}
		b, _ := json.Marshal(had)
		if err := cmp.Or(os.MkdirAll(filepath.Dir(dnsJournal), 0o755), os.WriteFile(dnsJournal, b, 0o600)); err != nil {
			log.Printf("netcfg: if this run is killed the network services keep its resolvers: %v", err)
		}
	}}
	if b, err := os.ReadFile(dnsJournal); err == nil {
		_ = json.Unmarshal(b, &m.had)
	}
	for _, s := range servers {
		m.ours = append(m.ours, s.String())
	}
	if _, err := m.take(); err != nil {
		m.back()
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	over := make(chan struct{})
	news := Changes(ctx)
	written := changes(ctx, func(changed func()) (func(context.Context), error) {
		return hearDirectory(filepath.Dir(resolvConf), changed)
	})
	either := make(chan struct{}, 1)
	go func() {
		for {
			select {
			case <-ctx.Done():
				return
			case <-news:
			case <-written:
			}
			select {
			case either <- struct{}{}:
			default:
			}
		}
	}()
	go func() { defer close(over); m.hold(ctx, either) }()
	stop := sync.OnceFunc(func() { cancel(); <-over })
	asks.stop = stop
	return func() {
		stop()
		m.back()
	}, nil
}

// resolvConf is where the system writes whom it asks, for programs that read that.
const resolvConf = "/var/run/resolv.conf"

// hearDirectory hears of each file that is made in the directory dir, or takes another's place there, as the system writes
// its resolvers.
func hearDirectory(dir string, changed func()) (func(context.Context), error) {
	var fds []int
	end := func() {
		for _, fd := range fds {
			_ = unix.Close(fd)
		}
	}
	kq, err := unix.Kqueue()
	if err != nil {
		return nil, err
	}
	fds = append(fds, kq)
	d, err := unix.Open(dir, unix.O_RDONLY|unix.O_CLOEXEC, 0)
	if err != nil {
		end()
		return nil, err
	}
	fds = append(fds, d)
	var over [2]int
	if err := unix.Pipe(over[:]); err != nil {
		end()
		return nil, err
	}
	fds = append(fds, over[0])
	for _, fd := range []int{kq, over[0], over[1]} {
		unix.CloseOnExec(fd)
	}
	var these [2]unix.Kevent_t
	unix.SetKevent(&these[0], d, unix.EVFILT_VNODE, unix.EV_ADD|unix.EV_CLEAR)
	these[0].Fflags = unix.NOTE_WRITE
	unix.SetKevent(&these[1], over[0], unix.EVFILT_READ, unix.EV_ADD)
	if _, err := unix.Kevent(kq, these[:], nil, nil); err != nil {
		end()
		_ = unix.Close(over[1])
		return nil, err
	}
	return func(ctx context.Context) {
		defer end()
		context.AfterFunc(ctx, func() { _ = unix.Close(over[1]) }) // which over[0] hears
		for {
			var got [2]unix.Kevent_t
			switch _, err := unix.Kevent(kq, nil, got[:], nil); {
			case ctx.Err() != nil:
				return
			case err == nil:
				changed()
			case err != unix.EINTR:
				return
			}
		}
	}, nil
}
