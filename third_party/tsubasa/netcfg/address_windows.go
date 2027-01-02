// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package netcfg

import (
	"net/netip"
	"unsafe"

	"golang.org/x/sys/windows"
)

// winAddrs has each see one after the other of this machine's addresses. (Go's own list of them comes with the gateways, for which Windows goes through
// its whole table of routes: with 32,000 in it, as the networks of some lists come to, each took a third of a second.)
func winAddrs(family uint16, each func(a netip.Addr, row *windows.MibUnicastIpAddressRow)) {
	var table *windows.MibUnicastIpAddressTable
	if err := windows.GetUnicastIpAddressTable(family, &table); err != nil {
		return
	}
	defer windows.FreeMibTable(unsafe.Pointer(table))
	rows := unsafe.Slice(&table.Table[0], table.NumEntries)
	for i := range rows {
		if a, ok := addrOf((*windows.RawSockaddrInet)(unsafe.Pointer(&rows[i].Address))); ok {
			each(a, &rows[i])
		}
	}
}

// addrsOf are the addresses of the interface name.
func addrsOf(name string) (list []netip.Addr) {
	idx := winInterfaceIndex(name)
	winAddrs(windows.AF_UNSPEC, func(a netip.Addr, row *windows.MibUnicastIpAddressRow) {
		if row.InterfaceIndex == idx {
			list = append(list, a)
		}
	})
	return list
}

// netsBut are the networks that the interfaces are on, of those that are up, but for name's.
func netsBut(name string) (list []netip.Prefix) {
	but := winInterfaceIndex(name)
	_, up := winInterfaceStates()
	winAddrs(windows.AF_UNSPEC, func(a netip.Addr, row *windows.MibUnicastIpAddressRow) {
		if row.InterfaceIndex != but && up[row.InterfaceIndex] {
			list = append(list, netip.PrefixFrom(a, int(row.OnLinkPrefixLength)))
		}
	})
	return list
}
