// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

//go:build android

// Package tun on Android wraps the TUN file descriptor created by
// android.net.VpnService. VpnService owns routing and addressing; this file
// only turns its detached descriptor into a non-blocking packet device.

package tun

import (
	"errors"
	"os"
	"time"

	"golang.org/x/sys/unix"
)

// errAndroidOpen is returned by Open on Android. There is no global tun device
// name to attach to; the VPN service's descriptor must be supplied via OpenFD.
var errAndroidOpen = errors.New("tun: use OpenFD on Android (VpnService TUN descriptor)")

// Device is a VpnService TUN descriptor with Read/Write/Deadline semantics.
type Device struct {
	f *os.File
}

// OpenFD takes ownership of fd. The caller must not close fd after OpenFD
// succeeds; Device.Close closes it.
func OpenFD(fd int) (*Device, error) {
	if err := unix.SetNonblock(fd, true); err != nil {
		_ = unix.Close(fd)
		return nil, err
	}
	return &Device{f: os.NewFile(uintptr(fd), "vpn-tun")}, nil
}

// Open exists to keep the package API uniform; Android callers use OpenFD.
func Open(string) (*Device, error) { return nil, errAndroidOpen }

// Name is synthetic on Android; VpnService configures the interface.
func (d *Device) Name() string { return "vpn-tun" }

func (d *Device) Read(p []byte) (int, error) { return d.f.Read(p) }

// More reads one packet if one is already there, without waiting. VpnService
// hands us a non-blocking descriptor, so unix.Read reports EAGAIN when empty.
func (d *Device) More(p []byte) (int, bool) {
	n, err := unix.Read(int(d.f.Fd()), p)
	if err != nil || n <= 0 {
		return 0, false
	}
	return n, true
}
func (d *Device) Write(p []byte) (int, error) { return d.f.Write(p) }

func (d *Device) SetReadDeadline(t time.Time) error { return d.f.SetReadDeadline(t) }

func (d *Device) Close() error { return d.f.Close() }
