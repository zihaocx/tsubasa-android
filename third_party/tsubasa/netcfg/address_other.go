// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

//go:build !windows

package netcfg

import (
	"net"
	"net/netip"
)

// addrsOf are the addresses of the interface name.
func addrsOf(name string) (list []netip.Addr) {
	if ifc, err := net.InterfaceByName(name); err == nil {
		for _, p := range netsOf(ifc) {
			list = append(list, p.Addr().Unmap())
		}
	}
	return list
}

// netsBut are the networks that the interfaces are on, of those that are up, but for name's.
func netsBut(name string) (list []netip.Prefix) {
	ifaces, _ := net.Interfaces()
	for _, ifc := range ifaces {
		if ifc.Name != name && ifc.Flags&net.FlagUp != 0 {
			list = append(list, netsOf(&ifc)...)
		}
	}
	return list
}

func netsOf(ifc *net.Interface) (list []netip.Prefix) {
	addrs, _ := ifc.Addrs()
	for _, on := range addrs {
		if p, err := netip.ParsePrefix(on.String()); err == nil {
			list = append(list, p)
		}
	}
	return list
}
