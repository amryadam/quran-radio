// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import java.time.Instant
import java.time.ZoneId

class FakeClocks(var now: String = "2026-12-24T10:00:00Z", var zone: String = "Asia/Riyadh", var elapsed: Long = 0) {
    val clocks = Clocks({ elapsed }, { Instant.parse(now) }, { ZoneId.of(zone) })
}
