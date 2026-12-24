// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import java.time.Instant
import java.time.ZoneId

/** Every clock the app reads, so that tests can set them. */
class Clocks(
    val elapsedMs: () -> Long,   // since the car's computer started, sleep included
    val now: () -> Instant,
    val zone: () -> ZoneId,
)
