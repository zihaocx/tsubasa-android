// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

//go:build !linux

package netcfg

// Reckons is Linux's.
func Reckons() bool { return true }
