# Quran Radio: design spec

Quran Radio is a small, light Android app for the car that plays the Cairo Quran radio live, shows what the broadcaster has scheduled, puts three widgets on the home screen, and updates itself from GitHub.
It is separate from DiPlay, the user's CarPlay app.
It notices CarPlay and other apps only through Android's own standard ways, so DiPlay needs no code change for it.

Date of this spec: 24 December 2026.
How it is built, task by task, is in [the plan](../plans/2026-12-24-quran-radio.md).
The drawings are in [Quran Radio car screens and widgets](https://claude.ai/artifact/RWMdS1fe9w6XqfUh2P9tJn).

## Contents

- [Please confirm](#please-confirm)
- [Goals and limits](#goals-and-limits)
- [Approaches considered](#approaches-considered)
- [Best practices checked](#best-practices-checked)
- [Resource budget](#resource-budget)
- [Answers to the five risks](#answers-to-the-five-risks)
- [Architecture](#architecture)
- [State machine](#state-machine)
- [How the radio hears about other audio](#how-the-radio-hears-about-other-audio)
- [Streams, data and sound](#streams-data-and-sound)
- [Programme schedule](#programme-schedule)
- [Programme picture](#programme-picture)
- [Time, dates and prayer times](#time-dates-and-prayer-times)
- [Look](#look)
- [Main screen](#main-screen)
- [Widgets](#widgets)
- [Wording in English and Arabic](#wording-in-english-and-arabic)
- [Start with the car](#start-with-the-car)
- [Updates](#updates)
- [Permissions and manifest](#permissions-and-manifest)
- [Storage and privacy](#storage-and-privacy)
- [Licence and public code](#licence-and-public-code)
- [Versions and build](#versions-and-build)
- [Testing](#testing)
- [Car checks still needed](#car-checks-still-needed)
- [Verified facts and unknowns](#verified-facts-and-unknowns)
- [Assumptions added while writing](#assumptions-added-while-writing)

## Please confirm

### What the user decided

In the brief:

1. It is a standalone app, separate from DiPlay.
2. It plays the Quran radio.
3. It shows rich details.
4. It has widgets.

On 24 December, while this spec was being written:

| Topic | Decision |
|---|---|
| Other audio | The radio learns about it through Android's formal ways, with no change to DiPlay |
| Notification access | The radio gets it in the car |
| One radio | DiPlay's built-in radio and widget go away |
| Car start | The radio starts by itself with the car, and its screen comes to the front. This replaces the first decision, a start in the background |
| After CarPlay music | The radio comes back by itself and at once. It goes on loading from the internet during the pause |
| Light and dark | There is a light mode, and it changes with the car. The car changes by itself, also in tunnels |
| Practice | Follow Android's best practices with the newest versions, checked against several sources |
| Resources | The app is light and fast, and uses nothing it does not need |
| Interface | Kotlin's own interface framework, Jetpack Compose |
| Updates | Built in, over GitHub. The app checks each time the car gets Wi-Fi, and there is a button for a check by hand |
| Repositories | The code is public from the start. The installable files are the releases of the same repository |
| Licence | GPL-3.0 |

The user also asked whether it would be better inside DiPlay.
We advised keeping it standalone, and the brief's decision stands.

Everything else in this spec is our assumption.

### Assumptions to confirm, most important first

| # | We assumed | If the answer is no |
|---|---|---|
| 1 | The radio waits for half a quiet second after CarPlay music before it comes back. It does not come back after another app, such as the car's own FM radio, because Android does not always say when that app has ended. | The wait changes, or a rule for other apps must be designed with a guard against unexpected sound. |
| 2 | Programme details come from the schedule the broadcaster's own site uses, which is not a documented public service. | The app shows no programme, next programme or daily list. The date, prayer times, live state and data use remain. |
| 3 | Prayer times use the car's GPS position, or else the approximate place of its internet connection. Both are kept on the device. | The app shows no prayer times, and the location permission is removed. |
| 4 | Cairo is the only station. | A station list, a station picker and a schedule source for each station must be designed. |
| 5 | There are three widgets: "Play" (2x1), "On air" (4x2) and "Prayer times" (4x2). | The widget list changes. The rest of the app does not. |
| 6 | The main screen shows the broadcaster's picture of the programme. It is loaded only while that screen is open. | The picture is left out, and the text takes its place. |
| 7 | About 158 MB of mobile data per hour is acceptable. | The official stream has no smaller version. The only other source is the relay, which sent no sound in our tests. |
| 8 | Steady volume is on by default. | It is off by default, and quiet and loud programmes differ more. |
| 9 | The language follows the car: Arabic when the car is in Arabic, otherwise English. | Another first language is set. The switch in Settings stays. |
| 10 | Beside "Same as the car" the driver can choose a fixed light or dark look. | The setting is removed, and the app always follows the car. |
| 11 | The app is named "Quran Radio" / "إذاعة القرآن الكريم", and has the id `app.quranradio`. | The name can change until the first release. The id cannot change later without a new installation. |
| 12 | There is one line of updates, the stable one, and no way back to an older version. | A second line for test versions must be designed. |
| 13 | GPL-3.0 means "version 3 only". | Each file says "or later" instead. |
| 14 | The car comes first. The app opens on a phone but is not tested there. | Phone layouts and phone tests become part of the work. |

### Open points only the user can settle

| Point | Until when |
|---|---|
| The broadcaster's permission for the stream, the schedule and the pictures | Before many people use the app |
| The public name, which is close to the names of other stations' apps | The first release |
| Whether the public history starts with one clean commit, as we recommend | The first push |
| What the radio does when the car is switched off and its computer stays on for a while | After car check 21. Until then the app has no rule for it, because nobody knows yet what the car reports then |

## Goals and limits

### Goals

- Live Quran radio with one tap, or with no tap after the car starts.
- Correct manners: silent for calls, Siri, prompts and CarPlay music, and back by itself when they end.
- Rich details that are true and say where they come from.
- Three widgets that never do the opposite of what they show.
- Full use in Arabic, right to left, and in English.
- Readable at a glance, by day and by night.
- Light and fast: it uses nothing that it does not need, see [Resource budget](#resource-budget).
- Updates that the driver starts and that can never install a wrong file.

### Rich details shown

| Detail | Source |
|---|---|
| Programme scheduled now: title, description, start, end and minutes left | Broadcaster's schedule |
| Picture of that programme | Broadcaster's schedule |
| Next programme, and a dial with the programmes of the next 80 minutes | Broadcaster's schedule |
| Today's programme list | Broadcaster's schedule |
| Live state, and which stream is in use | The app |
| Listening time and mobile data of this session | The app |
| Hijri and Gregorian date | Calculated on the device |
| Next prayer with a countdown, and the day's prayer times | Calculated on the device |

### Non-goals

- Surah or ayah of the moment, Quran text, or a reciter name that the broadcaster did not write.
- Any other picture from the internet, or the broadcaster's logo.
- Pictures in the widgets, the notification or the programme list.
- Adhan sound or prayer alerts.
- More stations, recording, or a sleep timer.
- Wheel keys, the passenger screen, the instrument cluster, or Android Auto.
- A store release, or a silent installation of updates.
- An in-app volume slider.
  The car's volume knob does that.
- Any code change in DiPlay.
- An explanation or a fix for the screen freeze.

### What would make it a failure

- The radio plays over a call, Siri or CarPlay music.
- The radio and DiPlay take the sound from each other again and again.
- Two radios play at once.
- A programme, reciter or prayer time is shown that no trustworthy source supports.
- The radio starts by itself after the driver stopped it, or comes back during a call.
- A tap on Stop starts the radio, or a tap on Play stops it.
- The app keeps working in the background after the radio is stopped.
- An update replaces the app with a file that is not ours.
- Something private or something of the broadcaster gets into the public repository.

## Approaches considered

### The whole app

| Approach | For | Against | Result |
|---|---|---|---|
| New native Android app | Real widgets and background playback. Small. Every rule can be tested on its own. | All code is new. It must learn about CarPlay from outside. | **Chosen** |
| Build it into DiPlay | One app, so CarPlay and the radio share one audio focus. The code partly exists. | It lives and dies with a large CarPlay app, and adds load to it. | Rejected: the brief asks for a standalone app |
| Copy DiPlay's radio into its own app | Working code exists. | Its rules are tied to CarPlay state that exists only inside DiPlay. | Rejected |
| The user's web page inside an app shell | The look and features exist. | No real widgets, weak background playback, and a heavy web engine in a car that already froze once. | Rejected |

The native app won because widgets and correct sound rules are the two things a web page cannot do well.

### CarPlay and audio focus

"Audio focus" is Android's way for apps to agree on which one may sound.
On Android 9 it is only advice: an app that loses it must fall silent by its own choice.

| Approach | DiPlay change | Trade-off | Result |
|---|---|---|---|
| a. Three standard Android signals: audio focus, media sessions and the playback callback | None | Needs notification access once. The radio sees what DiPlay reports to Android, not the sound itself. | **Chosen** |
| b. A private message from DiPlay that says what CarPlay is sounding | Small | The most exact answer, but it needs a DiPlay change, which the user does not want. | Rejected |
| c. DiPlay's existing switches for media-key focus and prompt focus | None, only settings | DiPlay still takes focus when a silent stream opens, and the switches change how CarPlay itself behaves. | Rejected |
| d. Ignore focus loss | None | The radio talks over CarPlay. | Rejected |

Option a won because DiPlay already tells Android what it plays, in the same way any music app does.
The same rules then work for every other app in the car, not only for DiPlay.

### Ideas taken from two other designs

Two other designs were written for the same brief.
These ideas come from them:

| Idea | Where it is here |
|---|---|
| DiPlay has three builds with three package names, and each is CarPlay | [Media sessions](#2-media-sessions) |
| The picture of the programme | [Programme picture](#programme-picture) |
| Minutes left of the programme | [Main screen](#main-screen) |
| A countdown to the next prayer | [Main screen](#main-screen), [Widgets](#widgets) |
| A widget for prayer times | [Widgets](#widgets) |
| One log line a minute while playing, to match a freeze to a time | [Event log](#event-log) |
| `StrictMode` in debug builds | [Testing](#testing) |

### Looked at and not taken

| Idea | Why not |
|---|---|
| A bridge or a broadcast from DiPlay | The user wants no change in DiPlay |
| Playing on without audio focus while CarPlay holds it | It breaks Android's own rule, and can sound over CarPlay |
| The relay first, to save data | It sent 0 bytes again on 24 December at 14:22, in two more tries |
| More stations | Not asked for, and no schedule source for them |
| A sleep timer | The radio ends with the drive |
| A verse of the day | It needs a trustworthy text and its own review |
| `DynamicsProcessing` for steady volume | It works on Android's side and differs between cars. Our own processor is tested to the decibel |
| Room | One list for each day is a file, not a database |
| OkHttp | Four small requests do not need a library |
| Coil | One picture does not need a library |

## Best practices checked

Android's guidance was read on 24 December 2026, with other sources where it leaves something open.
Where this app does something else, the reason is given.

### Followed

| Practice | What this app does | Source |
|---|---|---|
| Newest stable tools | Compose BOM 2026.12.00, `compileSdk` 37.1, Kotlin 2.5.0 | [Android Developers](https://developer.android.com) |
| Shrink the release build | R8 in full mode with resource shrinking, and no keep rule of our own | [Android Developers Blog](https://android-developers.googleblog.com/2025/11/fully-optimized-wrapping-up-performance.html), [Compose performance](https://developer.android.com/jetpack/compose/performance) |
| Interface state in view models | One for each page. They work only while a page collects them, and 5 s longer | [Architecture recommendations](https://developer.android.com/topic/architecture/recommendations) |
| One activity with a navigation library | Navigation 3 for the four pages, without moving transitions. It costs 131,678 bytes | [Architecture recommendations](https://developer.android.com/topic/architecture/recommendations) |
| DataStore instead of `SharedPreferences` | Four small files, and a fifth for updates, read once at the start and then answered from memory | [DataStore](https://developer.android.com/topic/libraries/architecture/datastore), [a comparison](https://xckevin.github.io/en/blog/android-sharedpreferences-datastore-deep-dive/) |
| Screenshot tests | Roborazzi draws the four pages in both languages, by day and by night | [Now in Android](https://github.com/android/nowinandroid/wiki/Testing-strategy-and-how-to-test), [Robolectric](https://developer.android.com/training/testing/local-tests/robolectric) |
| Start profiles | `ProfileInstaller` installs the profiles of the libraries. One of our own is made only if the car starts slowly | [Baseline profiles](https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles) |
| Readable while driving | Targets of at least 76 dp, letters of 32 and 24 dp and never under 20, two weights, at most 120 characters of a description, light on dark at night, one still picture | [Visual principles](https://developers.google.com/cars/design/design-foundations/visual-principles), [sizing](https://developers.google.com/cars/design/automotive-os/design-system/sizing), [typography](https://developers.google.com/cars/design/automotive-os/design-system/typography), [NHTSA guidelines](https://www.govinfo.gov/link/fr/78/24861) |

### Exceptions, with their reasons

| Practice | What this app does instead | Why |
|---|---|---|
| [`MediaSessionService`](https://developer.android.com/media/media3/session/background-playback) | A plain foreground service | It ties the foreground to the player ([its source](https://github.com/androidx/media/blob/release/libraries/session/src/main/java/androidx/media3/session/MediaNotificationManager.java)). "Waiting for internet" and "Waiting for CarPlay music" have no player, and Android would end the service soon ([limits since Android 8](https://developer.android.com/about/versions/oreo/background)) |
| Let the player handle [audio focus](https://developer.android.com/media/optimize/audio-focus) | Our own handling | The player cannot take focus back from a silent CarPlay, nor wait for music to end |
| [Glance](https://medium.com/androiddevelopers/demystifying-jetpack-glance-for-app-widgets-8fbc7041955c) for widgets | Plain `RemoteViews` | It brings WorkManager and more background work, and turns into `RemoteViews` anyway |
| Hilt | One class connects the parts | About 25 objects, created once |
| Several modules | One | One small app with one developer |
| A JSON library, JUnit 5 | `org.json`, JUnit 4 | They are already there. Robolectric runs with JUnit 4 |
| 23 dp between two targets | 16 dp between the rows of the settings | Then all eight rows are on one page without scrolling |

## Resource budget

The numbers of the budget are **Assumption**.
What can be measured without the car is measured, the rest is car check 17.

| State | Budget | Measured |
|---|---|---|
| Size of the APK | At most 8 MB. The build fails above it | 3,890,316 bytes, signed |
| Radio stopped | No service, player, timer, network callback, wake lock or position request. Allowed are two things that Android itself holds: the one alarm of the prayer widget while it is placed, and one job for updates | Tested |
| Playing, screen closed | At most 3 % of one core, and 80 MB of memory (PSS) | In the car |
| Playing, screen open | At most 6 % of one core between two refreshes | In the car |
| Nothing new on the screen | No frame is drawn | Tested: 0 |
| Waiting for CarPlay music, a call or the internet | The player is released, and no timer runs unless something is due | Tested |
| First start | At most 1.5 s | In the car |
| A tap on Play or Stop | A visible change within 0.25 s | Tested for the state, in the car for the feeling |
| Data beside the stream | At most 200 KB a day for the schedule. Pictures only while the main screen is open | About 170 KB for two lists |

### Rules that keep it

- Work is done only when something that is shown changes.
- The refresh stops and the picture leaves the memory when the screen is hidden.
- The stream has 15 to 30 s of buffer and no video track.
- A widget that would look the same is not sent again.
- The log and the totals are written once a minute at most while nothing happens, and never on the main thread.
- One new minute looks again at 30 of 98 parts of the main screen.
  A test allows a third.

### What is in the APK

| Part | Share |
|---|---|
| Compose | 37 % of 3.3 MB of bytecode |
| Media3 | 31 % |
| Our own code | 9 % |
| Kotlin and coroutines | 8 % |
| Other AndroidX libraries | 8 % |
| DataStore | 4 % |
| Navigation, lifecycle and the rest | 3 % |
| Two font files | 210 KB |
| Texts, colours and drawings | 160 KB |

The fonts are kept whole.
A smaller cut of them would save about 0.1 MB, but the OFL then asks for another name, and Arabic letters must keep their joins.

## Answers to the five risks

### Risk 1: CarPlay and audio focus

**Answer: the radio obeys audio focus and uses two more standard Android signals to understand it.**
**DiPlay needs no change.**
**The radio needs notification access, granted once.**

- DiPlay takes focus when the iPhone opens its media stream, even if no music sounds yet, and keeps it until CarPlay ends.
- Right after that, DiPlay publishes a media session that says "playing" or "paused" from the iPhone's own data.
- With notification access the radio reads that session.
  If it is not playing, the radio takes focus back once and goes on.
- By DiPlay's code, taking focus back while CarPlay is silent stops no CarPlay sound.
  It only moves where media keys go.
  This is not yet tested in the car.
- When CarPlay music really plays, the radio falls silent and waits.
  It comes back by itself after half a quiet second.
  It asks for active music only when DiPlay's session is gone, because DiPlay's silent track stays open for about 6 s after the music.
- Navigation prompts, Siri and calls that take no focus are seen through the playback callback, which needs no permission.

Without notification access:

| Works | Does not work |
|---|---|
| Playing, widgets, schedule, prayer times, start with the car | Going on by itself when CarPlay opens a silent stream |
| Stopping when CarPlay or another app takes focus | Coming back by itself after CarPlay music |
| | Knowing for sure that CarPlay music paused when the driver taps Play |
| Falling silent for calls, Siri and prompts | Saying whether CarPlay or another app took the sound |
| Coming back with one tap | |

What stays uncertain until it is tried in the car is listed in [Car checks still needed](#car-checks-still-needed).

### Risk 2: two radios

**Answer: this app is the only radio.**
**The one in DiPlay is removed by DiPlay's own work.**

The user confirmed this on 24 December.
The car still has the DiPlay version with the radio until the next install.
Until then, do one of these before installing this app:

1. Install DiPlay without its radio first.
2. Or switch DiPlay's radio off in DiPlay's settings first.

Never leave both switched on.
This app cannot stop DiPlay's old radio.

### Risk 3: where rich details come from

**Answer: a real source exists for the programme schedule, but no source exists for what is on air at this second.**

- The broadcaster's own site, [misrquran.gov.eg](https://misrquran.gov.eg), loads a full daily schedule without sign-in.
- It is a published plan, not a measurement, so the app always labels it "From the broadcaster's schedule".
- A reciter is named only when the published title or description names one.
- There is no feed for the surah or ayah on air, so the app shows none.
- If the schedule cannot be loaded, the panel says so and the radio plays on.
- Prayer times are calculated on the device with a published, tested library.

### Risk 4: the freeze

**Answer: the freeze is not explained and this design does not claim to solve it.**
**The app is kept light and leaves a record.**

- One process, and one lasting service that exists only while the radio is wanted.
- No polling while idle.
  Two things are left to Android: the one alarm of the prayer widget, and one job for updates.
- No wake lock beyond playback.
- No moving pictures in the widgets, and nothing drawn over other apps.
- The app never keeps the screen on.
- The notification listener asks Android to disconnect it at once, so notifications do not wake the app.
- A 64 KB event log on the device gets one line a minute while the radio plays.
  If the screen freezes again, it shows what the radio did at that minute.

### Risk 5: starting with the car

**Answer: the radio starts once per boot, waits for internet without polling, and never takes the sound from something that is already playing.**

- The radio starts by itself, and its main screen comes to the front.
- Three boot triggers are used because the car's firmware may block one of them.
- Late internet costs only a network callback, with no time limit.
- Retries go on for as long as the radio is wanted, with at most 20 seconds between two rounds while there is a network.
- Calls, Siri and prompts make it silent for a while.
- If the car never says that such an interruption is over, the radio asks for the sound again after 10 silent seconds.
- CarPlay music makes it wait, and it comes back when the music ends.
- Other apps stop it.

## Architecture

### Components

One Gradle module, `app`, with one process.
Objects are connected by hand in the `Application` class; there is no dependency injection library.

| Component | One job |
|---|---|
| `RadioMachine` | Decides. Pure Kotlin: event in, new state and actions out. |
| `RadioController` | Runs the machine on the main thread, carries out its actions, and publishes state. |
| `RadioService` | Keeps the app alive in the foreground while the radio is wanted. Owns the radio's media session and notification. |
| `StreamPlayer` | Plays one address with Media3. Connects, mutes, disconnects. |
| `FocusGate` | Requests and gives up audio focus, and turns callbacks into events. |
| `SessionWatch` | Reports the media sessions of other apps, and asks DiPlay's session to pause. |
| `SessionAccessService` | Exists only so that Android can grant notification access. Reads nothing. |
| `VoiceWatch` | Reports whether a call, Siri or a navigation voice has a started player. |
| `NetworkWatch` | Reports when the default network appears, changes or goes. |
| `SteadyVolumeProcessor` | Evens out loud and quiet programmes. |
| `ScheduleRepository` | Loads, checks, saves and answers questions about the schedule. |
| `CairoTime` | Converts between Cairo wall time and real time with its own rule. |
| `PrayerCalculator` | Calculates prayer times on the device. |
| `CarPosition` | Gets and keeps the last position. |
| `PlaceSearch` | Asks for the approximate place of the internet connection, for a car without GPS. |
| `UsageMeter` | Counts listening time and data. |
| `PictureStore` | Loads, shrinks and keeps the picture of a programme. |
| `WidgetPublisher` | Draws the three widgets when something shown changes. |
| `PrayerAlarm` | Holds the one alarm, only while the prayer widget is placed. |
| `Updates` | Checks for, downloads and installs a newer version. |
| `BootStart` | Turns the first boot trigger into one automatic start. |
| `Settings` | Keeps the user's choices. |
| `DetailsReader` | Says what is true at this moment. |
| `EventLog` | Keeps the last 64 KB of events. |
| `MainActivity` | Shows the main screen, the list, the settings and "About" in Compose, with one view model each. |

The app writes its own foreground service instead of using Media3's `MediaSessionService`.
That service ties its foreground state to the player, and "waiting for internet" has no active player.

### Decision core

```kotlin
class RadioMachine {
    fun reduce(state: RadioState, event: RadioEvent, nowMs: Long): Step
}

data class Step(val state: RadioState, val actions: List<RadioAction>)

data class RadioState(
    val wanted: Boolean,
    val end: EndReason,                 // why it is not wanted
    val start: StartKind,
    val online: Boolean,
    val focus: Focus,
    val gate: Gate,                     // what a start is waiting for
    val player: PlayerPhase,
    val source: StreamSource,
    val held: Boolean,                  // the stream is kept ready without a sound, and `player` is IDLE
    val failedRounds: Int,
    val otherStreamTried: Boolean,      // in this round
    val sessions: SessionSnapshot,
    val voice: VoiceSnapshot,
    val inCall: Boolean,                // a look at the audio mode saw a call, less than 5 quiet seconds ago
    val modeNormalSinceMs: Long?,       // the first normal look after that call
    val silentSinceMs: Long?,           // the first silent look since a gain is missing
    val afterCarPlay: Boolean,          // gave way to CarPlay music and has not come back yet
    val guidanceIgnored: Boolean,       // a guidance player that is open but taken as silent
    val lossAtMs: Long?,
    val trackSinceLoss: Boolean,        // another player of music was open at some time after the loss
    val waitsForTrack: Boolean,         // CarPlay sounds without saying so, until no such player is open
    val reclaimTimesMs: List<Long>,     // automatic reclaims in the last 10 minutes
    val resumeAfterCarPlay: Boolean,    // the driver's setting
    val pauseFailed: Boolean,           // CarPlay did not pause when the driver tapped Play
    val resumedAtMs: Long?,             // last automatic return after CarPlay music
    val shortResumesMs: List<Long>,     // returns lost again within 10 s, in the last 10 minutes
) {
    val phase: Phase                    // derived, see "State machine"
}

enum class StartKind { DRIVER, AUTOMATIC }
enum class Focus { NONE, DELAYED, HELD, LOST_FOR_NOW, CHECKING }
enum class Gate { NONE, OTHER_SOUND, CARPLAY_PAUSE, CARPLAY_MUSIC }
enum class PlayerPhase { IDLE, CONNECTING, PLAYING, RETRY_WAIT }
enum class EndReason { DRIVER, CARPLAY_MUSIC, OTHER_APP }

enum class Phase {
    STOPPED, GAVE_WAY, YIELDED, CHECKING_SOUND, WAITING_FOR_INTERNET, WAITING_FOR_QUIET,
    PAUSING_CARPLAY, INTERRUPTED, RETRYING, CONNECTING, PLAYING
}

data class SessionSnapshot(
    val access: Boolean,                // notification access is granted
    val carPlayPresent: Boolean,        // DiPlay has an active session
    val carPlayAppearedAtMs: Long?,     // null if it was there when the watch started
    val carPlayPlaying: Boolean,
    val otherPlaying: Boolean,          // any other app's session is playing
)

data class VoiceSnapshot(
    val callOrAssistant: Boolean,
    val guidance: Boolean,
)
```

```kotlin
sealed interface RadioEvent {
    data class Play(
        val kind: StartKind,
        val sessions: SessionSnapshot,
        val voice: VoiceSnapshot,
        val musicActive: Boolean,
        val inCall: Boolean,                // Android's audio mode is not normal
        val resumeAfterCarPlay: Boolean,
    ) : RadioEvent
    data class ResumeSettingChanged(val on: Boolean) : RadioEvent
    data object Stop : RadioEvent
    data object NetworkAvailable : RadioEvent
    data object NetworkLost : RadioEvent
    data class FocusResult(val result: FocusAnswer) : RadioEvent
    data class FocusChanged(val change: FocusChange) : RadioEvent
    data class SessionsChanged(val sessions: SessionSnapshot) : RadioEvent
    data class VoiceChanged(val voice: VoiceSnapshot) : RadioEvent
    data class SoundCheck(val musicActive: Boolean, val inCall: Boolean) : RadioEvent
    data object PlayerReady : RadioEvent       // sound is coming out
    data object PlayerBuffering : RadioEvent   // playback ran dry
    data class PlayerFailed(val message: String) : RadioEvent
    data class TimerFired(val timer: Timer) : RadioEvent
}

enum class FocusAnswer { GRANTED, DELAYED, FAILED }
enum class FocusChange { GAIN, LOSS, LOSS_TRANSIENT, LOSS_TRANSIENT_CAN_DUCK }

sealed interface RadioAction {
    data class Connect(val source: StreamSource) : RadioAction
    data class SetMuted(val muted: Boolean) : RadioAction
    data object Hold : RadioAction             // loads the official stream without a sound, so that Connect sounds at once
    data object Disconnect : RadioAction
    data object RequestFocus : RadioAction
    data object AbandonFocus : RadioAction
    data object PauseCarPlay : RadioAction     // through DiPlay's media session
    data object SendPauseKey : RadioAction     // only without notification access
    data object CheckSound : RadioAction       // answers with SoundCheck
    data class StartTimer(val timer: Timer, val delayMs: Long) : RadioAction
    data class CancelTimer(val timer: Timer) : RadioAction
    data object EndService : RadioAction
    data class Log(val text: String) : RadioAction
}

enum class Timer {
    LOSS_CHECK, QUIET, SOUND_CHECK, OTHER_SOUND_LIMIT, CARPLAY_PAUSE, GUIDANCE_LIMIT,
    MUTE_LIMIT, STALL, STEADY, RETRY, RECOVERY
}
```

### Edges of the app

```kotlin
class RadioController {
    val state: StateFlow<RadioState>
    suspend fun play(kind: StartKind)   // "wanted" is on the disk before the first sound
    fun stop()
}

interface StreamPlayer {
    fun connect(source: StreamSource)
    fun setMuted(muted: Boolean)
    fun hold()                          // loads the official stream without a sound, until connect() or disconnect()
    fun disconnect()
}

interface FocusGate {
    fun request(): FocusAnswer
    fun abandon()
}

interface NetworkWatch {
    fun start()                         // reports the present state at once
    fun stop()
}

interface SessionWatch {
    fun start()
    fun stop()
    fun snapshot(): SessionSnapshot
    fun pauseCarPlay()
}

interface VoiceWatch {
    fun start()
    fun stop()
    fun snapshot(): VoiceSnapshot
}

interface CarSound {                    // facts that send no event on Android 9
    val musicActive: Boolean            // AudioManager.isMusicActive
    val mode: Int                       // AudioManager.getMode()
    val inCall: Boolean                 // the mode is not MODE_NORMAL
    fun sendPauseKey()
}
```

### Details and storage

```kotlin
data class Programme(
    val title: String,
    val description: String?,
    val startCairo: LocalDateTime,
    val endCairoExclusive: LocalDateTime,
    val pictureUrl: String?,
)

data class ProgrammeDay(val listDate: LocalDate, val items: List<Programme>)

sealed interface ScheduleResult {
    data class Loaded(val day: ProgrammeDay) : ScheduleResult
    data object NotPublished : ScheduleResult
    data class Failed(val reason: String) : ScheduleResult
}

class ScheduleParser {
    fun parse(body: String, listDate: LocalDate): ScheduleResult
}

interface ScheduleRepository {
    val today: StateFlow<ProgrammeDay?>
    fun at(now: Instant): NowAndNext
    fun between(from: Instant, to: Instant): List<Programme>   // for the dial
    suspend fun refreshIfDue(now: Instant)
}

data class NowAndNext(val now: Programme?, val next: Programme?)

object CairoTime {
    fun offsetAt(instant: Instant): ZoneOffset
    fun wallTime(instant: Instant): LocalDateTime
    fun instantOf(cairoWallTime: LocalDateTime): Instant
    fun listDate(instant: Instant): LocalDate
}

enum class PrayerMethod { AUTOMATIC, UMM_AL_QURA, EGYPTIAN, MUSLIM_WORLD_LEAGUE }

data class PrayerDay(
    val date: LocalDate,
    val fajr: Instant, val sunrise: Instant, val dhuhr: Instant,
    val asr: Instant, val maghrib: Instant, val isha: Instant,
)

class PrayerCalculator {
    fun day(date: LocalDate, lat: Double, lng: Double, method: PrayerMethod, zone: ZoneId): PrayerDay
}

interface UsageMeter {
    val usage: StateFlow<Usage>
    fun addBytes(count: Long)
}

data class Usage(val sessionSeconds: Long, val sessionBytes: Long, val monthBytes: Long)

interface EventLog {
    fun add(text: String)
    suspend fun read(): String
    fun clear()
}
```

### How the parts work together

```text
widget / screen / boot / radio's media session
                |
                v
        RadioController  <---- FocusGate, SessionWatch, VoiceWatch,
                |              NetworkWatch, StreamPlayer (events)
                v
          RadioMachine (pure)
                |
                v actions
   StreamPlayer, FocusGate, SessionWatch, timers, RadioService
                |
                v state
   MainActivity, WidgetPublisher, notification, EventLog
```

### Service rules

- `RadioService` starts as a foreground service on Play and calls `startForeground` at once.
- It returns `START_STICKY`.
- It uses the platform `MediaSession` and a `Notification.MediaStyle` notification with one Play or Stop button.
- The media session offers play and stop.
  A "pause" command is treated as Stop, because live radio has nothing to resume.
- The media session is active only while the radio connects or plays.
  This keeps a pause key meant for CarPlay from reaching the radio itself.
- When the radio is no longer wanted, the service leaves the foreground and ends.

### Saved values and the main thread

- The main thread never waits for the disk or the network.
- Each part reads its saved values once at the start, on another thread, and then answers from memory.
- Nothing is decided and nothing is drawn before they are loaded.
  The service is in the foreground at once, but starts no sound before.
- "Wanted" is on the disk before the radio starts, so that Android can bring back a radio whose process died.
- A broadcast is held until its work is done.

## State machine

### Phases

The machine keeps separate facts, such as "online" and "focus", and derives the phase from them.
The first row that is true wins.

| Order | Phase | True when | Sound |
|---|---|---|---|
| 1 | `STOPPED` | Not wanted, and the driver ended it or it never started | None |
| 2 | `GAVE_WAY` | Not wanted, and CarPlay music or another app ended it | None |
| 3 | `YIELDED` | `gate` is `CARPLAY_MUSIC` | None |
| 4 | `CHECKING_SOUND` | `focus` is `CHECKING` | Muted |
| 5 | `WAITING_FOR_INTERNET` | Not online | None |
| 6 | `PAUSING_CARPLAY` | `gate` is `CARPLAY_PAUSE` | None |
| 7 | `WAITING_FOR_QUIET` | `gate` is `OTHER_SOUND` | None |
| 8 | `INTERRUPTED` | A mute reason is true | Muted |
| 9 | `RETRYING` | `player` is `RETRY_WAIT` | None |
| 10 | `CONNECTING` | `player` is `CONNECTING`, or focus is being requested | None yet |
| 11 | `PLAYING` | `player` is `PLAYING` | On |

Mute reasons, any of which is enough:

- `focus` is `LOST_FOR_NOW`, `DELAYED` or `CHECKING`.
- A call or Siri has a started player.
- A navigation voice has a started player, and it is not ignored.

"Playing" for a media session means exactly `PlaybackState.STATE_PLAYING`.
The radio's own session and player are never counted.

### Times

| Timer | Length | Purpose |
|---|---|---|
| `LOSS_CHECK` | 3 s | After a loss, how long the radio waits before it judges who plays |
| `QUIET` | 0.5 s | How long all must be quiet after CarPlay music before the radio comes back. After a call its 5 s count |
| `CARPLAY_PAUSE` | 3 s | How long to wait for CarPlay music to pause after the driver taps Play |
| `GUIDANCE_LIMIT` | 30 s | A navigation voice open longer than this is taken as an open but silent stream |
| `MUTE_LIMIT` | 30 s | A muted player pauses after this, and the stream is only kept ready |
| `STALL` | 20 s, and 8 s for the relay | Connecting or buffering longer than this counts as a stream failure. The relay gets less, because the official stream is tried again only after it |
| `RETRY` | 2, 4, 8, 16, then 20 s | Wait after each round in which both streams failed. With the two stall limits the official stream is tried at least every 48 s |
| `RECOVERY` | 10 s | How long all must be silent before the radio asks for a focus that Android did not give back |
| `OTHER_SOUND_LIMIT` | 60 s | How long an automatic start waits for other sound to end. It starts again if a call or Siri still sounds |
| `SOUND_CHECK` | 1 s | How often that wait looks again. It runs only during that wait |
| `STEADY` | 30 s | Playing this long resets the failure count. **Assumption** |

At most 3 automatic reclaims are allowed in any 10 minutes.
If `GUIDANCE_LIMIT` and `MUTE_LIMIT` end together, the guidance limit is handled first.

### Start

| Event | Condition | What follows |
|---|---|---|
| Driver taps Play | Already wanted, neither `YIELDED` nor `INTERRUPTED` | Nothing changes. The widgets are redrawn. |
| Driver taps Play | `YIELDED`, `pauseFailed` is true | Clears it, asks CarPlay once more to pause if its session is playing, and without waiting requests focus and connects. A second tap wins, because DiPlay's session can say "playing" when nothing sounds. Only a call and missing internet still come first. This also holds in `GAVE_WAY` when the resume setting is off. |
| Driver taps Play | `YIELDED`, `pauseFailed` is false | Leaves the wait and follows the driver start rules, so CarPlay music is asked to pause. |
| Driver taps Play | Not wanted | Becomes wanted and is saved. The service and all watches start. This boot counts as handled. |
| Driver taps Play | `INTERRUPTED` because the focus is away, no call or Siri sounding, and the audio mode is normal | Requests focus at once. An open navigation voice is ignored, and CarPlay music is asked to pause. The large button says Stop in this phase, so this tap comes from the notification, a media key or an old widget. On the main screen Stop and then Play do the same. |
| Driver taps Play | `INTERRUPTED`, and a call or Siri is seen, or only a navigation voice mutes | Nothing changes. The radio comes after it. |
| Driver start | Online, no CarPlay music, no call or Siri | Requests focus and connects. |
| Driver start | Access granted, DiPlay's session is playing | Asks that session to pause and waits in `PAUSING_CARPLAY`. |
| DiPlay's session stops playing within 3 s | `gate` is `CARPLAY_PAUSE` | Requests focus and connects. |
| DiPlay's session still plays after 3 s | `gate` is `CARPLAY_PAUSE` | Yields and sets `pauseFailed`, so the driver reads "Pause CarPlay music first". It plays when the music ends. |
| Driver start | No access, and `musicActive` is true | Sends one pause key, then requests focus and connects. **Assumption**, see [Pausing CarPlay music](#pausing-carplay-music). |
| Driver start | Another app's session is playing | Requests focus and connects. That app stops by the normal focus rules. |
| Driver start | A navigation voice is already open | It is ignored until it disappears. **Assumption**: it may be an open but silent stream, and the driver asked for sound. |
| Driver start | A call or Siri is sounding, or only the audio mode shows a call | `INTERRUPTED`, with no time limit. Focus is requested only after it ends. The audio mode sends no event, so it is looked at again every 5 s with the `QUIET` timer, and the call is over when the mode was normal for 5 s. A call with short pauses is therefore one call. |
| Automatic start | A call or Siri is sounding, or the audio mode is not normal | Counts as other sound, see the row "Other sound active" below. |
| DiPlay's session is still pausing | Access is taken away | Does not start. After the 3 s: not wanted, `CARPLAY_MUSIC`. |
| Automatic start | Access granted, DiPlay's session is playing | Yields at once. |
| Automatic start | Other sound active | `OTHER_SOUND` gate for at most 60 s, then not wanted, `OTHER_APP`. If the 60 s end during a call or Siri, they start again, so the radio still comes after a long call. If DiPlay's session starts to play in that time, it yields. |
| Automatic start | Quiet | Requests focus and connects. |
| Any start | Not online | `WAITING_FOR_INTERNET`. Focus is not requested yet. No time limit. |

How "other sound" is judged for an automatic start:

| Situation | Counts as other sound |
|---|---|
| Any | A call, Siri or a navigation voice that is not ignored, or an audio mode that is not normal |
| Access granted | Any other app's session that is playing |
| Access granted, DiPlay has a session that is not playing | `AudioManager.isMusicActive` is not used, because DiPlay's open but silent track may count as sound |
| All other cases | `AudioManager.isMusicActive` |

**Assumption:** a start that had to wait for internet follows the automatic rule when internet arrives, even if the driver tapped Play.
The driver may have started something else in the meantime.

A return after CarPlay music that had to wait for internet keeps the stricter rule of [After CarPlay music](#after-carplay-music): while any music is active it goes on waiting, and has no 60 s limit.

### Audio focus

| Event | Condition | What follows |
|---|---|---|
| Request granted | | `HELD`. Connects, or unmutes when nothing else mutes. |
| Request delayed | | `DELAYED`, shown as `INTERRUPTED`, until `GAIN` arrives. |
| Request failed | At a start or a return | Not wanted, `OTHER_APP`. |
| Request failed | Asked again because a gain is missing | Stays wanted. The 10 s of `RECOVERY` start again. |
| `LOSS_TRANSIENT` | | `LOST_FOR_NOW`. Mutes at once, until `GAIN`. |
| `LOSS_TRANSIENT_CAN_DUCK` | | Same as `LOSS_TRANSIENT`. It never plays at half volume. |
| `GAIN` | | `HELD`. Unmutes, or reconnects if the mute limit had passed. |
| No `GAIN` comes | `LOST_FOR_NOW` or `DELAYED`, online, no call, Siri or navigation voice, no session of any app playing | The radio looks at the sound, and after 10 s in which every look found silence it requests focus again. |
| `LOSS` | No access | Mutes at once, then not wanted, `OTHER_APP`. |
| `LOSS` | Access granted | Mutes at once, enters `CHECKING`, starts the 3 s check. |
| `LOSS_CHECK` ends | All three: DiPlay's session appeared from 3 s before to 3 s after the loss, no session of any app is playing, fewer than 3 reclaims in the last 10 minutes | Requests focus again and goes on. If a call or Siri sounds, or the audio mode is not normal, it asks after that ends. |
| `LOSS` | DiPlay's session is playing, or begins to while the radio judges | Yields at once, without waiting for the 3 s, see [After CarPlay music](#after-carplay-music). |
| `LOSS_CHECK` ends | DiPlay's session is there and does not play, another player of music was open since the loss, and no other app's session is playing | Yields until that player closes. An app on the phone opened CarPlay's sound. |
| `LOSS_CHECK` ends | Any other case | Not wanted, `OTHER_APP`. |

### When a gain is missing

Some car firmware takes the focus for a moment and never gives it back.
Without a rule the radio would then stay silent for good.
This rule is always on:

- It begins when the focus is away for a moment, or a request was only delayed, and nobody can be heard any more.
- An ordinary gain comes at once, so for the first 5 s the player stays open for it.
  Then it is closed, because our own muted player would count as active music.
- From there on the radio looks once a second while it is silent, and every 5 s while it is not.
- Silent means: no active music, an audio mode that is normal, no call, Siri or navigation voice, and no session that plays.
  Any sound starts the 10 s again.
- During a call whose player Android lists there is no timer and no look at all.
  A call that only the audio mode shows is looked at every 5 s.
- A refusal starts the 10 s again.

So the radio is back about 11 to 16 s after the last sound.

### Focus without internet

Focus is kept while the radio waits for internet after it once had it.
A `LOSS` in that time is handled in the same way.

### After CarPlay music

The user wants the radio to come back when CarPlay music ends.
"Yields" means: keep the stream ready without a sound, give up focus, set the gate to `CARPLAY_MUSIC`, and stay wanted with the service and all watches running.

"Quiet" means all of these together:

- DiPlay's session is not playing, or is gone.
- No other app's session is playing.
- No call or Siri, and no navigation voice that is not ignored.
- `AudioManager.getMode()` is `MODE_NORMAL`.
- `AudioManager.isMusicActive` is false, or DiPlay's session is there.
  This is what notices an app that plays without a session.
  DiPlay's session is believed instead, because its silent track counted as active music for 6 s after a song in the car.

The last two send no event, so they are looked at each time when the 0.5 s end.
The radio's own player can never count here: it is paused before the wait begins, and before each such look in the other waits.

| Event | Condition | What follows |
|---|---|---|
| Yields | The setting "Resume after CarPlay music" is off, or access is missing | Not wanted, `CARPLAY_MUSIC`. No wait. |
| Yields | The setting is on | `YIELDED`. If all is already quiet, starts the 0.5 s `QUIET` timer. |
| Sessions or voices change | `YIELDED`, now quiet | Starts the `QUIET` timer if it is not running. |
| Sessions or voices change | `YIELDED`, not quiet | Cancels the `QUIET` timer. |
| `QUIET` ends | `YIELDED`, not online | Leaves the wait without asking for focus. `WAITING_FOR_INTERNET`, and the automatic rule applies when internet comes. |
| `QUIET` ends | `YIELDED`, online | Asks for a sound check, because the audio mode sends no event on Android 9. |
| Sound check | `YIELDED`, quiet, mode normal, no active music | Clears the gate and `pauseFailed`, notes `resumedAtMs`, requests focus and connects. |
| Sound check | `YIELDED`, active music without DiPlay's session | Starts the 0.5 s `QUIET` timer again. |
| Sound check | `YIELDED`, the mode was not normal in the last 5 s | Starts the `QUIET` timer again for the rest of the 5 s. |
| Yields | Focus was lost less than 10 s after `resumedAtMs`, for the 3rd time in 10 minutes | From now on the `QUIET` timer lasts 30 s, until fewer than 3 are left in the last 10 minutes. The two apps do not take turns all the time, and the radio still comes back. |
| Yields without a session that plays | An app on the phone opened CarPlay's sound | Waits until no other player with `USAGE_MEDIA` is open. If DiPlay's session plays meanwhile, the ordinary rule holds again. |
| Request failed after a return | | Not wanted, `OTHER_APP`. |
| Network lost or found | `YIELDED` | `online` changes. The held stream closes, and loads again with the next network. |
| Setting switched off | `YIELDED` | Not wanted, `CARPLAY_MUSIC`. |
| Access taken away | `YIELDED` | Not wanted, `CARPLAY_MUSIC`, because the end of the music can no longer be seen. |
| Driver taps Stop | `YIELDED` | Same as Stop in any phase. |

- There is no time limit on the wait.
  It costs the session and playback callbacks, one look every half second while something sounds that sends no event, and the data of the held stream.
- The held stream uses as much data as playing: about 167 MB an hour, measured in the car.
  The user asked for it, so that the radio is back at once.
- During a call the music is paused too, so the mode check matters: it is what keeps the radio out of a call in DiPlay's KX11 call mode, whose usages are hidden.
- If the driver pauses CarPlay music to have quiet, the radio comes back after half a second.
- The iPhone reported no pause when a song was skipped in the car, so half a second is enough, as the user wished.
  It is not 0, because the music also pauses for a call or Siri, and their sound is seen a moment later.
  Stop, "Stay stopped" or the setting prevents that.
- The radio does not come back after another app, because an app without a media session gives no sign when it ends.
  **Assumption**

### Sessions and voices

| Event | Condition | What follows |
|---|---|---|
| Another app's session, DiPlay's included, starts playing | Radio holds focus | Nothing. Focus decides. |
| Access is granted or taken away | Wanted | `access` changes. The new rules apply from the next event. |
| A call or Siri player starts | Wanted | Mutes at once. |
| A call or Siri player goes | No other mute reason | Unmutes, or reconnects if the mute limit had passed. |
| A navigation voice starts | Wanted | Mutes at once and starts the 30 s guidance limit. |
| The navigation voice goes within 30 s | No other mute reason | Unmutes. |
| The navigation voice is still open after 30 s | | It is ignored, and the radio goes on. |
| An ignored navigation voice disappears | | The next one counts again. |

### Network and stream

| Event | Condition | What follows |
|---|---|---|
| Network available | Wanted | Resets the failure count and any wait, returns to the official stream, and connects if nothing mutes. |
| Default network changes | Wanted | Same as "network available", with a new connection. |
| Network lost | Wanted | Disconnects. `WAITING_FOR_INTERNET`. Focus is kept if it was held. |
| Player ready | | `PLAYING`. Starts the 30 s steady timer. |
| Buffering or connecting for 20 s, or 8 s on the relay | Online | Counts as a stream failure. |
| Stream failure | The other stream was not tried in this round | Connects to the other stream at once. |
| Stream failure | Both streams failed in this round | `RETRYING`, waits by the retry table, then starts a round with the official stream. |
| Stream failure | Muted | Disconnects. Reconnects only when the mute reasons end. |
| The live position fell behind the stream's window | | Jumps to live on the same stream. Not a failure. |

The app does not switch back from the relay while the relay plays well.
It returns to the official stream on the next failure, network change or start.
Every round begins with the official stream.
Without a network nothing is tried and nothing is asked.

### Mute, stop and restart

| Event | Condition | What follows |
|---|---|---|
| Muted for 30 s | The official stream | Pauses the player and keeps the stream ready. Still wanted. Focus is not given up. |
| Muted for 30 s | The relay | Disconnects, because the relay cannot move on to the live sound. Still wanted. |
| Mute reasons end | Before 30 s | Unmutes. The sound is live at once. |
| Mute reasons end | After 30 s | Goes on with the held stream, at once. The relay's place is taken by a new connection to the official stream. |
| Driver taps Stop | Any phase | Disconnects, gives up focus, saves "not wanted", stops all watches, ends the service. |
| Gives way (`GAVE_WAY`) | | Same as Stop, but the reason is kept for the screen and widgets. It never resumes by itself. Yielding is different, see [After CarPlay music](#after-carplay-music). |
| Process restarted by Android | Saved "wanted" is from this boot | Automatic start, so it does not take sound from another app. During CarPlay music it yields again. |
| Process restarted by Android | Saved "wanted" is from an earlier boot | Ignored. "Start with the car" decides. |
| The car sleeps and wakes without a new boot | Still wanted | The network is lost and found again, so the radio goes on. |

## How the radio hears about other audio

Three standard Android signals are used.
Each one answers a different question.

| Signal | Question it answers | Permission |
|---|---|---|
| Audio focus | Does another app want the sound? | None |
| Media sessions | Is DiPlay or another app really playing? | Notification access |
| Playback callback | Is a call, Siri or a navigation voice sounding? | None |

All three are watched only while the radio is wanted.

### 1. Audio focus

Focus comes first and is always obeyed.
The request uses these fixed settings:

```kotlin
AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
    .setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    )
    .setWillPauseWhenDucked(true)       // never half volume under another voice
    .setAcceptsDelayedFocusGain(true)   // a tap during a call is granted when the call ends
    .setOnAudioFocusChangeListener(listener, mainHandler)
    .build()
```

- The player uses the same usage and content type.
- Media3's own focus handling is switched off, because the state machine does that work.
- After a permanent loss Android never sends a gain, so the radio must ask again itself.
  After a loss for a moment it should send one, and the radio helps itself if it does not.

### 2. Media sessions

```kotlin
sessionManager.addOnActiveSessionsChangedListener(listener, accessComponent, mainHandler)
sessionManager.getActiveSessions(accessComponent)       // the list at the start
controller.registerCallback(callback, mainHandler)      // play and pause of each session
```

- Each session is asked for its state once, when it appears.
  After that the callback hands over each new state, and only the last one of each session is kept.
- If playing or paused did not change, nothing more happens.
  CarPlay music sends such calls all the time, and they must not cost anything.

- DiPlay's session is found by its package.
  It has three builds, and each of them is CarPlay:

```kotlin
val DIPLAY = setOf("com.shihab.diplay", "com.shihab.diplay.hudtest", "com.shilapi.xcertplay")
```

- If two of them have a session, both are CarPlay: one that plays is enough for "playing", and a pause goes to all of them.
- DiPlay publishes the session right after its focus request, so the session may appear just after the loss.
- Its state follows the iPhone's own now-playing data.
- If the iPhone has sent neither a title nor a time, DiPlay reports "playing" whenever a media stream is open.
  The radio then waits although nothing may sound, and at most two taps on Play switch to it.
- The second tap asks for the pause again, because DiPlay keeps playing when it loses focus.
- A `SecurityException` from these calls means that access is missing.
  The radio then works without this signal.

### 3. Playback callback

```kotlin
audioManager.registerAudioPlaybackCallback(callback, mainHandler)
audioManager.activePlaybackConfigurations               // the list at the start
```

Android lists every started player with its usage, but not the app it belongs to.
Only these usages count:

| Usage | DiPlay uses it for | Rule |
|---|---|---|
| `USAGE_VOICE_COMMUNICATION` | Calls | Silent until it goes |
| `USAGE_ASSISTANT` | Siri | Silent until it goes |
| `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` | Prompts, and perhaps the ringtone of a call | Silent until it goes, at most 30 s |

- DiPlay's voice track counts as started from its first sound until the iPhone closes that stream.
- It is not known whether the iPhone closes the prompt stream after each prompt.
  The 30 s limit keeps an open stream from silencing the radio for the whole trip.
  DiPlay's own notes put the longest prompts at about 15 s.
- The cost of that limit: if the stream stays open, later prompts sound over the radio.
- A ringtone may arrive with the same usage as a prompt.
  Android then gives no way to tell them apart, and the 30 s limit would let the radio play over a phone that rings longer.
  This is looked at in car check 5.
- In DiPlay's KX11 call mode the usages are hidden vendor values.
  DiPlay then takes focus for a while, so signal 1 covers it.

### Pausing CarPlay music

When the driver taps Play while DiPlay's session is playing, the radio asks that session to pause:

```kotlin
diPlayController.transportControls.pause()
```

DiPlay already passes "pause" to the iPhone.
The radio waits up to 3 seconds for the session to leave "playing", then takes focus.
Otherwise it shows "Pause CarPlay music first", and plays when the music ends or the driver taps Play once more.

**Assumption:** without notification access the radio cannot reach that session.
DiPlay does not stop CarPlay music when it loses focus, so both would sound.
If other sound is active at that moment, the radio therefore sends one ordinary pause key first:

```kotlin
audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
```

The radio cannot check the result, so the two may still sound together until the driver pauses one of them.

### Notification access

- Settings shows whether access is on, says what it is for, and says that no notification is read.
- A button opens Android's own page for it.
- If the car's firmware has no such page, Settings shows the command that grants access over ADB.
  The user or the session that works with the car runs it, not the app.

```kotlin
Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
```

```shell
cmd notification allow_listener app.quranradio/app.quranradio.audio.SessionAccessService
```

The listener itself does nothing:

```kotlin
class SessionAccessService : NotificationListenerService() {
    override fun onListenerConnected() = requestUnbind()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit
}
```

**Assumption:** it asks Android to disconnect it as soon as it is connected.
Android 9 checks that access is granted, not that the listener is connected, so media sessions stay readable.
The app is then not woken by every notification.
A connection of this listener is never used as a boot trigger.

### Limits that remain

| Limit | Effect |
|---|---|
| DiPlay's own setting that switches off media-key focus is turned on | CarPlay music starts without a focus loss, and both sound. That setting must stay off, which is its default. |
| The iPhone opens a media stream again, long after CarPlay connected, and plays nothing | DiPlay asks for focus again, and its session says nothing. The radio is silent until that stream closes, and then comes back by itself. In the car Twitter did this for 56 s. One tap brings the radio back earlier. |
| The car's firmware sends no gain after a call that took focus for a while | The radio asks again after 10 silent seconds, see [When a gain is missing](#when-a-gain-is-missing). |
| A phone rings for more than 30 s, and its ringtone arrives as a navigation voice | The radio plays over the rest of the ringing. It is silent again when the call is taken. |
| DiPlay's setting "Calls through the media output (experimental)" is on | A call then looks like CarPlay music, and the radio may come back during it. The setting must stay off. |
| DiPlay's navigation audio channel is not 0 | Prompts no longer show themselves as navigation voices, and may sound over the radio. The channel must stay 0. |
| The car's own FM radio or another source goes past Android's mixer | Android does not report it as active music, so the radio can come back over it. Whether this car does so is unknown, see car check 7. |
| CarPlay sends silent sound all the time | Android reports active music. The radio does not ask for it while DiPlay's session is there, so it comes back all the same. |
| DiPlay has a silent session when the radio starts with the car or waits for the end of CarPlay music | Active music is not asked then, because the open but silent CarPlay track counts as music. An app that plays without a session is not noticed, and the radio can sound over it. |
| CarPlay connects and takes the focus without music | The radio takes it back after 3 s without asking for active music, because its own muted player and the silent CarPlay track both count. |
| The car is switched off and its computer stays on | The radio plays on, or goes on waiting. There is no rule yet, see [Open points](#open-points-only-the-user-can-settle) and car check 21. |
| An app plays without focus and without a media session | The radio does not notice it while it plays itself. It is noticed as active music before any start or return by itself, apart from the two cases above. |
| CarPlay music starts again after the radio took focus back | DiPlay asks for focus again, its session is playing, and the radio yields until the music ends. This is wanted. |

## Streams, data and sound

### Sources

```kotlin
enum class StreamSource(val url: String) {
    OFFICIAL("https://service.webvideocore.net/CL1olYogIrDWvwqiIKK7eCxOS4PStqG9DuEjAr2ZjZQtvS3d4y9r0cvRhvS17SGN/a_7a4vuubc6mo8.m3u8"),
    RELAY("https://stream.radiojar.com/8s5u5tpdtwzuv"),
}
```

| | Official | Relay |
|---|---|---|
| Kind | HLS, AES-128, 5 s segments, 6 in the window | MP3 |
| Order | First | Last resort |
| Rate | Listed 360,872 bit/s, measured 352 kbit/s | Unknown |
| Seen working | Yes, on 24 Dec from a computer | Answered from the car on 23 Dec. On 24 Dec it redirected but sent no sound in seven tries |

### Rules

- Always start from the two addresses above.
  The addresses they lead to carry short-lived tokens and must never be saved, logged or written in code.
- Turn the video track off in the player, and the track for data beside the sound.
  Media3 wakes up 100 times a second for the second one, and nobody reads it.
- Fix the speed at 1, so that a recitation is never stretched to follow the live sound.
- Allow redirects from HTTPS to HTTP in the player's data source, because the relay needs it.
- Allow plain HTTP for `radiojar.com` and its subdomains only.
- Set the fixed name `QuranRadio/1.0` as the user agent for all requests.
  The default one can name the device model.
  **Assumption**
- Use the default network callback.
  Do not require Android's "validated" flag, because the car has no Google services.
- Keep 15 to 30 s of sound in memory.
- While the player plays, use Media3's network wake mode.
  Release it at disconnect.
- While the stream is held, the player is paused and goes on loading.
  Every 10 s, and once more at the return, it moves to the live sound, which is already loaded.
  After a failure it tries again.

```kotlin
player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
    .setTrackTypeDisabled(C.TRACK_TYPE_METADATA, true)
    .build()
```

### Data use

- The official stream uses about 158 MB per hour.
- Sound and picture share each segment, and there is no sound-only version.
  Turning the picture off saves work for the car but no data.
- The schedule adds about 85 KB for each day loaded, so about 170 KB a day.
- A programme picture has 60 to 700 KB.
  With the main screen always open that was at most about 3.7 MB an hour in the sampled days.
- An update has about 4 MB, and only after a tap on "Download".
- The app counts the bytes it receives for streams, schedules, pictures and updates, and shows them as "about".
  Connection overhead is not counted.
- The month is the calendar month in the car's time.
- **Assumption:** totals are saved once a minute while playing and at each stop.
- A session runs from a start to the next stop or giving way.
  Waiting for CarPlay music does not end it.
  Listening time counts only while the phase is `PLAYING`.

### Steady volume

The broadcast swings by about 25 dB between programmes.
The user's web version already solves this, and its numbers are reused as a Kotlin audio processor inside the player.

| Stage | Values |
|---|---|
| Slow gain, once per 100 ms block | Target -22 dB RMS, range -14 to +18 dB, no change below -48 dB, no change within 0.8 dB |
| Slow gain speed | Moves 0.30 of the way when turning down, 0.08 when turning up, smoothed with a time constant of 0.08 s |
| Compressor | Threshold -22 dB, knee 10 dB, ratio 6, attack 5 ms, release 200 ms, make-up gain +11.0 dB |
| Limiter | Threshold -2 dB, knee 0 dB, ratio 20, attack 2 ms, release 50 ms, make-up gain +1.1 dB |
| End | Clip at full scale, so the added gain can never overflow |

**Assumption:** the two make-up gains are written out here because a browser adds them by itself, as the [Web Audio specification](https://www.w3.org/TR/webaudio/#computing-the-makeup-gain) defines, and a Kotlin copy would otherwise be much quieter.
They are 0.6 times the reduction at full scale.

All channels get the same gain.
The gain is worked out for every frame, with one logarithm and one power from small tables instead of two of each from the maths library.
The samples are read and written in bulk, and no array is created while the radio plays, unless a larger buffer arrives.
When steady volume is off, the processor passes the sound through unchanged, in one bulk copy.
The switch works while the radio plays.

## Programme schedule

### Request

```http
POST /api/RadioProgrammeSchedule/GetByDay HTTP/1.1
Host: api.misrquran.gov.eg
Content-Type: application/json
User-Agent: QuranRadio/1.0

{"Date":"2026-12-24"}
```

The service also accepts `{"Date":null}` for today, but the app always sends a date.

### Response

```json
{
  "count": 0,
  "data": [
    {
      "id": "00000000-0000-0000-0000-000000000001",
      "day": "2026-12-24T00:00:00",
      "fromTime": "01:00 AM",
      "toTime": "01:26 AM",
      "title": "اسم البرنامج",
      "description": "وصف قصير للبرنامج ",
      "imageURL": "https://…",
      "episodesUrl": "null",
      "radioProgrammeId": "00000000-0000-0000-0000-000000000002",
      "nodeId": "00000000-0000-0000-0000-000000000003",
      "entityStatus": 4,
      "notify": false
    }
  ],
  "isSuccess": true,
  "errors": []
}
```

The words and ids are invented here, because the real ones belong to the broadcaster.
`count` is 0 even when the list is full, so it is ignored.

A day that is not published yet looks like this:

```json
{
  "count": 0,
  "data": [],
  "additionalMatchingTypes": [],
  "parentId": "00000000-0000-0000-0000-000000000000",
  "isSuccess": true,
  "errors": []
}
```

### Parsing rules

| Case | Rule |
|---|---|
| Fields used | `day`, `fromTime`, `toTime`, `title`, `description`, `imageURL`. All others are ignored, and unknown fields are allowed. |
| Extra spaces | Trim titles and descriptions. Turn repeated spaces into one. About 40% of the sampled titles have stray spaces. |
| CRLF | Turn `\r\n` into `\n`, and drop empty lines at the start and end. |
| Missing, blank or `"null"` description | Treat as no description. None was missing in the five sampled days, but the app must accept it. |
| Missing, blank or `"null"` title | Skip the item. |
| Times | `hh:mm AM` or `hh:mm PM`, read without the car's language. `12:xx AM` is hour 0. An item with another form is skipped. |
| Inclusive end | `toTime` is the last minute of the programme. Add one minute to get the real end. |
| Midnight hour | The list runs from 01:00 to 00:59. Items that start from 00:00 to 00:59 belong to the next calendar day in Cairo, but to this list. |
| End before start | The programme crosses midnight. Add a day to the end. |
| Order | Sort by start time. Do not trust the order received. |
| Overlap | The later start wins. |
| Irregular gap | Nothing is invented. Between two programmes the app says "No programme listed for this time" and still shows the next one. Example: on 23 Dec one item ended at 09:47 and the next began at 09:58. |
| Empty `data` with `isSuccess` true | Not published yet. |
| `isSuccess` false, a status other than 200, bad JSON, a wrong `day`, or no usable item | Failed. The saved list stays. |
| Body larger than 1 MB | Failed. **Assumption**, as a safety limit. |

Titles and descriptions are shown exactly as published apart from these space rules.
The app does not take a reciter's name out of a title and never adds one.

### Which list is used

```kotlin
// The list for a date runs from 01:00 on that date to 00:59 on the next, in Cairo.
fun listDate(instant: Instant): LocalDate = wallTime(instant).minusHours(1).toLocalDate()
```

The official website uses the calendar date in the midnight hour instead.
The two differ by a few minutes at most.

### When it is loaded

- Once per Cairo list day, the app loads today and tomorrow, while the radio is wanted and the car is online.
- **Assumption:** opening the app's screen while online also loads them if they are due, even when the radio is stopped.
  Otherwise the details would be empty.
- Lists are saved on the device, so late internet still shows today's programmes if they were loaded the day before.
  While the radio waits for internet it reads the saved lists once.
- The schedule is published about one day ahead. "Not published yet" for tomorrow is normal.
- **Assumption:** after a failure the app tries again after 1, 5, 15 and then every 60 minutes.
  An unpublished day is asked for again after 60 minutes.
  Both happen only while the radio is wanted or the screen is open.
- Lists older than yesterday are deleted.

### When it fails

| Situation | Programme panel |
|---|---|
| A saved list for now exists | Shows it. The failure is silent. |
| No list, first load running | "Loading the schedule" |
| No list, offline or failed | "Schedule not available" |
| The day is not published | "The broadcaster has not published this day yet" |

The radio never waits for the schedule and never stops because of it.

## Programme picture

| Topic | Rule |
|---|---|
| Where | On the main screen only. Never in a widget, the notification or the list |
| When | Only while the main screen can be seen. The picture leaves the memory with it |
| Address | From the schedule, HTTPS only. No redirect is followed |
| Size | A body of more than 1.5 MB is refused. The picture is decoded down to the shown size |
| Disk | At most 8 MB in the cache folder, the oldest goes first. The file name is a hash of the address |
| Log | A failure is logged without the address |
| Failure | There is simply no picture. The text takes its place, and nothing waits |
| Library | None |

In the sampled days all addresses used HTTPS and one host, `quoranmediastg.blob.core.windows.net`.

## Time, dates and prayer times

### Cairo time

The car's zone data may be from before 2023 and know nothing of Egypt's summer time.
It would then be wrong by one hour all summer.
The app uses its own rule:

| Period in Cairo | Offset |
|---|---|
| From the last Friday of April, 00:00 | UTC+3 |
| From the last Thursday of October, 24:00 summer time | UTC+2 |

Check values for 2026:

```text
2026-04-23T21:59:59Z  +02:00
2026-04-23T22:00:00Z  +03:00
2026-10-29T20:59:59Z  +03:00
2026-10-29T21:00:00Z  +02:00
```

- For a wall time that happens twice in October, the first one is used.
- For a wall time that is skipped in April, the time is moved forward by one hour.
- If Egypt changes its law, the app needs an update.

### Times on the screen

- Programme and prayer times are shown in the car's local time, on the screen and in the widgets.
- Minutes left and the countdown on the screen are refreshed at least every 30 s while it can be seen.
- They follow the car's 12-hour or 24-hour setting.
- Cairo is named only where the time is Cairo's own.
- When the scheduled programme's title starts with "أذان ", the panel adds "Adhan at Cairo's time, not yours".
  It is left out when the car's zone is Cairo.
- **Assumption:** if the car's clock is earlier than the day the app was built, the clock is not set yet.
  The app then hides the programme, dates and prayer times.

### Dates

- The Gregorian and Hijri dates use the car's local day.
- The Hijri date is the calculated Umm al-Qura calendar from `java.time.chrono.HijrahDate`.
- It changes at midnight, and it can differ by a day from a local moon sighting.
  "About" says so.
- Check value: 24 December 2026 is 15 Rajab 1448.
  The broadcaster's site shows the same date.

### Prayer times

| Topic | Rule |
|---|---|
| Calculation | The adhan2 library, on the device, with no internet |
| Automatic method, zone `Asia/Riyadh` | Umm al-Qura |
| Automatic method, zone `Africa/Cairo` | Egyptian |
| Automatic method, any other zone | Muslim World League |
| Manual choice | The same three methods, in Settings |
| Umm al-Qura in Ramadan | Add 30 minutes to Isha |
| Asr | Standard (`Madhab.SHAFI`). **Assumption**: Hanafi Asr is later and is not offered. |
| Shown | The next prayer on the main screen. All six times above the programme list. The five prayers in the widget. The method is in the settings |
| Next prayer | The next of the five prayers. Sunrise is not one. After Isha it is tomorrow's Fajr. |
| Iqama | After an adhan the main screen and the widget count down to the iqama first, only with Umm al-Qura. See the table below |
| No position | No times, and a button "Show prayer times". Cairo is never used as a silent replacement. |

The minutes until the iqama are those of the Saudi Ministry of Islamic Affairs, added at the user's wish after version 0.2.0:

| Prayer | Minutes from the adhan to the iqama | In Ramadan |
| --- | --- | --- |
| Fajr | 25 | 15 |
| Dhuhr | 20, and none on Friday | The same |
| Asr | 20 | The same |
| Maghrib | 10 | The same |
| Isha | 20 | 15 |

The library works in UTC.
The app turns the results into the car's local time.

### Position

- The app asks for the location permission only when the driver taps "Show prayer times".
  It never asks at boot.
- **Assumption:** the last known GPS position is read when the radio starts and when the screen opens.
  This does not switch the GPS on.
- **Assumption:** if the kept position is older than 24 hours and the screen is open, the app asks GPS for one new position and waits at most 60 seconds.
- **Assumption:** the kept position is rounded to 0.01 degrees, about 1 km, which is close enough for prayer times.
- The user reported on 24 December that the car has no GPS.
  So the open screen asks at the same time for the approximate place of the internet address, under the same permission and the same 24 hours.
- A position from the GPS always replaces an approximate one.
  An approximate one replaces only a GPS position that is older than 24 hours.
- The answer is refused if its numbers are not a real place, if it may be wrong by more than 100 km, or if its time zone has another UTC offset now than the car's zone.
  A phone abroad or a VPN gives a place far away, and wrong prayer times are worse than none.
- After a failure the app asks again only at the next opening of the screen, or when internet comes back while it is open.
- "About" shows when the position was last updated, and for an approximate one that it comes from the internet connection, with the city.
- The position never leaves the device.
  The service sees the internet address, as every server does.

```http
GET /v1/ip/geo.json HTTP/1.1
Host: get.geojs.io
User-Agent: QuranRadio/1.0
```

The parts of the answer that the app reads:

```json
{
  "city": "Riyadh",
  "latitude": "24.7136",
  "longitude": "46.6753",
  "accuracy": 20,
  "timezone": "Asia/Riyadh"
}
```

## Look

### Colours

Two accents only: green means sound, and amber means time.
A state is always given in words too, never by colour alone.
The purple web look and the broadcaster's logo are not used.

| Colour | Night | Day |
|---|---|---|
| Ground | `#0A1512` | `#EDF3EF` |
| Rows, and programmes that are not on air | `#12211B` | `#DFE9E3` |
| Small buttons | `#15261F` | `#D3E1D9` |
| The programme on air, and Stop on a widget | `#24473A` | `#A3CDB8` |
| The large Stop button | `#1B3028` | `#FFFFFF` |
| Its line | `#5C7A6D` | `#5F8072` |
| Text | `#EAF2EC` | `#0D1F18` |
| Second text | `#A3B8AD` | `#3C5548` |
| The line under the dial | `#8FA69A` | `#3C5548` |
| Titles that are not on air | `#B5C8BE` | `#2C4438` |
| Ticks of the dial | `#4A6257` | `#8FA69A` |
| Green: live, Play, a switch that is on | `#66DDA8` | `#086B44` |
| Text on green | `#062016` | `#FFFFFF` |
| Amber: now, minutes left, the next prayer | `#F0BE68` | `#754400` |
| Text on amber | `#0A1512` | `#FFFFFF` |
| A switch that is off | `#2B4138` | `#B4C7BC` |
| Ground of the widgets | `#0E1B16` | `#F4F8F5` |

- Every text has a contrast of at least 4.5 to 1 against what is behind it, by day and by night.
- Three graphics are fainter than 3 to 1 on purpose, because words beside them say the same: the small ticks of the dial (2.81 by night, 2.31 by day), the line around Stop by night (2.97), and the track of a switch that is off (1.52 and 1.43).
- A test measures all pairs and fails if one gets worse.

### Day and night

The user reports that the car changes between light and dark by itself, also in a tunnel.

| Setting "Appearance" | Effect |
|---|---|
| Same as the car | Default. The app and the widgets follow the car |
| Light, Dark | Fixed. **Assumption:** a driver may want one look always |

- Android tells an app of such a change as `uiMode`.
  That the car's own change arrives this way is not yet tested.
- The app follows each change at once, however close together two of them come.
- Only the colours change.
  The sound, the player, the service, the focus, all timers, the picture, the schedule, the open page, its scroll place and an open row stay as they are.
- A car that says neither day nor night gets the dark look.
- With a fixed look, Android still draws the first empty window in the car's own colour for a moment.

### Letters

- [IBM Plex Sans Arabic](https://github.com/IBM/plex) is part of the app, in two weights, for both languages.
  Its licence is the SIL Open Font License 1.1, shown in "About".
- All its digits have the same width, so the times do not jump.
- Widgets use the car's own font, because the home screen draws them.
- Sizes on the screens follow the car's text size.
- Letters have 32 or 24 dp in the car's normal size, and never less than 20.

## Main screen

### Layout rules

- One main screen, plus the programme list, the settings and "About".
- Written in Compose, for 1920x720 landscape first, with the car's system bar on the left.
- The car reports `w1760dp h656dp 160dpi`: the app's window is 1760 x 656 dp without the system bars, at density 1.
- Buttons, letters and the picture keep the sizes of this document in every window, and the space between them grows.
  A trial with everything 1.37 times larger was too large for the user.
- The large button, the picture and the texts beside them start on one line, and the button and the picture end on one line.
- The main screen must fit without scrolling from 360 dp in height.
- **Assumption:** in a window narrower than 600 dp everything stacks and scrolls.
- Every target is at least 76 dp high and wide.
  Two targets are 23 dp apart, and the rows of the settings 16 dp, see [Exceptions](#exceptions-with-their-reasons).
- No typing anywhere, and nothing moves by itself except the dial once a minute.

### English, playing

```text
+---+-------------------------------------------------------------------------------------+
|   |  *  Live                                                     [ Today ] [ Settings ] |
| s |     Official stream · 42 min · about 111 MB                                         |
| y |  +----------+  +-----------------+  Scheduled now                 Next prayer       |
| s |  |          |  |                 |  [Programme title, Arabic]     Asr       14:51   |
| t |  |   STOP   |  |    [picture]    |  14:09 – 14:36   17 min left   31 min left       |
| e |  |          |  |                 |  [Description, Arabic]         Thu 24 December   |
| m |  +----------+  +-----------------+                                15 Rajab 1448     |
|   |           |                                                                         |
| b |  [ title ]|[ title on air ][ ][ ]           [ title ][ title               ]        |
| a |  ' ' ' ' '|' ' ' ' | ' ' ' ' | ' ' | ' ' ' ' | ' ' ' ' ' ' ' | ' ' ' ' ' ' ' |      |
| r |        [14:20]   14:30     14:45  Asr      15:00           15:15           15:30    |
|   |  Next  14:37  [title, Arabic]                     From the broadcaster's schedule   |
+---+-------------------------------------------------------------------------------------+
```

The line under the state says what is played, for how long, and the data of this session.
The total of this month stands there while the radio is stopped.

### Waiting for CarPlay music, and no position yet

- While the radio waits for CarPlay music, the large button is Play, which switches to the radio now.
  The line under the state says "The radio comes back by itself".
  A second button, "Stay stopped", ends the wait.
- The notification offers Play and Stop in that phase.
- Without a position the place of the next prayer has the button "Show prayer times".
- Without a schedule the place of the programme says why, and the dial shows only the time.

Unlike the widgets, the open screen may show the schedule while the radio is stopped, because the screen keeps it up to date.

### The dial

The schedule stands on a scale like that of an old radio.

| Rule | Value |
|---|---|
| Width | 100 minutes. Now is fixed at minute 20, so 80 minutes lie ahead |
| Direction | From left to right in English, from right to left in Arabic |
| Blocks | Whole minutes from the schedule. A gap in the list stays empty |
| Titles | Whole, on at most two lines, on the wider side of the needle. A title that does not fit is left out |
| Marks | A small tick each minute, a label each quarter of an hour, and the next prayer in amber |
| Labels that would touch | The needle's stays, then the prayer's, then the quarters |
| Refresh | With the minute, only while it can be seen |

### When space is short

| Order | What goes |
|---|---|
| 1 | The lines of the description |
| 2 | The Gregorian date, then the Hijri date |
| 3 | The picture loses its sides but not its height, and goes below 160 dp in width |
| Below 440 dp in height | Smaller gaps, one line of titles on the dial, and "Stay stopped" beside Play |
| Never | The large button, the state, the title and the needle |

If the car uses larger letters, the page scrolls instead of losing its end.

### Right to left

- In Arabic everything is mirrored, the dial as well.
  The car's system bar stays on the left.
- Programme text is always Arabic and is always laid out right to left, also inside the English screen.
- Digits are Latin (0-9) in both languages.
- A time range is kept as one piece, so its start and end never swap.
- Arabic counts in six forms, so minutes and hours use all of them.

### Programme list

- Opens from "Today".
- Shows the list for the current Cairo list day: time in the car's local time, and title.
- Above it stand all six times of the day, with the next one in amber.
- Scrolls to the scheduled programme, which is marked with the word "Now".
- Rows are at least 76 dp high.
  A tap opens the description in the same row.
- The top line says "From the broadcaster's schedule".

### Settings

Two columns of rows, or one column below 600 dp in width.

| Setting | Values | Default |
|---|---|---|
| Start with the car | On, off | On |
| Resume after CarPlay music | On, off | On |
| Steady volume | On, off | On |
| Notification access | Shows on or off, how to grant it, and what works without it | Off until granted |
| Language | Same as the car, Arabic, English | Same as the car |
| Appearance | Same as the car, Light, Dark | Same as the car |
| Prayer time method | Automatic, Umm al-Qura, Egyptian, Muslim World League | Automatic |
| About | Opens its page. Says "Update available" when there is one | |

"Same as the car" means Arabic when the car is in Arabic, and English for any other language.

### About

- One large card with the version, and with the update as described in [Updates](#updates).
- "Event log": show, clear.
- "Sources and licences": where sound, schedule and the approximate place come from, that the app is unofficial, the licence and that there is no warranty, the address of the source code, and every licence text.
  All of it works without internet.
- The note on the Hijri date, and the time of the last position.

## Widgets

### Shared rules

- All use plain `RemoteViews`, see [Exceptions](#exceptions-with-their-reasons).
- Play and Stop are two different actions.
  A widget that is out of date can never do the opposite of its label.
- Play starts the foreground service directly.
- Stop goes to the app's own receiver.
  If the radio is not running, it only redraws the widget.
- A tap outside the button opens the app.
- Widgets are redrawn only when something they show changes.
  While the radio is wanted, one in-app timer waits for the next programme or prayer change.
- Android's own periodic update is off.
  The prayer widget has the only alarm of the app, see below.
- A widget that would look the same is not sent again.
- When the radio is stopped, gave way or waits for CarPlay music, the first two show only the name, the state and Play.
  Old programme data is never left on them.
- When the process starts, the widgets are redrawn, so a state left by a killed process is corrected.
- Texts are set by the app in its own language.
  There are layout files for left to right and right to left, because the home screen may use another language.
- No letter is ever cut.
  A widget cannot measure itself, and a line of Arabic is about 41 dp high where a line of Latin letters is 28.
  So the app measures every text before it sends it, and leaves a line out if it does not fit whole.
- Only a title of the station may be shortened, because it can be longer than any widget.
  It loses whole words at its end and then ends with "…".
- Small widgets have shorter words for the state, see [States](#states).

### "Play", compact, 2x1

```text
playing                          stopped
+--------------------------+     +--------------------------+
| Quran Radio     [ STOP ] |     | Quran Radio     [ PLAY ] |
| Live                     |     | Stopped                  |
+--------------------------+     +--------------------------+
```

```text
one cell high or narrow
+-----------+     +-----------+
| [] Stop   |     | |> Play   |
+-----------+     +-----------+
```

- Below 250 dp in width or 90 dp in height it is only the button, with its sign and its word.
  Beside a button of 76 dp there is no room for whole words, and "Li…" helps nobody.
- From there on it shows the state in at most two lines, and the name if that fits too.

**Assumption:** the whole compact widget is the button, because one home screen cell may be too low for a 76 dp button.
It is the one exception to "a tap outside the button opens the app".

### "On air", wide, 4x2

```text
playing
+----------------------------------------------------+
| Live                                    +--------+ |
| [Programme title, Arabic]               |        | |
| Scheduled  14:09 – 14:36                |  STOP  | |
| 14:37  [Programme title, Arabic]        |        | |
|                                         +--------+ |
+----------------------------------------------------+

stopped
+----------------------------------------------------+
|                                         +--------+ |
| Quran Radio                             |  PLAY  | |
| Stopped                                 |        | |
|                                         +--------+ |
+----------------------------------------------------+
```

- The button fills the full height on the end side and is at least 76 dp wide.
- The state may take two lines, every other text takes one.
- The next programme is there from 195 dp in height, and the time from 130 dp.
  Each of them also needs its full height.
  In the smallest width the word "Scheduled" goes.
  The state, the programme and the button always stay.
- Below 170 dp in height or 400 dp in width it uses the short words for the state and smaller letters.
- If there is no programme, that line is left out.
- It says nothing about prayers and has no countdown.
  "Prayer times" does that.

### "Prayer times", 4x2

```text
+----------------------------------------------------+
| Asr  14:51                          15 Rajab 1448  |
| 1:38:59                                            |
|  Fajr     Dhuhr     [Asr]     Maghrib    Isha      |
|  05:11    11:53     14:51      17:11     18:41     |
+----------------------------------------------------+
```

It must be right while the radio is stopped and the app does not run, so it has a life of its own.

| Topic | Rule |
|---|---|
| Countdown | Android's `Chronometer` counts in the home screen, only while it can be seen. The app does not run for it. The home screen writes its digits in the car's language |
| Next change | One exact alarm at the awaited iqama, the next prayer or local midnight, whichever is first. Each one sets the next |
| Kind of alarm | `AlarmManager.RTC`, which does not wake a sleeping car. It then comes when the car wakes |
| Life of the alarm | Only while such a widget is placed. The last one takes it along |
| New clock or time zone | The widget is drawn again. Its receiver is switched off while no such widget is placed |
| No position | "Open the app to show prayer times" |
| Small | Below 176 dp in height or 400 dp in width the five times go, and the Hijri date loses its year |
| A long Hijri date | It stands beside the prayer, or on a line of its own below the countdown. If neither has room, first the year goes, and then the date |
| No position in the smallest size | No Hijri date, so that the sentence is whole |
| After Isha | The next one is tomorrow's Fajr, and none of today's five is marked |

### Colours and direction

- A widget names its colours, and the home screen looks them up for day or night.
  The app never sends a colour, so a widget can change while the app does not run.
- With a fixed look the widget uses files with that look.
- If the home screen does not draw again after a change, the old colours stay until the next update.
  The app draws again at once if it is running.
  Other apps met [the same limit](https://github.com/expo/expo/issues/55833), so this is checked in the car.

```text
right to left
+--------------------------+     +----------------------------------------------------+
| [ STOP ]        app name |     | +--------+                                   state |
|                    state |     | |  STOP  |                         programme title |
+--------------------------+     | +--------+            next programme          time |
                                 +----------------------------------------------------+
```

### Sizes

| Widget | `minWidth` | `minHeight` | Cells |
|---|---|---|---|
| Play | 110 dp | 40 dp | 2x1 |
| On air | 250 dp | 110 dp | 4x2 |
| Prayer times | 250 dp | 110 dp | 4x2 |

```xml
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="250dp"
    android:minHeight="110dp"
    android:targetCellWidth="4"
    android:targetCellHeight="2"
    android:resizeMode="horizontal|vertical"
    android:updatePeriodMillis="0"
    android:widgetCategory="home_screen"
    android:initialLayout="@layout/widget_prayer_ltr" />
```

The dp values are the usual minimums for these cells.
How large the cells of the car's home screen are is unknown.

## Wording in English and Arabic

### States

| Phase | Reason | English | Arabic | Button |
|---|---|---|---|---|
| `STOPPED` | | Stopped | متوقف | Play |
| `GAVE_WAY` | `CARPLAY_MUSIC` | Stopped for CarPlay music | توقّف لأن CarPlay يشغّل الصوت | Play |
| `GAVE_WAY` | `OTHER_APP` | Stopped for another app | توقّف لأن تطبيقًا آخر يستخدم الصوت | Play |
| `YIELDED` | | Waiting for CarPlay music to end | في انتظار انتهاء موسيقى CarPlay | Play |
| `YIELDED` | `pauseFailed` is true | Pause CarPlay music first | أوقف موسيقى CarPlay أولًا | Play |
| `CHECKING_SOUND` | | Paused for a moment | توقّف مؤقت | Stop |
| `WAITING_FOR_INTERNET` | | Waiting for internet | في انتظار الإنترنت | Stop |
| `WAITING_FOR_QUIET` | | Waiting for other sound to end | في انتظار انتهاء صوت آخر | Stop |
| `PAUSING_CARPLAY` | | Pausing CarPlay music | جارٍ إيقاف موسيقى CarPlay | Stop |
| `INTERRUPTED` | A call or Siri player | Paused for a call or assistant | توقّف مؤقت لمكالمة أو مساعد صوتي | Stop |
| `INTERRUPTED` | A navigation voice | Paused for directions | توقّف مؤقت لإرشادات الطريق | Stop |
| `INTERRUPTED` | Focus lost for now | Paused for a moment | توقّف مؤقت | Stop |
| `RETRYING` | | No sound from the station. Trying again | لا يصل البث. جارٍ المحاولة مرة أخرى | Stop |
| `CONNECTING` | | Connecting | جارٍ الاتصال | Stop |
| `PLAYING` | | Live | مباشر | Stop |

If two interruption reasons are true, the first of the three rows wins.

Small widgets say these states in fewer words:

| State | English | Arabic |
|---|---|---|
| Stopped for CarPlay music | Stopped for CarPlay | توقّف لأجل CarPlay |
| Stopped for another app | Stopped for another app | توقّف لتطبيق آخر |
| Waiting for CarPlay music to end | Waiting for CarPlay | في انتظار CarPlay |
| Pause CarPlay music first | Pause CarPlay first | أوقف CarPlay أولًا |
| Waiting for other sound to end | Waiting for silence | في انتظار الهدوء |
| Pausing CarPlay music | Pausing CarPlay | جارٍ إيقاف CarPlay |
| Paused for a call or assistant | Paused for a call | توقّف لمكالمة |
| Paused for directions | Paused for directions | توقّف للإرشادات |
| No sound from the station. Trying again | Trying again | محاولة أخرى |

### Other texts

`%1$s` and `%2$s` stand for a number, a time, a version or a size.

| English | Arabic |
|---|---|
| Quran Radio | إذاعة القرآن الكريم |
| The radio comes back by itself | يعود الراديو وحده بعد انتهائها |
| Play | تشغيل |
| Stop | إيقاف |
| Stay stopped | إبقاء الراديو متوقفًا |
| Official stream | البث الرسمي |
| Relay stream | البث البديل |
| Scheduled now | في جدول البرامج الآن |
| Scheduled | في الجدول |
| %1$s left | باقي %1$s |
| Next programme | البرنامج التالي |
| Next | التالي |
| Now | الآن |
| Today | برامج اليوم |
| From the broadcaster's schedule | من جدول برامج الإذاعة |
| Loading the schedule | جارٍ تحميل جدول البرامج |
| Schedule not available | جدول البرامج غير متاح |
| The broadcaster has not published this day yet | لم تنشر الإذاعة برامج هذا اليوم بعد |
| No programme listed for this time | لا يوجد برنامج مدرج في هذا الوقت |
| Adhan at Cairo's time, not yours | الأذان حسب توقيت القاهرة، وليس توقيتك |
| Next prayer | الصلاة التالية |
| Iqama | الإقامة |
| %1$s iqama | إقامة %1$s |
| Show prayer times | عرض مواقيت الصلاة |
| Prayer times | مواقيت الصلاة |
| Open the app to show prayer times | افتح التطبيق لعرض مواقيت الصلاة |
| Finding the car's position | جارٍ تحديد موقع السيارة |
| Position not available | الموقع غير متاح |
| Fajr | الفجر |
| Sunrise | الشروق |
| Dhuhr | الظهر |
| Asr | العصر |
| Maghrib | المغرب |
| Isha | العشاء |
| about %1$s | نحو %1$s |
| About %1$s this month | نحو %1$s هذا الشهر |
| Settings | الإعدادات |
| Start with the car | التشغيل مع السيارة |
| Resume after CarPlay music | العودة بعد موسيقى CarPlay |
| Steady volume | تثبيت الصوت |
| Language | اللغة |
| Same as the car | مثل لغة السيارة |
| Appearance | المظهر |
| Same as the car | مثل السيارة |
| Light | فاتح |
| Dark | داكن |
| Prayer time method | طريقة حساب المواقيت |
| Automatic | تلقائي |
| Umm al-Qura | أم القرى |
| Egyptian | الهيئة المصرية |
| Muslim World League | رابطة العالم الإسلامي |
| Notification access | الوصول إلى الإشعارات |
| On | مفعّل |
| Off | غير مفعّل |
| Open the car's settings | فتح إعدادات السيارة |
| Lets the radio see whether CarPlay is playing. It reads no notifications | يتيح للراديو معرفة ما إذا كان CarPlay يشغّل الصوت. لا يقرأ أي إشعارات |
| Without it, the radio stops when CarPlay takes the sound, and one tap brings it back | بدونه يتوقف الراديو عندما يأخذ CarPlay الصوت، وتعيده لمسة واحدة |
| Event log | سجل الأحداث |
| Show | عرض |
| Clear | مسح |
| About | حول التطبيق |
| Version, event log | الإصدار وسجل الأحداث |
| The Hijri date is calculated and can differ by a day | التاريخ الهجري محسوب وقد يختلف يومًا |
| On air | على الهواء |
| Back | رجوع |
| Version %1$s | الإصدار %1$s |
| If the car has no such page, run this over ADB | إذا لم توجد هذه الصفحة في السيارة، فشغّل هذا الأمر عبر ADB |
| Sound and schedule: the Quran radio in Cairo, misrquran.gov.eg | الصوت وجدول البرامج: إذاعة القرآن الكريم من القاهرة، misrquran.gov.eg |
| Unofficial app, not connected to the broadcaster | تطبيق غير رسمي ولا صلة له بالإذاعة |
| Free software under the GNU General Public License, version 3. It comes with no warranty | برنامج حر برخصة غنو العمومية العامة، الإصدار 3، ودون أي ضمان |
| Source code: %1$s | الشيفرة المصدرية: %1$s |
| Also inside: AndroidX, Media3, Kotlin, coroutines, kotlinx-datetime, Okio, Guava and JSpecify (Apache 2.0), adhan2 (MIT), Protocol Buffers (BSD), IBM Plex Sans Arabic (OFL 1.1) | يحتوي أيضًا على: AndroidX وMedia3 وKotlin وcoroutines وkotlinx-datetime وOkio وGuava وJSpecify (Apache 2.0)، وadhan2 (MIT)، وProtocol Buffers (BSD)، وIBM Plex Sans Arabic (OFL 1.1) |
| Sources and licences | المصادر والتراخيص |
| Last position: %1$s | آخر تحديد للموقع: %1$s |
| Last position: %1$s. Approximate, from the internet connection | آخر تحديد للموقع: %1$s. موقع تقريبي من اتصال الإنترنت |
| Last position: %1$s, near %2$s. Approximate, from the internet connection | آخر تحديد للموقع: %1$s، قرب %2$s. موقع تقريبي من اتصال الإنترنت |
| Approximate position from the internet connection: geojs.io. It sees the internet address, as every website does | الموقع التقريبي من اتصال الإنترنت: geojs.io. ترى هذه الخدمة عنوان الإنترنت كما يراه أي موقع |
| %1$s MB | %1$s م.ب |
| %1$s GB | %1$s غ.ب |

Counted things:

| English | Arabic |
|---|---|
| 1 min, 2 min, 3 min, 11 min | دقيقة، دقيقتان، 3 دقائق، 11 دقيقة |

### Texts of an update

One card on the "About" page.
The first four states are drawn, the others use the same card.

| State | Line 1 | Line 2 | Button |
|---|---|---|---|
| No repository set | Version 1.1 · الإصدار 1.1 | | |
| Up to date | Up to date · التطبيق محدّث | Version 1.1 · الإصدار 1.1 | Check now · التحقق الآن |
| Update found | Update 1.2 available · يتوفر تحديث 1.2 | 6 MB from GitHub · 6 م.ب من GitHub | Download · تنزيل |
| Downloading | Downloading 1.2 · جارٍ تنزيل 1.2 | 3.7 of 6 MB · 3.7 من 6 م.ب | Cancel · إلغاء |
| Ready | Version 1.2 is ready · الإصدار 1.2 جاهز | Install when parked · ثبّت التحديث والسيارة متوقفة | Install · تثبيت |
| Never checked | Version 1.1 · الإصدار 1.1 | Not checked for updates yet · لم يُجرَ التحقق من التحديثات بعد | Check now · التحقق الآن |
| Checking | Checking for updates · جارٍ التحقق من التحديثات | Version 1.1 · الإصدار 1.1 |  |
| Check failed | Could not check for updates · تعذّر التحقق من التحديثات | Check the internet connection · تأكد من الاتصال بالإنترنت | Check now · التحقق الآن |
| Download broke | Update 1.2 available · يتوفر تحديث 1.2 | The download did not finish · لم يكتمل التنزيل | Download · تنزيل |
| Wrong file | Update 1.2 was refused · رُفض التحديث 1.2 | The file was not right and was deleted · الملف غير صحيح وقد حُذف | Check now · التحقق الآن |
| No space for the download | Update 1.2 available · يتوفر تحديث 1.2 | Not enough space in the car · لا توجد مساحة كافية في السيارة | Download · تنزيل |
| Handing the file to Android | Installing 1.2 · جارٍ تثبيت 1.2 | | |
| Android asks the driver | Installing 1.2 · جارٍ تثبيت 1.2 | Confirm on the car's screen · أكّد التثبيت على شاشة السيارة | Cancel · إلغاء |
| Car does not allow it | Version 1.2 was not installed · لم يُثبَّت الإصدار 1.2 | The car does not let this app install · السيارة لا تسمح لهذا التطبيق بالتثبيت | Install · تثبيت |
| Car refused the file | Version 1.2 was not installed · لم يُثبَّت الإصدار 1.2 | The car refused the file · رفضت السيارة الملف | Install · تثبيت |
| No space for the installation | Version 1.2 was not installed · لم يُثبَّت الإصدار 1.2 | Not enough space in the car · لا توجد مساحة كافية في السيارة | Install · تثبيت |

In the settings the row "About" says Update available · يتوفر تحديث.
When the car does not allow it, the card also says: Allow this app to install in the car's settings, then tap Install again · اسمح لهذا التطبيق بالتثبيت من إعدادات السيارة، ثم اضغط تثبيت مرة أخرى.

## Start with the car

### Triggers

| Trigger | Why |
|---|---|
| `LOCKED_BOOT_COMPLETED`, then the user unlock | Reported to arrive on this car |
| `BOOT_COMPLETED` | The normal path. This car's firmware is reported to hold it back from other apps |
| The widgets' own update after unlock | Android 9 sends it to every app with a placed widget |

The first trigger wins, and the radio starts by itself at most once per boot.
The user first wanted a start in the background, and changed this after the first drive: the app's screen comes to the front.
While the car starts, other apps still open their pages, so the app opens its screen at once and looks again after 4, 8 and 12 s.
After that it never opens by itself.
From Android 10 on, an app may not open a page from the background, and only the sound starts.

### Rules

1. If "Start with the car" is off, the radio does not start.
   Only a check for updates may be left to Android, see [Updates](#updates).
2. If the user is still locked, register for `ACTION_USER_UNLOCKED` in code and touch no normal storage before it arrives.
   This includes the `Application` class.
3. Hold the boot broadcast for at most 5 seconds.
4. Compare `Settings.Global.BOOT_COUNT` with the saved value.
   If they are equal, this boot was already handled.
5. Save the boot count, open the main screen, then send an automatic start.
6. If the boot count cannot be read, only the first trigger in this process counts.

Rule 1 needs normal storage, so it is checked after the unlock in rule 2.

**Assumption:** a widget update counts as a boot trigger only in the first 3 minutes after the car's computer starts.
The same update also arrives when a widget is placed or the app is replaced, and that must not start the radio during a drive.

If the driver taps Play or Stop before the first trigger, that boot also counts as handled.
Android sends no boot trigger to an app that was never opened, so the app must be opened once after the first install.

### After the start

- An automatic start does not take sound from anything already playing.
  It waits for CarPlay music and calls to end, and up to 60 seconds for any other sound, then gives way.
- Without internet it waits with no time limit, no polling and no wake lock.
- The notification shows "Waiting for internet", and Stop ends the wait.
- A radio that the driver stopped stays stopped until the next boot or the next tap.
- If the car only sleeps between drives, there is no new boot.
  A radio that was still wanted goes on when internet returns, and a stopped one stays stopped.

## Updates

The app looks for a newer version of itself on GitHub, and installs it when the driver asks for it.
While no repository is set in the build, all of this is off, and the app is complete without it.

### Where an update comes from

The public repository holds the source code, and its releases hold the app.
Each release has exactly two files:

```http
GET /OWNER/REPOSITORY/releases/latest/download/update.json HTTP/1.1
Host: github.com
User-Agent: QuranRadio/1.0
```

```json
{
  "versionCode": 12,
  "versionName": "1.2",
  "minSdk": 28,
  "size": 3890316,
  "sha256": "6079086f05ed4dea4bb47e0e3c0f84d0233e95109ea33b6e0f1ffddb2fc5f8f1",
  "notes": {
    "en": "What is new, at most 500 characters.",
    "ar": "الجديد في هذا الإصدار."
  }
}
```

The second file is `quran-radio.apk`.
It is loaded from the release of exactly the announced version:

```http
GET /OWNER/REPOSITORY/releases/download/v1.2/quran-radio.apk HTTP/1.1
Host: github.com
User-Agent: QuranRadio/1.0
```

If a newer release comes out between the two requests, the two files can then never belong to different versions.
The version name becomes a part of this address, so it may hold only digits and dots: one to four numbers of at most four digits.
The app uses the download addresses and not GitHub's API.
The API allows 60 requests an hour for one internet address, and even an answer "not changed" counted (48, then 47, on 24 December).
A car shares its address with many others.
The download address answered on the same day with two redirects and no such limit.
There is no token in the app.

### When it checks

| Moment | Check |
|---|---|
| The car gets a Wi-Fi while the radio runs | At once, and again when Android finds working internet behind it. It uses the network callback that the radio has anyway |
| The app is opened on a Wi-Fi | At once |
| The car starts and the radio does not | One job, which Android holds until there is a Wi-Fi with working internet. It is set even if a Wi-Fi is already there, and then runs at once |
| The radio stops, and this car start had no good check yet | The same one job |
| "Check now" | At once, on any connection |

- After a good check, no other one starts by itself for 15 minutes.
  This counts the time since the car's computer started, and a new start clears it.
- A failed check says nothing and is not repeated by a timer.
- The job runs once, does not survive a restart and never sets itself again.
- Only one thing is done at a time.
  A tap wins over a check that runs by itself: that one ends, and what the driver asked for begins.
- A check never uses mobile data, never downloads the app, and never delays or starts the radio.

Limits:

- **While the radio is stopped, only the first good check of a car start happens by itself.**
  After it nothing of the app listens for Wi-Fi, and that is wanted: a stopped radio leaves nothing running.
  The next checks come when the app is opened, when the radio plays, or with "Check now".
- If the car only sleeps, there is no new car start.
  A stopped radio then checks when the app is opened, not at each new Wi-Fi.
- The job needs Android's word that the Wi-Fi has working internet.
  A car without Google services may never give it, or may block background jobs.
  Then the job never runs, and the other moments remain.
- While the car's clock is not set, a secure connection can fail, and so can the check.

### What the driver sees

- Nothing pops up.
  The row "About" in the settings says "Update available".
- The page "About" has one card with one button: check, download, cancel, install.
- A download starts only after a tap, shows its progress and can be cancelled.
  Cancel closes the connection at once and says nothing about a failure.
- While the file is handed to Android there is no button, because Android cannot stop in the middle of it.
  When Android asks the driver, "Cancel" is there.
- After a file that was refused the button is "Check now", because a newer release may be the reason.
- The card asks to install when parked.

### What is checked before the installation

| Check | Limit |
|---|---|
| Hosts, at every redirect | HTTPS, `github.com` and `*.githubusercontent.com` only |
| `update.json` | 16 KB, 20 s, every field has a limit |
| Size of the file | At most 20 MB, and exactly as announced |
| SHA-256 | As announced |
| Package and version | `app.quranradio`, the announced version, higher than the installed one |
| Signature | The same certificate as the installed app. Android checks this again |

A file that fails is deleted.
There is no way back to an older version.

### The installation

- Android's own installer does it, and always asks the driver.
  There is no silent installation.
- The driver must allow this app once to install others.
  If the car has no page for it, this command does it over ADB:

```shell
cmd appops set app.quranradio REQUEST_INSTALL_PACKAGES allow
```

- The installation ends the running app.
  Before it, the app notes that the radio was on, also when it was only waiting for CarPlay music.
- The new version removes the file, draws the widgets again, and starts the radio if that note is there.
  The note works once, and only for 10 minutes.
- Settings, widgets and notification access should survive.
  This is checked in the car.

### Releases

Everything that can fail comes before the tag, because a public tag cannot be taken back.

| Step | Who |
|---|---|
| 1. Look for private things, run all tests, compare the pictures, run lint, build, check the size and the key | `tools/release.sh build` |
| 2. Make the commit and its tag public | A person |
| 3. Check that the public tag is on the commit of that build, write `update.json` from the real file, and pack both | `tools/release.sh pack` |
| 4. Publish both files as a draft, look at it, then make it public | A person, with `tools/publish.sh` |

- The build itself never publishes.
- It refuses while something is not committed, or while the public code has no tag of this version on exactly the commit of the build.
  GPL-3.0 asks for it: whoever gets the app must be able to get its source.
- It refuses a `versionCode` that is not higher than the published one, which it reads from the published `update.json`.
  Only for the very first release this is left out, and then a person must say so with `--first-release`.
- It refuses an APK that is not signed with the release key.
  The fingerprint of its certificate is in the repository, in `tools/signer.sha256`.
- The notes of a release link to that tag.
- We recommend GitHub's [immutable releases](https://docs.github.com/en/code-security/supply-chain-security/understanding-your-software-supply-chain/immutable-releases), so that a published file can never be exchanged.
- GitHub adds "Source code" archives to every release by itself.
  They hold the source code of exactly that version, because the tag is on the commit of the build.
- The signing key never goes to GitHub.
  Without it no update can ever be installed over the app, so it needs a backup.

## Permissions and manifest

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.WAKE_LOCK" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<!-- Asked for only when the driver wants prayer times. -->
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<!-- For updates, which the driver starts and Android confirms. -->
<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
<uses-feature android:name="android.hardware.location.gps" android:required="false" />

<application
    android:allowBackup="false"
    android:supportsRtl="true"
    android:networkSecurityConfig="@xml/network_security">

    <service
        android:name=".radio.RadioService"
        android:exported="false"
        android:foregroundServiceType="mediaPlayback" />

    <!-- Reads no notification. Android requires it before an app may see media sessions. -->
    <service
        android:name=".audio.SessionAccessService"
        android:exported="true"
        android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
        <intent-filter>
            <action android:name="android.service.notification.NotificationListenerService" />
        </intent-filter>
    </service>

    <receiver
        android:name=".boot.BootReceiver"
        android:directBootAware="true"
        android:exported="false">
        <intent-filter>
            <action android:name="android.intent.action.LOCKED_BOOT_COMPLETED" />
            <action android:name="android.intent.action.BOOT_COMPLETED" />
        </intent-filter>
    </receiver>

    <!-- Stop from a widget or the notification. -->
    <receiver android:name=".radio.StopReceiver" android:exported="false" />

    <!-- The alarm of the prayer widget. Switched on only while such a widget is placed. -->
    <receiver
        android:name=".widget.PrayerReceiver"
        android:enabled="false"
        android:exported="false">
        <intent-filter>
            <action android:name="android.intent.action.TIME_SET" />
            <action android:name="android.intent.action.TIMEZONE_CHANGED" />
        </intent-filter>
    </receiver>

    <!-- The check for updates, which Android starts on Wi-Fi. -->
    <service
        android:name=".update.UpdateJob"
        android:exported="true"
        android:permission="android.permission.BIND_JOB_SERVICE" />

    <!-- What Android says about an installation. -->
    <receiver android:name=".update.InstallReceiver" android:exported="false" />
    <receiver android:name=".update.ReplacedReceiver" android:exported="false">
        <intent-filter>
            <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
        </intent-filter>
    </receiver>
</application>
```

```xml
<!-- res/xml/network_security.xml -->
<network-security-config>
    <base-config cleartextTrafficPermitted="false" />
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="true">radiojar.com</domain>
    </domain-config>
</network-security-config>
```

- The activity and the three widget receivers are added in the usual way.
- The activity takes a change between day and night itself (`configChanges="uiMode"`).
- `BIND_JOB_SERVICE` protects the job, so that only Android itself can start it.
- `BIND_NOTIFICATION_LISTENER_SERVICE` protects the listener, so that only Android itself can connect to it.
- Notification access is not a normal permission question.
  It is granted once, as described in [Notification access](#notification-access).
- The location permission is the only one that asks the driver a question on Android 9.
  Installing an update has its own page in the car's settings.
- The app does not ask for permission to draw over other apps, record sound, read the phone state or show alerts.

## Storage and privacy

### What is kept on the device

| What | Where | How long |
|---|---|---|
| Settings | DataStore, file `settings` | Until changed |
| "Wanted" with the boot count, and the last boot handled | DataStore, file `radio` | Overwritten |
| Data used this month | DataStore, file `usage` | Reset each month |
| Rounded position and its time, and for an approximate one its mark and city | DataStore, file `position` | Overwritten |
| Schedule lists as received | `files/schedule/<date>.json` | Until older than yesterday |
| Pictures of programmes | Cache folder, at most 8 MB | Until pushed out or the car clears the cache |
| Last check for updates, and the note for a restart | DataStore, file `update` | Overwritten |
| A downloaded update | Cache folder | Until installed or refused |
| Event log | `files/events.log`, 64 KB, oldest lines dropped | Until cleared |

Android backup is off, so none of this is copied to a cloud account.

### Notification access and privacy

- Notification access would let an app read every notification.
  This app reads none.
- Its listener does nothing in its callbacks, stores nothing and sends nothing, and asks to be disconnected at once.
- From media sessions the app uses only two facts: which app a session belongs to, and whether it is playing.
- It does not read, log or keep song titles, artists or pictures.
- From the playback callback it uses only the kind of sound.

### Event log

- It holds the time, phase changes, focus changes, session and voice changes, network changes, stream failures, boot triggers and schedule results.
- Each look at the sound whose answer differs from the last one writes one line, so that the car checks can be read from it.
  The same answer again writes nothing:

```text
Sound: mode 0, music true, call or assistant false, guidance false, CarPlay present, not playing, other app playing false
```

- It never holds an address, a token, a title, the position or a city.
- It is written when something happens, and once a minute while the radio plays: "Still playing, 42 min, 111 MB".

### What leaves the device

| Goes to | Why | What it carries |
|---|---|---|
| `webvideocore.net` | Official stream | An ordinary request |
| `radiojar.com` | Relay stream | An ordinary request, partly over plain HTTP |
| `api.misrquran.gov.eg` | Schedule | A date |
| The host named in the schedule | Picture of the programme, only while the main screen is open | An ordinary request |
| `get.geojs.io` | Approximate place of the internet connection, only while the screen is open and with the location permission | An ordinary request |
| `github.com`, `*.githubusercontent.com` | Check for updates and download | An ordinary request, without a token |

Each of them sees the internet address of the car's connection, as with any website.
There are no accounts, no analytics, no crash reports and no advertising.
The app does not call the broadcaster's prayer time service, because that would send the car's position away.

## Licence and public code

### Licence

- The app is free software under GPL-3.0.
  The user chose it on 24 December 2026.
  We read it as "version 3 only", which is `GPL-3.0-only` in each source file.
- The full, unchanged text is in `LICENSE` and in the app.
- "About" says that there is no warranty, and where the source is.
- All code in this app is new.
  Nothing is copied from DiPlay.
  DiPlay is under GPL-3.0 too, so this is not a question of licence: the app stays its own work, and the user wants no tie between the two.
- Stream addresses and observed facts are not DiPlay code.
- The steady volume numbers are the user's own work.

Everything that comes with the app may be combined with GPL-3.0 in our reading, which is not legal advice:

| What | Licence |
|---|---|
| AndroidX, Compose, Media3, Kotlin, coroutines, kotlinx-datetime, atomicfu, Okio, Guava, JSpecify | Apache 2.0 |
| adhan2 | MIT |
| Protocol Buffers inside DataStore | BSD, 3 clauses |
| IBM Plex Sans Arabic | SIL Open Font License 1.1 |

The licences were read from the published description of each library in the release build.

### One public repository

| Part | What is in it |
|---|---|
| Code | Everything, from the first day |
| Releases | One for each version, with only `quran-radio.apk` and `update.json` |

It is `amryadam/quran-radio`.
A second repository for the app alone was planned while the code was going to be private.
It fell away on 24 December 2026, because the code is public and one place is simpler.

### What never goes into a public repository

- The signing key and its passwords.
- A person's name, an email address, a home folder, the car's position or number, an address of a private network.
- Stream addresses that carry a token, and captured reports or logs.
- Pictures, the logo and real schedule data of the broadcaster, also not as test data.
  The tests use invented programmes of the same shape.

A script looks for these things before a push and before each release: in every line that any commit ever added, in what is staged, and in the messages, names and email addresses of all commits and tags.
It names only the commit and the file and never prints the secret.
It also fails if its own search fails, or if the copy does not have the whole history.
Commits use GitHub's no-reply address.
The old design branches hold a personal address, so we recommend to start the public history with one clean commit.

### The broadcaster

- The app is unofficial, and its README and "About" say so.
- It plays a public stream and shows a schedule and pictures that belong to the broadcaster.
  Ask for permission before many people use it.

## Versions and build

```yaml
minSdk: 28
targetSdk: 37
compileSdk: "37.1"          # Compose BOM 2026.12.00 needs it
buildTools: 37.0.0
jdk: 21
gradle: 9.9.4
androidGradlePlugin: 9.5.3  # needs Gradle 9.6.0 or later
kotlin: 2.5.0               # also the Compose compiler plugin
media3: 1.11.2              # exoplayer and exoplayer-hls
composeBom: 2026.12.00
activityCompose: 1.13.1
coreKtx: 1.20.0
lifecycle: 2.11.1
navigation3: 1.2.2
datastore: 1.3.0
profileinstaller: 1.4.1
coroutines: 1.11.0
adhan2: 0.0.7
junit: 4.13.2
robolectric: 4.18.1
roborazzi: 1.83.0
```

```properties
# gradle.properties: the place of the source code and of the updates
githubRepository=amryadam/quran-radio
```

- This set was built and tested together on 24 December 2026.
- JSON is read with Android's own `org.json`.
- `java.time` is part of Android from API 26, so no extra date support is needed.
- **Assumption:** the installed build is a release build signed with one fixed key that is kept outside the repository.
  With another key the car would refuse an update.
- A debug build never looks for updates, because its key does not fit.

## Testing

### On the computer

| Subject | How |
|---|---|
| State machine | Plain JUnit tests with a fake clock, at least one for each row of every table in [State machine](#state-machine) |
| Silent CarPlay connection | Loss, then DiPlay's session appears paused: the radio goes on after 3 s. The same with the session appearing up to 3 s before the loss |
| CarPlay music | Loss, then DiPlay's session is playing: yields, and comes back 0.5 s after the music ends, with the stream that was kept ready |
| Return after CarPlay music | A new song within 0.5 s, a call, Siri, a prompt, another app, active music without a session, or an audio mode that was not normal in the last 5 s each hold it back. After three short returns the wait is 30 s. An app on the phone that the session does not show is waited for until its player closes. Setting off, access lost and Stop each end the wait |
| No fighting | Three reclaims in 10 minutes succeed. The 4th loss must end in `GAVE_WAY` |
| No gain | Firmware that never gives the focus back, a long call, a call with pauses, directions in between, a refusal, a tap on Play |
| Random histories | 6,000 of them with random music, modes, voices and sessions. The radio never sounds, starts or returns while a call or other sound is there, and always comes back once all is quiet, without any gain. The two exceptions are in [Limits that remain](#limits-that-remain) |
| No notification access | Every loss gives way, one tap brings the radio back, voices still mute it |
| Long guidance | Muted for 30 s, then ignored until it disappears, then counted again |
| Sessions and voices | Robolectric tests of `SessionWatch` and `VoiceWatch`, including a `SecurityException`, and of the listener that reads nothing |
| Cairo time | The four check values above, the repeated hour, the skipped hour, and 00:30 belonging to the day before |
| Schedule parser | An invented full day of 127 programmes with the shape of a real one, and an empty day |
| Schedule parser, bad input | Missing, blank and `"null"` text, CRLF, wrong times, overlap, wrong day, broken JSON |
| Prayer times | The check below |
| Approximate place | Broken and hostile answers, another time zone, a late answer, lost internet, and which position wins |
| Hijri date | 24 December 2026 is 15 Rajab 1448, and 8 February 2027 is 1 Ramadan 1448 |
| Steady volume | Generated tones: quiet is raised, loud is lowered, silence stays unchanged, nothing exceeds full scale. Every sample is within 0.01 dB and one 16-bit step of the plain formula, at 44.1 and 48 kHz, mono and stereo, with buffers of any size |
| Boot rules, storage | Robolectric with API 28 |
| Widgets | All three laid out as the home screen does it, in each size, both languages, every state and all twelve Hijri months: no letter is cut |
| Screen at boot | It opens once per boot, again at 4, 8 and 12 s if it is not in front, and never later. With "Start with the car" off it stays closed |
| Saved values | A slow disk, a full disk and a broken file. Nothing is decided before the values are loaded |
| Main thread | `StrictMode` finds no disk or network use there |
| Stopped radio | No callback, timer, alarm, job or position request is left |
| Day and night | Three tunnels on each page: the sound, the page, its place and an open row stay |
| Colours | The contrast of every pair |
| Pictures of the pages | 28 saved pictures: four pages, three states and two sizes of the main one, both languages, day and night |
| Redraws | A new minute touches at most a third of the parts, and no change draws nothing |
| Dial | Places, gaps, titles and labels in both directions |
| Prayer widget | The alarm comes, moves and goes with the widget. Midnight, a new clock and a new time zone |
| Programme picture | Too large, broken, no HTTPS, a full cache, and never an address in the log |
| Updates | Wrong hosts, sizes, sums, names, versions and signers. The 15 minutes, a new boot, a cancelled download, a cancel while Android copies, a car that forbids it, a tap during a quiet check, the note for a restart |
| The check for private things | Nine throwaway repositories, among them a secret that was deleted again, one in a message and one in a tag |
| Both languages | Robolectric checks that no text is missing and that the right-to-left layout is used |

Prayer time check, Cairo, latitude 30.0444, longitude 31.2357, 24 December 2026, Egyptian method, tolerance 2 minutes, in UTC:

```json
{
  "fajr": "03:15",
  "sunrise": "04:48",
  "dhuhr": "09:55",
  "asr": "12:42",
  "maghrib": "15:01",
  "isha": "16:24"
}
```

No test uses the internet, and the build watches over it.
Every connection of the tests that leaves the computer ends at a small proxy inside the build, which refuses it.
The run then fails and names the address.
The computer has no emulator image, so real sound, focus between two apps and the home screen can only be checked in the car.

### In the car

The checks in the next section are done by the user or by the session that works with the car.
They are not part of the automatic tests.

## Car checks still needed

None of these was done for this spec.

| # | Check | If it fails |
|---|---|---|
| 1 | Notification access can be granted on this firmware and survives a restart of the car | The radio works by the rules without access. |
| 2 | DiPlay's session when CarPlay connects with no music: does it appear close to the loss, and does it say "paused" | The radio waits at each connection. One tap on Play brings it back, or a second tap if CarPlay does not pause. |
| 3 | Taking focus back while CarPlay is silent does not disturb CarPlay | Switch off the automatic reclaim. The driver needs one tap. |
| 4 | The prompt track stops after each prompt | The radio is silent for 30 s once, and later prompts sound over it. |
| 5 | Calls and Siri make the radio silent, the radio comes back after them, and Android's audio mode is normal when there is no call. The phone also rings for more than 30 s, once during directions | Find out what the firmware reports, and add a rule. If a ringtone cannot be told from a prompt, the 30 s become longer. |
| 6 | Asking DiPlay's session to pause stops CarPlay music within 3 s | The driver sees "Pause CarPlay music first". |
| 7 | The radio comes back after CarPlay music ends, not between songs, and not during a call or Siri. It waits for the car's own FM radio, and silent CarPlay sound does not keep it waiting for ever. Read from the lines `Sound:` in the event log | Change the 0.5 s, or switch the setting off. FM that Android cannot hear must be a known limit. |
| 8 | Which boot trigger arrives, and whether the car boots or sleeps between drives | The driver starts the radio with the widget. |
| 9 | The relay really delivers sound | The official stream is the only source. |
| 10 | The schedule loads over the car's connection | No programme details, or only the saved ones. |
| 11 | The three widgets show and resize in the home screen app, the countdown runs with the radio stopped, and the prayer widget is right after midnight | Adjust the layouts or sizes. |
| 12 | Text size and touch size on the real screen. Its size and density are known: 1760 x 656 dp at 160 dpi | Adjust the layout. |
| 13 | GPS position and Hijri date work on this firmware. The car has no GPS, so the approximate place must give prayer times | That detail is hidden. |
| 14 | A long drive, watching for the freeze | Read the event log, look for missing minutes, then switch off "Start with the car" and compare. |
| 15 | The app and the widgets follow the car between day and night. Through a tunnel once with the app open and once with the widgets, sound on | The driver chooses "Light" or "Dark". |
| 16 | The picture of the programme loads, and only on the main screen | The space stays free for the text. |
| 17 | Processor, memory, services, alarms, jobs and wake locks in four states: stopped, playing closed, playing open, waiting. Memory over an hour. The time of the first start | Report the real numbers and look for the cause. |
| 18 | The radio starts with the car, and no screen opens | Report it. No code of the app opens one. |
| 19 | An update from GitHub: check on Wi-Fi, download, install, the radio comes back, widgets and notification access survive | Updates are installed over ADB as before. |
| 20 | The job for updates is there after a car start without the radio, runs on Wi-Fi, and is gone afterwards | The other moments of a check remain. |
| 21 | The car is switched off with the radio playing, and once with it waiting for CarPlay, and a Wi-Fi in reach. After 10 minutes: does the computer still run, does the radio play, what does `dumpsys power` show | If the computer sleeps or goes off, nothing is needed. If it stays on and the radio plays, the numbers go to the user, and the reaction is decided from what the car really reports. If only the waiting service is there, it costs next to nothing. |

## Verified facts and unknowns

### Verified on 24 December 2026

| Fact | Source |
|---|---|
| Android 9 does not enforce audio focus, and a permanent loss is never followed by a gain | [Android guide to audio focus](https://developer.android.com/media/optimize/audio-focus) |
| A speech player, or a request that says it pauses when ducked, gets a callback and is not turned down by the system | [Android 9 source, PlaybackActivityMonitor](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/pie-release/services/core/java/com/android/server/audio/PlaybackActivityMonitor.java) |
| The playback callback lists started players with their usage, but not their app | Same source |
| An app with notification access may read other apps' media sessions | [Android reference, MediaSessionManager](https://developer.android.com/reference/android/media/session/MediaSessionManager) |
| Android 9 checks that this access is granted, not that the listener is connected | [Android 9 source, MediaSessionService](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/pie-release/services/core/java/com/android/server/media/MediaSessionService.java) |
| Android 9 has the `allow_listener` command | [Android 9 source, NotificationManagerService](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/pie-release/services/core/java/com/android/server/notification/NotificationManagerService.java) |
| After unlock, Android 9 sends an update to every app with a placed widget | [Android 9 source, AppWidgetServiceImpl](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/pie-release/services/appwidget/java/com/android/server/appwidget/AppWidgetServiceImpl.java) |
| Android's limits on starting services from the background came after Android 9 | [Limits on starting foreground services](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) |
| The ban on starting media services from `BOOT_COMPLETED` concerns Android 15 and later | [Android 15 behaviour changes](https://developer.android.com/about/versions/15/behavior-changes-15#fgs-boot-completed) |
| Plain HTTP can be allowed for single domains | [Network security configuration](https://developer.android.com/privacy-and-security/security-config) |
| The default network callback reports late and changed networks | [Reading network state](https://developer.android.com/develop/connectivity/network-ops/reading-network-state) |
| Egypt's summer time rule since 2023 | [tz database, Africa file](https://raw.githubusercontent.com/eggert/tz/main/africa) |
| adhan2 0.0.7, its methods, MIT licence and the Ramadan note | [adhan-kotlin](https://github.com/batoulapps/adhan-kotlin) |
| Media3 accepts our own sound processors | [Media3 source, DefaultAudioSink](https://github.com/androidx/media/blob/release/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/audio/DefaultAudioSink.java) |
| Media3 current version | [Media3 releases](https://developer.android.com/jetpack/androidx/releases/media3) |
| The schedule answers without sign-in, covers the whole day and is published about one day ahead | Requests made by [the broadcaster's site](https://misrquran.gov.eg), sampled from a computer |
| The official stream works, has one version, and uses about 352 kbit/s | Measured from a computer |
| DiPlay requests focus when the iPhone opens a media stream, keeps it, and does not fight a loss | Read in the project DiPlay, file `CarPlayMediaKeys.kt` |
| DiPlay publishes a media session right after that request, with play and pause from the iPhone's data | Same file |
| DiPlay uses the usages listed in [Playback callback](#3-playback-callback) | Same place, file `AndroidMediaSink.kt` |
| The three package names of DiPlay | Observed on its builds |
| All pictures of the sampled days use HTTPS and one host, with 60 to 700 KB each | The same requests |
| A `Chronometer` counts only while it can be seen, and writes its digits in the language of the home screen | Android 9 source, read on 24 December |
| A stopped app still hears of a newly set clock or time zone, but not of a new date | [Broadcast exceptions](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions) |
| Android 9 reads the certificates of a file only if the older flag `GET_SIGNATURES` is set too | Android 9 system code |
| A job can ask for a certain kind of network, and gets that network, since API 28 | [Android reference, JobInfo](https://developer.android.com/reference/android/app/job/JobInfo.Builder) |
| GitHub's download addresses answer with two redirects and without a counted limit, its API allows 60 requests an hour | Measured on 24 December |
| The app, its tests, the release build and the release scripts work | Built and run on 24 December, see the plan |

### Reported, not tested again

| Fact | Source |
|---|---|
| The car's firmware does not deliver `BOOT_COMPLETED` to other apps, but does deliver `LOCKED_BOOT_COMPLETED` | DiPlay, `MonjaroBootStart.kt` |
| Wheel media keys never reach Android media sessions | DiPlay, `GeelyWheelKeys.kt` |
| The home screen app shows standard widgets | The brief, 23 Dec |
| Both streams answered from the car | The brief, 23 Dec |
| The car changes between day and night by itself, also in a tunnel | The user, 24 Dec |

### Unknown

- Whether notification access can be granted on this firmware.
- What DiPlay's session says when CarPlay connects and no music plays.
- Whether taking focus back disturbs CarPlay in practice.
- Whether DiPlay's session says "paused" for a moment between songs, and whether Android's audio mode shows every CarPlay call.
- Whether the iPhone closes the prompt stream after each prompt.
- Whether the relay still delivers sound, and at what rate.
- Whether the schedule answers over the car's connection, and how long it will stay available in this form.
- Whether the car boots or sleeps between drives, and how long its computer stays on after the car is switched off.
- Whether a ringtone arrives as a navigation voice, whether Android hears the car's own FM radio, and whether CarPlay sends silent sound all the time.
- The home screen's cell sizes.
- Whether the car's day and night reach apps as `uiMode`, and whether its home screen then draws the widgets again.
- Whether the car lets an app install another one, and whether it runs background jobs.
- How much memory and processor time the app uses in the car.
- The cause of the freeze on 23 December 2026.

## Assumptions added while writing

These fill gaps in the decisions above.
None needs an answer before the work starts.

| Gap | Settled as |
|---|---|
| Without notification access, Play during CarPlay music would make both sound, because DiPlay does not stop when it loses focus | Send one ordinary pause key first |
| A prompt stream left open would silence the radio for 30 s after each tap on Play | A navigation voice already open at the driver's tap is ignored |
| An enabled notification listener stays connected and is woken by every notification | It disconnects itself. Access stays granted |
| A focus request can be delayed or refused during a call | Accept a delayed grant. A refusal means "another app" |
| Internet arrives long after the driver's tap | Follow the automatic rule, which does not take sound from others |
| A widget update also arrives when a widget is placed or the app is updated | It counts as a boot trigger only in the first 3 minutes |
| The saved "wanted" state can be left from an earlier drive | It is valid only for the same boot |
| A stream that starts and fails at once would be tried without a pause | The failure count resets only after 30 s of play |
| Browser compressors add gain that the web numbers do not list | The gain is written out: 11.0 dB and 1.1 dB |
| The user wants the radio back after CarPlay music, but gave no details | Half a quiet second, never during a call, a guard against taking turns, a setting, and no return after other apps |
| Android may never say that a short interruption is over | Ask again after 10 silent seconds, always |
| A call that only the audio mode shows has no end that Android reports | It is over when the mode was normal for 5 s |
| No Asr rule was given | Standard Asr |
| No rule for when the position is refreshed | Last known position, and one request to the GPS and one for the approximate place when the screen opens |
| The schedule was loaded only while the radio is wanted | Opening the screen also loads it |
| No retry times for the schedule | 1, 5, 15, then 60 minutes |
| A 76 dp button may not fit a widget one cell high | The whole compact widget is the button |
| The car's clock may not be set right after boot | Hide everything that depends on time |
| No signing rule | One fixed key, kept outside the repository |
| Pictures were not limited | 1.5 MB each, 8 MB on the disk, only while the main screen is open |
| When minutes left and the dial move | With the minute, at least every 30 s, only while they can be seen |
| When the prayer widget changes while the app is dead | One alarm that does not wake the car |
| Whether the driver can choose light or dark | Yes, as a setting. The default follows the car |
| What a car says that knows no day or night | Dark |
| When a radio comes back after an update | When it was on, once, within 10 minutes |
| How often the app checks by itself | At each new Wi-Fi, but not within 15 minutes after a good check |
| What is left out on a small screen or widget | The orders in [Main screen](#when-space-is-short) and [Widgets](#widgets) |
