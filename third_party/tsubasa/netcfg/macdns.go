// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package netcfg

import (
	"context"
	"errors"
	"log"
	"net/netip"
	"slices"
	"strings"
	"time"
)

// The macOS backend's way with networksetup(8), kept free of build tags so
// that it is tested everywhere.

// macDNS is who the network services of a Mac ask for names while a tunnel is up.
type macDNS struct {
	run  func(name string, args ...string) (string, error)
	now  func() []string               // whom the system asks
	keep func(had map[string][]string) // has it outlive this run
	ours []string
	had  map[string][]string // by service: what each had before, and is given back
}

const (
	dnsAgain = time.Second // from one time that somebody has set others to the next; it doubles while that goes on
	dnsQuiet = time.Minute
)

// take makes ours the resolvers of every service that is on, and says of how many they were not.
func (m *macDNS) take() (n int, err error) {
	list, err := m.run("networksetup", "-listallnetworkservices")
	if err != nil {
		return 0, err
	}
	for _, s := range macServices(list) {
		out, err := m.run("networksetup", "-getdnsservers", s)
		if err != nil {
			continue
		}
		is := macDNSServers(out)
		if _, ok := m.had[s]; !ok { // what somebody sets later is not noted: it would be there when they are gone
			m.had[s] = is
			m.keep(m.had)
		}
		if slices.Equal(is, m.ours) {
			continue
		}
		if err := m.set(s, m.ours); err != nil {
			return n, err
		}
		n++
	}
	if len(m.had) == 0 {
		return 0, errors.New("netcfg: networksetup lists no network service to give resolvers to")
	}
	return n, nil
}

func (m *macDNS) set(service string, to []string) error {
	if len(to) == 0 {
		to = []string{"Empty"} // none of its own: its network's
	}
	_, err := m.run("networksetup", append([]string{"-setdnsservers", service}, to...)...)
	return err
}

// back gives each service what it had.
func (m *macDNS) back() {
	for s, old := range m.had {
		_ = m.set(s, old)
	}
	m.keep(nil)
}

// hold has them ours again when the system comes to ask others, until ctx is done: by a service that is new, as an adapter that
// was plugged in has, or as another program has set them. news says when to look.
func (m *macDNS) hold(ctx context.Context, news <-chan struct{}) {
	var last time.Time
	said, pause := false, dnsAgain
	for {
		select {
		case <-ctx.Done():
			return
		case <-news:
		}
		others := m.now()
		if len(others) == 0 || slices.Equal(others, m.ours) {
			continue // there is no network, or all is well
		}
		n, err := m.take()
		switch {
		case err != nil:
			log.Printf("netcfg: the system asks %v for names, and not %v: %v", others, m.ours, err)
		case n > 0 && pause < dnsQuiet:
			log.Printf("netcfg: the system came to ask %v for names, and asks %v again", others, m.ours)
		case n == 0 && !said:
			said = true
			log.Printf("netcfg: the system asks %v for names, as another VPN has it: that goes before what is set for a network", others)
		}
		if n > 0 {
			if pause *= 2; time.Since(last) > dnsQuiet {
				pause = dnsAgain
			}
			last, pause = time.Now(), min(pause, dnsQuiet)
			select {
			case <-ctx.Done():
				return
			case <-time.After(pause):
			}
		}
	}
}

// nameservers is whom a resolv.conf names.
func nameservers(conf string) (servers []string) {
	for line := range strings.Lines(conf) {
		if f := strings.Fields(line); len(f) == 2 && f[0] == "nameserver" {
			servers = append(servers, f[1])
		}
	}
	return servers
}

// macServices is the network services that `networksetup
// -listallnetworkservices` lists and that are on: its first line is a note,
// and a service that is off has an asterisk before its name.
func macServices(out string) []string {
	var services []string
	for i, line := range strings.Split(out, "\n") {
		line = strings.TrimSpace(line)
		if i == 0 || line == "" || strings.HasPrefix(line, "*") {
			continue
		}
		services = append(services, line)
	}
	return services
}

// macDNSServers is the resolvers `networksetup -getdnsservers SERVICE`
// prints, one to a line; a service with none set of its own, which uses its
// network's, gets a sentence instead.
func macDNSServers(out string) []string {
	var servers []string
	for _, line := range strings.Split(out, "\n") {
		if a, err := netip.ParseAddr(strings.TrimSpace(line)); err == nil {
			servers = append(servers, a.String())
		}
	}
	return servers
}
