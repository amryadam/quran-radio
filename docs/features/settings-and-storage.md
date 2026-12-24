# Settings and storage

The driver's choices, the saved values, the count of time and data, and the event log.
Where each file lies is in [architecture.md](../architecture.md#what-is-kept-on-the-disk).

## Invariants

- The main thread never waits for the disk.
- Nothing is decided or drawn before all saved values are loaded.
- A broken file, a full disk or a lost battery never stops the app or the radio.
- There is one DataStore object for each file.
- An unknown saved name falls back to the default.
- The event log never holds an address, a token, a title, the position or a city.
- Nothing here leaves the device, and Android's backup is off.

## Settings

| Setting | Default |
| --- | --- |
| Start with the car | On |
| Resume after CarPlay music | On |
| Steady volume | On |
| Language | Same as the car |
| Appearance | Same as the car |
| Prayer time method | Automatic |

A change counts at once and is saved a moment later.
Notification access also stands on the settings page, but Android holds it, not the app.

## Saved values

`SavedValues.kt` wraps DataStore for all five files.

- `load` returns nothing when the file cannot be read.
- `save` returns when the values are on the disk, and gives up quietly when the disk refuses.
- A corrupt file is replaced by an empty one.

`AppGraph.start()` loads all files side by side.
After that every part answers from memory.
Work that needs them goes through `whenLoaded`.

`RadioStore` is saved with special care:

| Moment | Saved |
| --- | --- |
| Before the radio starts | Wanted in this boot, and this boot is handled |
| Stop by the driver | Not wanted, and this boot is handled |
| Gave way | Not wanted |

## Time and data

`StoredUsageMeter` counts the listening time and the bytes received for streams, schedules, pictures, the approximate place and updates.

- Listening time counts only in the phase `PLAYING`.
- A session runs from a start to the next stop or giving way.
  Waiting for CarPlay music does not end it.
- The totals are taken once a minute while playing, and at each start and stop.
  A loaded schedule or picture brings them up to date as well.
- The month is the calendar month in the car's zone.
  While the clock is not set, bytes are counted but wait for a month to belong to.
- The overhead of connections is not counted, so the app says "about".

## Event log

The log is there to find out later what the radio did, for example when the car's screen froze.

- It holds changes of phase, focus, sessions, voices and network, stream failures, boot triggers, and results of schedule, picture, approximate place and update.
- While the radio plays it gets one line a minute.
  A missing minute shows that the app or the car stood still.
- When it grows over 64 KB, the newest half is kept.
- One worker writes everything in order.
  An error while writing is ignored.
- The About page shows the newest 200 lines and can clear the log.
