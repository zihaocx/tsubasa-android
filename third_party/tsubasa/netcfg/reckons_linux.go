// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package netcfg

import (
	"unsafe"

	"golang.org/x/sys/unix"
)

// Reckons says whether the cards that this machine goes out by reckon the checksums of what it sends. Where one does not Linux gets them
// wrong, from 6.11 on, for datagrams that it is given as one message, to cut up, and that leave by another port than the socket's, as
// the ports that no program has do (ServerRules): whoever they are for throws them away.
func Reckons() bool {
	for _, route := range []func() (gw, card string, err error){DefaultRoute, defaultRoute6} {
		if _, card, err := route(); err == nil && card != "" && !reckons(card) {
			return false
		}
	}
	return true
}

// reckons is that of one card, by IPv4 and by IPv6; one that does not say so is taken to.
func reckons(card string) bool {
	const any, four, six = 1 << 3, 1 << 1, 1 << 4                                               // NETIF_F_HW_CSUM, _IP_CSUM and _IPV6_CSUM
	says := struct{ cmd, size, available, requested, active, never uint32 }{cmd: 0x3a, size: 1} // ETHTOOL_GFEATURES, the first 32
	ask := struct {
		name [unix.IFNAMSIZ]byte
		says unsafe.Pointer
		_    [16]byte
	}{says: unsafe.Pointer(&says)}
	copy(ask.name[:unix.IFNAMSIZ-1], card)
	fd, err := unix.Socket(unix.AF_INET, unix.SOCK_DGRAM|unix.SOCK_CLOEXEC, 0)
	if err != nil {
		return true
	}
	defer unix.Close(fd)
	if _, _, no := unix.Syscall(unix.SYS_IOCTL, uintptr(fd), unix.SIOCETHTOOL, uintptr(unsafe.Pointer(&ask))); no != 0 {
		return true
	}
	return says.active&(any|four) != 0 && says.active&(any|six) != 0
}
