# Architecture

How Quran Radio (`app.quranradio`) is built, and how its parts work together.
Update this document in the same commit whenever a part, a boundary, a thread, a file on the disk, a network address or the source tree changes.

## Contents

- [Overview](#overview)
- [Main flow](#main-flow)
- [State machine and controller](#state-machine-and-controller)
- [Service](#service)
- [Edges to Android](#edges-to-android)
- [Details](#details)
- [Screens and widgets](#screens-and-widgets)
- [Updates](#updates)
- [Life of the process](#life-of-the-process)
- [Threads](#threads)
- [What is kept on the disk](#what-is-kept-on-the-disk)
- [What leaves the device](#what-leaves-the-device)
- [Source tree](#source-tree)

## Overview

Quran Radio is one Android app for a car: one Gradle module, `app`, and one process.
It runs from Android 9 (API 28), and the car comes first; it also opens on a phone.
It has no server, no accounts, no analytics and no Google services.

Three ideas carry the design:

| Idea | Where |
| --- | --- |
| One pure state machine decides everything about playing | `radio/RadioMachine.kt` |
| Screens, widgets and the notification only show published state | `ui/`, `widget/`, `radio/RadioService.kt` |
| All parts are connected by hand in one class, without a dependency injection library | `AppGraph.kt` |

"DiPlay" in the code and in these documents is the CarPlay app of the car.
Quran Radio learns about it only through Android's standard signals, and DiPlay knows nothing of Quran Radio.

## Main flow

```text
 widget, screen, notification, car start, media key
            |  play                      |  stop
            v                            |
      RadioService                       |
            |                            |
            v                            v
      RadioController  <--- events --- the edges:
            |                          focus, sessions, voices,
            v                          network, player, timers
      RadioMachine (pure)
            |
            v
      new state  +  actions ---------> the edges, the service
            |
            v
      StateFlow<RadioState>
            |
            +--> screens    +--> widgets    +--> notification
            +--> usage      +--> schedule
```

- Every Play goes through `RadioService`, so that the app is in the foreground before any sound.
  The one exception is the Play of the radio's own media session, which exists only inside that service.
- Stop goes straight to the controller, or through `StopReceiver` from a widget or the notification.
  It never starts the radio.

## State machine and controller

`RadioMachine.reduce(state, event, nowMs)` returns a `Step`: the new `RadioState` and a list of `RadioAction`.
It holds no state, reads no clock and imports nothing from Android.

`RadioController` is the only caller:

1. It puts each event into a queue, also an event that comes while another one is being carried out.
2. It gives each event to the machine and carries out the actions in order.
3. It writes to the event log.
4. It publishes the state when the queue is empty.

A focus request is answered at once, and its answer enters the same queue as a `FocusResult`.
The rules are in [features/radio.md](features/radio.md).

## Service

`RadioService` is a plain foreground service of the type `mediaPlayback`.
It is not Media3's `MediaSessionService`, because that one ties the foreground to a player.
While the radio waits for internet or for CarPlay music it has no player.

| Rule | Reason |
| --- | --- |
| It calls `startForeground` before anything else | Android demands it soon after the start |
| It decides nothing before the saved values are loaded | A choice of the driver could be missed |
| It returns `START_STICKY` | Android brings it back if the process dies |
| Restarted without an intent, it plays only if "wanted" was saved in this boot | An earlier drive must not start the radio |
| Its media session is active only while the radio connects or plays | Otherwise a pause key for CarPlay would reach the radio |
| "Pause" is treated as Stop | Live radio has nothing to resume |

## Edges to Android

Each edge is a small interface with one Android class behind it.
A test puts a fake in its place.

| Interface | Android class | Job | Active |
| --- | --- | --- | --- |
| `StreamPlayer` | `Media3StreamPlayer` | Connects, mutes, keeps ready and disconnects one stream | While connected or held |
| `FocusGate` | `AndroidFocusGate` | Requests and gives up audio focus | While wanted |
| `SessionWatch` | `AndroidSessionWatch` | Media sessions of other apps, and the pause for CarPlay | While wanted |
| `VoiceWatch` | `AndroidVoiceWatch` | Calls, assistant and navigation voices | While wanted |
| `NetworkWatch` | `AndroidNetworkWatch` | The default network, and each new Wi-Fi | While wanted, and a second one while an open screen needs a place |
| `RadioTimers` | `HandlerTimers` | The timers of the machine | When started |
| `CarSound` | `AndroidCarSound` | Active music, audio mode, pause key | Only when asked |
| `EventLog` | `FileEventLog` | The last 64 KB of events | When something happens |
| `ScheduleSource` | `ScheduleApi` | One day of the schedule | When due |
| `PictureSource` | `PictureApi` | One programme picture | Main screen open |
| `PlaceSource` | `PlaceApi` | The approximate place of the internet connection | Screen open, position missing or old |
| `UpdateSource` | `UpdateApi` | The two files of a release | At a check or download |
| `ApkInstaller` | `SessionInstaller` | Hands an update to Android | After a tap |

## Details

"Details" is everything that is true at one moment besides the radio: programme, dates, prayers.
`DetailsReader.read()` puts it together from memory, without disk or network.

```text
 ScheduleRepository --+
 CarPosition ---------+        (GPS, or PlaceSearch: the internet)
 Settings (method) ---+--> DetailsReader --> Details
 Clocks --------------+                        |
                                 screens <-----+-----> widgets
```

- `nextChange` says when something in the details changes next.
  The widgets sleep until then, and an open screen reads again at least every 30 s.
- While the car's clock is earlier than the day the app was built, the clock counts as not set, and all of the details are empty.

See [features/schedule-and-details.md](features/schedule-and-details.md) and [features/prayer-times-and-widgets.md](features/prayer-times-and-widgets.md).

## Screens and widgets

| Part | Built with | Gets its data from |
| --- | --- | --- |
| Four pages in one activity | Compose and Navigation 3, one view model for each page | Flows of `AppGraph`, collected only while the page can be seen |
| Three widgets | Plain `RemoteViews` | `WidgetPublisher`, which compares models and sends only changes |
| Notification | `Notification.MediaStyle` | `RadioService` |

Plain functions turn facts into ready texts: `homeModel`, `todayModel`, `updateCard`, `widgetModel` and `prayerModel`.
All words come from `RadioTexts`, because the language of the app can differ from the language of the car.
See [features/screens.md](features/screens.md).

## Updates

The package `update` stands apart: only `AppGraph` and the pages use it.
`AppGraph.updates` is null while no repository is set in `gradle.properties`, and always in a debug build.
The app is complete without it.
See [features/updates.md](features/updates.md).

## Life of the process

```text
 locked boot --> BootReceiver waits for the unlock
                          |
                          v
 first use of `graph` --> AppGraph is made, load() starts
                          |  settings, radio, usage,
                          |  position, update
                          v
                 whenLoaded { ... }  decide, draw, play
```

- `QuranRadioApp.graph` is lazy.
  Nothing may touch it before the user is unlocked, because it needs normal storage.
- When the process starts after the unlock, all placed widgets are drawn again.
  That corrects a state that a killed process left behind.
- A receiver holds its broadcast with `holdWhile` until its work is done.
  Otherwise Android may end the process too early.
  `BootReceiver` does the same itself, for at most 5 s.

### What works when

| State | What is active |
| --- | --- |
| Playing | Service, player, watches, one count and log line each minute |
| Waiting for internet, a call or CarPlay music | Service and watches, no player once the wait has begun or 30 muted seconds have passed |
| Stopped, app open | Schedule and details for the page, a check for updates on Wi-Fi, and the GPS and the approximate place if the position is missing or old |
| Stopped, app closed | Nothing of the app |

Android itself may hold two things for a stopped radio:

- one alarm, while a prayer widget is placed;
- one job for updates, after a car start that had no good check yet.

The app does not poll while it is idle.
Android 9 sends no event for active music and for the audio mode, so three waits look again by a timer.
They are listed under [Looks at the sound](features/sound-watching.md#looks-at-the-sound).

## Threads

| Work | Thread |
| --- | --- |
| State machine, controller, timers, all callbacks of the edges | Main |
| Screens, widgets, notification | Main |
| `ScheduleRepository`, `Updates` and `UsageMeter`: their decisions | Main |
| Schedule, picture, approximate place and update: network, files, checksums | `Dispatchers.IO` |
| Licence texts | `Dispatchers.IO` |
| Event log | One worker of its own, in order |
| Saved values | DataStore's own worker |
| Loading a stream, and counting its bytes | Media3's loading threads |
| Steady volume | Media3's playback thread |

- The main thread never reads or writes a file and never uses the network.
  A debug build logs every such use with `StrictMode`, and a test fails on it.
- Bytes are added from several threads, so `UsageMeter` keeps them in an `AtomicLong`.

## What is kept on the disk

Everything lies in the app's private storage, and Android's backup is off.

| What | Where | How long |
| --- | --- | --- |
| The driver's choices | DataStore `settings` | Until changed |
| "Wanted", and the last boot that was handled | DataStore `radio` | Overwritten |
| Data of this month | DataStore `usage` | Starts again each month |
| Last position, rounded to 0.01 degrees, its time, and for an approximate one its mark and city | DataStore `position` | Overwritten |
| Last good check, the update found, and the note for an installation | DataStore `update` | Overwritten |
| Schedule lists as received | `files/schedule/<date>.json` | Until older than yesterday |
| Event log | `files/events.log` | At most 64 KB, or until cleared |
| Programme pictures | `cache/pictures` | At most 8 MB, the oldest goes first |
| A downloaded update | `cache/update` | Until installed or refused |

See [features/settings-and-storage.md](features/settings-and-storage.md).

## What leaves the device

| Goes to | Why | What it carries |
| --- | --- | --- |
| `service.webvideocore.net`, and where it leads | Official stream | An ordinary request |
| `stream.radiojar.com`, and where it leads | Relay stream | An ordinary request, partly over plain HTTP |
| `api.misrquran.gov.eg` | Schedule | A date |
| The host named in the schedule | Picture, only while the main screen can be seen | An ordinary request |
| `get.geojs.io` | Approximate place when the position is missing or older than a day, only while the screen is open and with the location permission | An ordinary request |
| `github.com`, `*.githubusercontent.com` | Check for updates, download after a tap | An ordinary request, without a token |

- Every request has the same fixed user agent, `QuranRadio/1.0`, which does not name the device.
- Plain HTTP is allowed only for `radiojar.com` and its subdomains, in `res/xml/network_security.xml`.
- Each of these servers sees the internet address of the car's connection, as with any website.
  `get.geojs.io` looks that address up and answers with a rough place, but it is told nothing else about the car.
- The position, the settings and the event log never leave the device.

## Source tree

| Path | Purpose |
| --- | --- |
| `app/src/main/kotlin/app/quranradio/` | The code, one package for each part, see below |
| `app/src/main/res/` | Layouts of the widgets, texts in both languages, colours, fonts |
| `app/src/main/assets/licences/` | Licence texts shown on the About page |
| `app/src/test/kotlin/app/quranradio/` | Tests, in the same packages |
| `app/src/test/screens/` | Reference pictures of the pages |
| `app/build.gradle.kts` | Build, size limit of the APK, guard against the internet in tests |
| `gradle/libs.versions.toml` | Every version of every library |
| `gradle.properties` | The public repository, `githubRepository`: source code and updates |
| `release-notes/` | What is new in each version, in both languages |
| `tools/` | Check for private things, and the release tools |
| `scripts/`, `.githooks/`, `.github/` | Guardrails of the repository |
| `docs/` | These documents, and dated working papers under `docs/dev/` |

| Package | Holds | Document |
| --- | --- | --- |
| (root) | `AppGraph`, `QuranRadioApp`, `Clocks`, `holdWhile` | This one |
| `radio` | State machine, controller, service, player, network, timers | [radio.md](features/radio.md) |
| `audio` | Focus, sessions, voices, steady volume | [sound-watching.md](features/sound-watching.md) |
| `schedule`, `picture`, `details` | Programmes, Cairo time, picture, details of the moment | [schedule-and-details.md](features/schedule-and-details.md) |
| `prayer`, `widget` | Prayer times, position from the GPS or the internet connection, three widgets, one alarm | [prayer-times-and-widgets.md](features/prayer-times-and-widgets.md) |
| `ui`, `text` | Pages, dial, colours, all texts | [screens.md](features/screens.md) |
| `boot` | One start for each boot | [start-with-the-car.md](features/start-with-the-car.md) |
| `update` | Check, download, installation | [updates.md](features/updates.md) |
| `settings`, `storage`, `usage`, `log` | Choices, saved values, totals, event log | [settings-and-storage.md](features/settings-and-storage.md) |
