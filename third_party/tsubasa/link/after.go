// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package link

import (
	mrand "math/rand/v2"
	"slices"
	"time"

	"github.com/AFK-in-RL/tsubasa/crypto"
	"github.com/AFK-in-RL/tsubasa/internal/frame"
)

// after is a row of the scoreboard: packets that went, and are asked after (AskAfter).
type after struct {
	by   uint64    // the number of the PROBE behind them;
	of   [2]uint64 // of the 128 before it those that they are, the nearest the lowest bit
	told func(came, known bool)
}

// AskAfter returns a datagram, to go behind the sealed packets ws of one path, that has the peer say which
// of them have come (crypto.CapProbed). told is called with whether any has, once that is known, or can be no more.
func (l *Link) AskAfter(ws [][]byte, told func(came, known bool)) []byte {
	path, a := crypto.Path(ws[0]), after{told: told}
	w, by := l.askWhich(path)
	a.by = by
	for _, w := range ws {
		if d := by - 1 - crypto.NumberBefore(w, by); d < 128 {
			a.of[d/64] |= 1 << (d % 64)
		}
	}
	for q := &l.after[path]; ; {
		old, all := q.Load(), []after{a}
		if old != nil {
			all = append(all, *old...)
		}
		if q.CompareAndSwap(old, &all) {
			return w
		}
	}
}

// askWhich is a question on a path, and its number, that is answered with which of the last packets there have come.
func (l *Link) askWhich(path uint8) (w []byte, number uint64) {
	l.pmu.RLock()
	around := l.around()
	l.pmu.RUnlock()
	long := 100 + mrand.IntN(100)
	w, ctr := l.sealAs(nil, path, frame.BuildProbe(reachRun, uint16(long), long-around), frame.FlagWant, false, true, time.Now())
	return w, crypto.ParseCounter(ctr).Number
}

// toldAfter takes a report of the packets of a path up to number n, and which of the last 128 came, if it says: each of those who ask
// there is told what it says of theirs. One that does not say, of what went behind a question, says that this was lost, or the
// answer: it is asked again (probes) while it can still be told.
func (l *Link) toldAfter(path uint8, n uint64, came [2]uint64) {
	q, says := &l.after[path], came != [2]uint64{}
	over := func(a after) bool { return n >= a.by && (says || n-a.by >= 64) }
	for all := q.Load(); all != nil; all = q.Load() {
		left := slices.DeleteFunc(slices.Clone(*all), over)
		if len(left) < len(*all) {
			next := &left
			if len(left) == 0 {
				next = nil
			}
			if !q.CompareAndSwap(all, next) {
				continue
			}
		}
		for _, a := range *all {
			if over(a) {
				d := n - a.by + 1 // the lowest bit of the one is so far ahead of the other's
				a.told((came[0]>>d|came[1]<<(64-d))&a.of[0] != 0 || came[1]>>d&a.of[1] != 0, says && d <= 64)
			}
		}
		if slices.ContainsFunc(left, func(a after) bool { return n >= a.by }) {
			l.ps.mu.Lock()
			lost := n >= l.ps.send[path].askedNo
			l.ps.mu.Unlock()
			if lost {
				l.ps.toTime.Or(1 << path)
				l.By(time.Now())
			}
		}
		return
	}
}
