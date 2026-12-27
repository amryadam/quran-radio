# Quran Radio Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task by task.
> Steps use checkbox (`- [ ]`) syntax for tracking.

The design is in [the spec](../specs/2026-12-24-quran-radio-design.md).
Read it first.
This plan says how to build it and does not repeat its reasons.

## Contents

- [Goal](#goal)
- [Architecture](#architecture)
- [Words used here](#words-used-here)
- [Global Constraints](#global-constraints)
- [Working rules](#working-rules)
- [Review Focus](#review-focus)
- [Decisions where the spec left room](#decisions-where-the-spec-left-room)
- [Which task covers which part of the spec](#which-task-covers-which-part-of-the-spec)
- [File map](#file-map)
- [What was checked while writing](#what-was-checked-while-writing)
- [State on 24 December 2026](#state-on-24-december-2026)
  - [Changes after the first drive](#changes-after-the-first-drive)
- [Phase 1: project and decision core](#phase-1-project-and-decision-core)
  - [Task 1: Project](#task-1-project)
  - [Task 2: State and phases](#task-2-state-and-phases)
  - [Task 3: State machine](#task-3-state-machine)
- [Phase 2: hearing and playing](#phase-2-hearing-and-playing)
  - [Task 4: Event log and saved values](#task-4-event-log-and-saved-values)
  - [Task 5: Focus, voices and call mode](#task-5-focus-voices-and-call-mode)
  - [Task 6: Media sessions of other apps](#task-6-media-sessions-of-other-apps)
  - [Task 7: Network and timers](#task-7-network-and-timers)
  - [Task 8: Steady volume](#task-8-steady-volume)
  - [Task 9: Player](#task-9-player)
  - [Task 10: Controller](#task-10-controller)
- [Phase 3: programme schedule](#phase-3-programme-schedule)
  - [Task 11: Cairo time](#task-11-cairo-time)
  - [Task 12: Schedule parser](#task-12-schedule-parser)
  - [Task 13: Loading and saving the schedule](#task-13-loading-and-saving-the-schedule)
- [Phase 4: a radio for the car](#phase-4-a-radio-for-the-car)
  - [Task 14: Boot rules](#task-14-boot-rules)
  - [Task 15: Service, boot receiver and plain screen](#task-15-service-boot-receiver-and-plain-screen)
  - [Task 16: Release signing](#task-16-release-signing)
  - [Task 17: First car check](#task-17-first-car-check) (car, needs the user's go-ahead)
- [Phase 5: details and settings](#phase-5-details-and-settings)
  - [Task 18: Prayer times](#task-18-prayer-times)
  - [Task 19: Position](#task-19-position)
  - [Task 20: Settings](#task-20-settings)
  - [Task 21: Listening time and data](#task-21-listening-time-and-data)
  - [Task 22: Details of the moment](#task-22-details-of-the-moment)
  - [Task 23: All texts in both languages](#task-23-all-texts-in-both-languages)
  - [Task 24: Programme picture](#task-24-programme-picture)
- [Phase 6: widgets](#phase-6-widgets)
  - [Task 25: Two widgets and the full graph](#task-25-two-widgets-and-the-full-graph)
  - [Task 26: Prayer times widget](#task-26-prayer-times-widget)
- [Phase 7: screen](#phase-7-screen)
  - [Task 27: The dial](#task-27-the-dial)
  - [Task 28: What the main screen and the list say](#task-28-what-the-main-screen-and-the-list-say)
  - [Task 29: Main screen](#task-29-main-screen)
  - [Task 30: Programme list, settings and About](#task-30-programme-list-settings-and-about)
  - [Task 31: Activity](#task-31-activity)
- [Phase 8: updates from GitHub](#phase-8-updates-from-github)
  - [Task 32: What GitHub answers](#task-32-what-github-answers)
  - [Task 33: The rules of an update](#task-33-the-rules-of-an-update)
  - [Task 34: Installing, and a check at each Wi-Fi](#task-34-installing-and-a-check-at-each-wi-fi)
  - [Task 35: The update on the About page](#task-35-the-update-on-the-about-page)
- [Phase 9: checks](#phase-9-checks)
  - [Task 36: Checks before the car](#task-36-checks-before-the-car)
  - [Task 37: Second car check](#task-37-second-car-check) (car, needs the user's go-ahead)
  - [Task 38: Optional: a start profile of our own](#task-38-optional-a-start-profile-of-our-own)
- [Phase 10: releases](#phase-10-releases)
  - [Task 39: Release tools](#task-39-release-tools)
  - [Task 40: First release and first update](#task-40-first-release-and-first-update) (car, needs the user's go-ahead)

## Goal

Build a light Android app for the car that plays the Cairo Quran radio live, gives way to calls, Siri, prompts and CarPlay music, shows true details, has three home screen widgets, and updates itself from GitHub.

## Architecture

A pure Kotlin state machine takes events and returns a new state and a list of actions.
A controller on the main thread feeds it from Android (audio focus, media sessions, playback callback, network, player, timers) and carries out its actions.
A foreground service keeps the app alive while the radio is wanted.
The screen (Compose) and the widgets (`RemoteViews`) only show the published state and the details of the moment.
Everything is connected by hand in one class, `AppGraph`.
Updates are a part of their own, which can be left out.

**Tech stack:** Kotlin, Android Gradle Plugin with built-in Kotlin, Media3 ExoPlayer, Jetpack Compose with Navigation 3 and view models, DataStore, coroutines, adhan2, JUnit 4, Robolectric and Roborazzi.

## Words used here

| Word | Meaning |
|---|---|
| DiPlay | The user's CarPlay app. It has three builds: `com.shihab.diplay`, `com.shihab.diplay.hudtest` and `com.shilapi.xcertplay`. It shows the iPhone on the car's screen and plays its sound. |
| Audio focus | Android's way for apps to agree on which one may sound. On Android 9 it is only advice. |
| Media session | What an app tells Android about its playing. Another app needs notification access to read it. |
| Reclaim | Taking audio focus back after CarPlay connected without playing anything. |
| Yield | Wait for CarPlay music to end, then come back. |
| Give way | Stop, and do not come back alone. |
| List day | A day of the broadcaster's schedule: from 01:00 to 00:59 in Cairo. |

## Global Constraints

Every task includes these.

### Versions and names

```yaml
applicationId: app.quranradio     # also the Kotlin package
appName: "Quran Radio"            # Arabic: "إذاعة القرآن الكريم"
minSdk: 28                        # the car runs Android 9
targetSdk: 37
compileSdk: "37.1"                # the newest Compose needs the minor version 1
buildTools: 37.0.0
jdk: 21
gradle: 9.9.4                     # AGP 9.5.3 needs 9.6.0 or later
androidGradlePlugin: 9.5.3
kotlin: 2.5.0                     # also the Compose compiler plugin
media3: 1.11.2                    # exoplayer and exoplayer-hls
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
robolectric: 4.18.1               # tests run with sdk = 28
roborazzi: 1.83.0                 # pictures of the screens
userAgent: "QuranRadio/1.0"       # for every request
```

### Limits

| Limit | Value |
|---|---|
| Timers | `LOSS_CHECK` 3 s, `QUIET` 5 s, `CARPLAY_PAUSE` 3 s, `GUIDANCE_LIMIT` 30 s, `MUTE_LIMIT` 30 s, `STALL` 20 s and 8 s for the relay, `RECOVERY` 10 s, `STEADY` 30 s, `OTHER_SOUND_LIMIT` 60 s, `SOUND_CHECK` 1 s |
| Retry | 2, 4, 8, 16, then 20 s, each round with the official stream first. Nothing without a network |
| Reclaims | At most 3 in any 10 minutes |
| Short returns | The 3rd loss within 10 s of a return, in 10 minutes, ends the wait |
| Boot | One automatic start for each boot. The broadcast is held for at most 5 s. A widget update counts only in the first 3 minutes |
| Schedule | Retry after 1, 5, 15, then 60 minutes. Unpublished: 60 minutes. Body at most 1 MB |
| Picture | 1.5 MB each, 8 MB on the disk |
| Update | `update.json` 16 KB, the APK 20 MB, 15 minutes between two checks by itself |
| Event log | 64 KB, one line a minute while playing |
| APK | At most 8,000,000 bytes, checked by the build |
| Buttons | Every target at least 76 dp. The main screen fits from 360 dp in height |

### Rules

- **Agents:** every subagent that implements or reviews runs on Opus.
  Never use a Fable model.
- **Light:** nothing works while nothing is shown and nothing plays.
  Allowed while the radio is stopped are two things that Android holds: the one alarm of the prayer widget, and the one job for updates.
  No polling, no wake lock beyond playback, no moving pictures, nothing drawn over other apps, and never keep the screen on.
- **Main thread:** no disk and no network.
- **DiPlay:** nothing in it is changed.
  Two of its settings are only looked at, in Task 17.
  Nothing is copied from it, and its source is not opened for this work.
  It is under GPL-3.0 as well, but this app stays its own work.
  Only observed facts are used, such as its package names.
- **Licence:** GPL-3.0-only.
  Every source file begins with `SPDX-License-Identifier: GPL-3.0-only`.
- **Public repository:** no name of a person, no email address, no position, no home folder, no address in a private network, no key.
  Nothing that belongs to the broadcaster: no picture, no logo, no real schedule, not even in a test.
  Test positions are the centres of large cities.
- **Privacy:** what leaves the device is the two streams, a date for the schedule, the address of a picture, and the check for updates.
  No analytics, no accounts, no crash reports.
- **Logs:** the event log never holds an address, a token, a title or the position.
- **Tokens:** use only the two stream addresses from the spec.
  The addresses they lead to must never be saved, logged or written in code.
- **Sessions:** read only the app and the playing state of a media session.
  Never read a notification.
- **Truth:** never show a programme, reciter or prayer time that no trustworthy source supports.
  The schedule is always labelled as the broadcaster's schedule.
- **Languages:** every text exists in English and Arabic.
  Digits are Latin in both.
- **Tests:** no test uses the internet.
  The build refuses every such connection, and then the run fails.
  A test that draws or lays something out checks real sizes, never `isShown`, which is false for every view without a window.
- **The car:** no ADB and no change in the car without the user's go-ahead, because another session owns it.
  Only Tasks 17, 37 and 40 touch the car.
- **Nothing is pushed or published** before Task 40, and there only by the user.

## Working rules

- All work happens in a worktree of its own on the branch `radio-app`, which Task 1 creates.
- Every path is relative to the root of that worktree, and every command runs there.
- Each new shell needs these two lines first:

```shell
export JAVA_HOME=/opt/homebrew/opt/openjdk@21   # or any other JDK 21
export ANDROID_HOME="$HOME/Library/Android/sdk"
```

- The first run downloads libraries and Android's code for Robolectric, and takes a few minutes.
- Commit messages: a short imperative subject with a capital letter and no period.
  Add a body only to say why.
- Merges always use `--no-ff`, and only after the user agrees.
- "Replace" means that the file already exists and its whole content is exchanged.

## Review Focus

These are the cases that the spec implies but does not name, and that are most likely to bite the driver.
Each one has a test in the task that owns the code.

1. The car sets its clock minutes after the boot: the schedule and dates must appear at once, and the month's data total must not be lost.
   `AppGraphTest.aClockThatIsSetLateIsNoticed` (Task 15), `UsageMeterTest.aClockThatIsNotSetYetDoesNotLoseTheMonth` (Task 21).
2. The car loses power while something is saved: a broken file must not hide the day or stop the app.
   `ScheduleRepositoryTest.aSavedListThatIsBrokenIsLoadedAgain` (Task 13), `SavedValuesTest` (Task 4).
3. The disk answers slowly: nothing may be decided from values that are not loaded yet.
   `RadioServiceTest.nothingIsDecidedBeforeTheSavedValuesAreKnown` (Task 15).
4. The car uses very large text: Stop must stay reachable.
   `HomeScreenTest.withVeryLargeTextEverythingCanStillBeReached` (Task 29).
5. Events arrive in an order that nobody thought of: the radio must never sound when it may not, never start or return while somebody else is heard, and never get stuck.
   `InvariantTest`, with 6,000 random histories, and without any gain at their end (Task 3).
   Two cases are left out of it on purpose, see "Limits that remain" in the spec.
6. Two tunnels close together: the colours change four times, and nothing else notices.
   `DayAndNightTest` (Task 31).
7. A stopped radio: nothing of the app may go on working.
   `AppGraphTest.aStoppedRadioLeavesNothingRunning` (Task 15).
8. An update file that is wrong in any way: it is never handed to Android.
   `ApkCheckTest` and `UpdatesTest` (Task 33).
9. The car never says that a short interruption is over: the radio must come back, and not over a call.
   `RecoveryTest` (Task 3).
10. Arabic letters are higher than Latin ones: nothing in a widget may be cut, in no month and in no size.
    `WidgetFitTest` (Tasks 25 and 26).

## Decisions where the spec left room

Where two rows of the spec disagree or a case is open, this plan chooses silence over sound.

| # | Point in the spec | Decision |
|---|---|---|
| 1 | Compose BOM 2026.12.00 and `compileSdk` | The newest Compose needs Android 37.1, so Task 1 installs that platform. The app still runs on Android 9. |
| 2 | What the state must remember beyond the phase | `otherStreamTried`, `inCall`, `modeNormalSinceMs`, `silentSinceMs`, `afterCarPlay` and `carPlayPlayedSinceLoss` are fields of `RadioState`, as in the spec. |
| 3 | When a call that only the audio mode shows is over | When every look for 5 s found the normal mode. The looks are 5 s apart, so the radio comes 5 to 10 s after the call, and a call with short pauses stays one call. If the car's mode were never normal, a tap would never bring sound; car check 5 looks for this. |
| 4 | "Any start, a call is sounding" says `INTERRUPTED`, but for an automatic start a call is also "other sound" | Driver start: `INTERRUPTED`, no time limit. Automatic start: `WAITING_FOR_QUIET`; the 60 s start again while the call lasts, so a long call does not end the start. Both ask for focus only after the call. |
| 5 | "A second tap always wins", but with "Resume after CarPlay music" off a failed pause ends in `GAVE_WAY` | `pauseFailed` is kept in that ended state, so the second tap still wins. It asks CarPlay to pause once more without waiting, so that music that does play stops. Stop clears it. |
| 6 | A second tap after a failed pause, during a call or without internet | The call and the missing internet win. After a call CarPlay is asked to pause again. After missing internet the automatic rule applies. |
| 7 | Notification access is taken away while the radio waits for CarPlay to pause | The radio does not start, because nobody can say that the music stopped. After the 3 s it ends with "Stopped for CarPlay music". |
| 8 | The 5 quiet seconds end while there is no internet: "requests focus and connects" against "focus is not requested yet" | `WAITING_FOR_INTERNET` without focus. When internet comes, the automatic rule looks again. While any music is active it goes on waiting, without the 60 s limit. This return does not count as a short one. |
| 9 | A navigation voice opened before or during the wait for CarPlay | Its 30 s limit goes on during the wait. Otherwise an open but silent stream would hold the radio back for ever. |
| 10 | The reclaim rule needs the audio mode, which sends no event | `LOSS_CHECK` asks for a sound check first, and the answer is judged. |
| 11 | Short returns and reclaims after Stop and Play | Both lists are kept for their 10 minutes. |
| 12 | The automatic Play of a restarted process or a boot while the radio already waits for CarPlay | It is ignored. Only the driver ends the wait early. |
| 13 | The spec's interfaces have no place for some needs | Added: `CarSound`, `RadioTimers`, `RadioStore`, `ScheduleSource`, `ScheduleRepository.status` and `nextCheck`, `DetailsReader`, `TextSize`, `UpdateSource`, `ApkInstaller`, `RadioTexts`, `AppGraph`. |
| 14 | "The media session offers play and stop", and "pause is treated as Stop" | The session also announces pause, because Android drops a pause key that a session does not announce. |
| 15 | The car's clock may not be set | While it is earlier than the build day, no schedule is asked for, and data is counted but not yet given to a month. |
| 16 | The knee of the compressor | Centred on the threshold. Only that form gives the spec's 11.0 and 1.1 dB. |
| 17 | Some buttons and lines have no drawing | The spec has their texts in both languages: the ADB hints, the units, the Hijri months, and every state of an update that is not drawn. |
| 18 | Test data for the schedule | Invented in the test. The real lists belong to the broadcaster and never go into a public repository. |
| 19 | The radio after an update | It comes back if it was on, also when it was only waiting for CarPlay music. |
| 20 | A check that fails | Nobody tries again by a timer. The next Wi-Fi, the next opening of the app or the next car start does. |
| 21 | The Wi-Fi must have "working internet" | The running radio does not wait for Android's own verdict, because this car has no Google services. It tries each new Wi-Fi at once, and again when Android finds internet. The job does need the verdict. |
| 22 | The car's clock while checking | HTTPS needs a clock that is about right. A check before that fails quietly. |
| 23 | "On air" and prayer times | That widget says nothing about prayers. "Prayer times" does. |
| 24 | Smallest prayer widget | The five times are left out below 176 dp in height or 400 dp in width: smaller letters cannot be read in a car, and six more dp are what the Arabic lines need. |
| 25 | Rows of the settings | 16 dp apart instead of 23, so that all eight are on one page without scrolling. Each row is at least 76 dp high. |
| 26 | A fixed "Light" or "Dark" | Android draws the first empty window in the car's own colour. The app's colour follows with the first frame. |
| 27 | Where the small widget becomes only a button | Below 250 dp in width or 90 dp in height. A button of 76 dp and the shortest whole words in both languages were measured, and they need this much. |
| 28 | Asking for a missing gain | First the player stays open for 5 s, because an ordinary gain comes at once. Then it is closed, since our own muted player counts as active music, and 10 s of silence are counted. So the radio is back 11 to 16 s after the last sound. |
| 29 | Active music while the radio takes the focus back from a silent CarPlay | Not asked: our own muted player and the silent CarPlay track would both count, and the radio would never come back. |
| 30 | The large button while a short interruption lasts | It says Stop, as in the spec. A tap on Play can then only come from the notification, a media key or an old widget, and it asks for the focus at once. |
| 31 | A cancelled installation | While the file is copied to Android nothing can stop it, so there is no button. When Android asks, there is one. |
| 32 | The car is off and its computer stays on | No rule is built. Car check 21 measures it first, and the user decides after it. |

## Which task covers which part of the spec

| Spec section | Tasks |
|---|---|
| What the user decided, goals, non-goals | every task |
| Approaches, ideas from two other designs | 6 (three builds), 21 (heartbeat), 24 (picture), 26 (prayer widget), 28 (minutes left) |
| Best practices checked | 1, 4, 29 to 31, 36, 38 |
| Resource budget | 1 (size), 9 (buffer), 15 and 34 (stopped radio), 25 (widgets), 29 (redraws), 36, 37 (check 17) |
| Risk 1, CarPlay and audio focus | 3, 5, 6, 10, 17, 37 |
| Risk 2, two radios | 17 |
| Risk 3, where details come from | 12, 13, 22 |
| Risk 4, the freeze | 4, 21, 25, 36, 37 |
| Risk 5, starting with the car | 14, 15, 17, 37 |
| Architecture, decision core | 2, 3 |
| Edges of the app, service rules | 5, 6, 7, 9, 10, 15 |
| State machine, all tables | 3, and 15 for the restarted process |
| When a gain is missing | 3 |
| After CarPlay music | 3, 15 (notification), 20 and 25 (setting), 25 and 29 (Play and "Stay stopped") |
| How the radio hears about other audio | 5, 6 |
| Notification access | 6, 15, 30 |
| Streams, sources and rules | 2, 9, 15 (network security) |
| Data use | 9, 13, 21, 24 |
| Steady volume | 8, 9, 30 |
| Programme schedule: request, parsing, loading, failing | 12, 13, 28 |
| Programme picture | 24, 29, 31 |
| Cairo time | 11 |
| Times on the screen, clock not set | 22, 23, 28 |
| Dates, Hijri | 23 |
| Prayer times | 18, 22 |
| Position | 19, 25, 31 |
| Look: font, colours, day and night | 15, 20, 25, 29, 31 |
| Main screen, dial, right to left | 27, 28, 29 |
| Programme list | 30 |
| Settings, About | 20, 30, 35 |
| Widgets | 25, 26 |
| Wording in English and Arabic | 15, 23, 35 |
| Start with the car | 14, 15, 25 |
| Permissions and manifest | 15, 25, 26, 34 |
| Storage and privacy | 1, 4, 10, 13, 19, 20, 21, 24, 36 |
| Updates | 32 to 35, 39, 40 |
| Licence, public repository | 1, 29, 30, 36, 39 |
| Versions and build, signing | 1, 16 |
| Testing on this computer | every task, and 1 for the guard against the internet |
| Car checks | 17 (1, 2, 3, 8, 9, 10, and 15 in part), 37 (4 to 7, 11 to 18, 21), 40 (19, 20) |

## File map

The base folder is `app/src/main/kotlin/app/quranradio`.
The tests are in `app/src/test/kotlin/app/quranradio`, in the same folders.

| Path under the base folder | What it is responsible for |
|---|---|
| `Clocks.kt` | Every clock the app reads |
| `AppGraph.kt`, `QuranRadioApp.kt` | Connects the parts, created after the unlock |
| `Broadcasts.kt` | Holds a broadcast until its work is done |
| `radio/RadioState.kt`, `radio/RadioEvent.kt`, `radio/RadioAction.kt`, `radio/StreamSource.kt` | The data of the decision core |
| `radio/RadioMachine.kt` | Decides |
| `radio/RadioController.kt` | Runs the machine and carries out its actions |
| `radio/RadioTimers.kt`, `radio/NetworkWatch.kt` | Timers and the default network |
| `radio/StreamPlayer.kt`, `radio/Media3StreamPlayer.kt` | Plays one address |
| `radio/RadioStore.kt` | "Wanted" and the last boot handled |
| `radio/RadioService.kt`, `radio/StopReceiver.kt` | Foreground service, notification, own media session, Stop |
| `audio/FocusGate.kt`, `audio/VoiceWatch.kt`, `audio/CarSound.kt` | Focus, voices, active music, audio mode, pause key |
| `audio/SessionWatch.kt`, `audio/SessionAccessService.kt` | Other apps' media sessions |
| `audio/SteadyVolume.kt`, `audio/SteadyVolumeProcessor.kt` | Steady volume |
| `schedule/CairoTime.kt` | Cairo's clock |
| `schedule/Programme.kt`, `schedule/ScheduleParser.kt`, `schedule/ScheduleApi.kt`, `schedule/ScheduleRepository.kt` | The schedule |
| `picture/PictureApi.kt`, `picture/PictureStore.kt` | The picture of a programme |
| `boot/BootStart.kt`, `boot/BootReceiver.kt` | One start for each boot |
| `prayer/PrayerCalculator.kt`, `prayer/CarPosition.kt` | Prayer times and the position |
| `storage/SavedValues.kt` | Small files of saved values |
| `settings/Settings.kt`, `usage/UsageMeter.kt`, `usage/PlayingMinutes.kt`, `log/EventLog.kt` | Choices, totals, the line for each minute, event log |
| `details/DetailsReader.kt` | What is true at this moment |
| `text/RadioTexts.kt` | Every text, date and time in the app's language |
| `widget/WidgetModel.kt`, `widget/PrayerModel.kt`, `widget/TextSize.kt`, `widget/WidgetPublisher.kt`, `widget/WidgetProviders.kt`, `widget/PrayerAlarm.kt` | The three widgets and the one alarm |
| `ui/Dial.kt`, `ui/HomeModel.kt`, `ui/TodayModel.kt`, `ui/UpdateModel.kt`, `ui/ViewModels.kt` | What the screens say |
| `ui/Palette.kt`, `ui/Parts.kt`, `ui/HomeSizes.kt` | Colours, font, small parts, sizes |
| `ui/DialView.kt`, `ui/HomeScreen.kt`, `ui/TodayScreen.kt`, `ui/SettingsScreen.kt`, `ui/AboutScreen.kt`, `ui/MainActivity.kt` | The screens |
| `update/UpdateManifest.kt`, `update/UpdateApi.kt` | What GitHub answers |
| `update/Updates.kt`, `update/ApkCheck.kt` | The rules of an update |
| `update/ApkInstaller.kt`, `update/SessionInstaller.kt`, `update/UpdateJob.kt` | Installing, and the one job |

| Path in the repository | What it is responsible for |
|---|---|
| `README.md`, `LICENSE`, `NOTICE` | What strangers read first |
| `app/src/main/assets/licences` | The licence texts that the app shows |
| `app/src/test/screens` | The saved pictures of the screens |
| `tools/check-public.sh`, `tools/check-public-test.sh` | Looks for private things in the whole history before a push, and tries that on throwaway repositories |
| `tools/signer.sha256` | The fingerprint of the release key |
| `tools/release.sh`, `tools/update_json.py`, `tools/publish.sh`, `tools/release-test.sh` | Build, pack and publish a release, and try that on throwaway repositories |
| `release-notes` | What is new, in both languages |

## What was checked while writing

All code in this plan was built and tested on 24 December 2026, in a throwaway folder outside every repository.
The plan was replayed task by task from an empty folder: each test step failed first with the message given, and each implementation step then passed with the number of tests given.

| Checked | Result |
|---|---|
| The code in this plan | Taken out of this file again and compared with the tested files: all are the same. Only the Gradle wrapper is not in it, because Task 1 generates it |
| All classes, the service, receivers, widgets and screens | Compiled and tested with Robolectric 4.18.1 on API 28 |
| All tests at the end of Task 35 | 532 passed |
| Pictures of the screens | 28 drawn and looked at. The widgets were drawn in the same way and looked at too |
| The internet during the tests | 0 connections in the whole run. The guard was tried with a test that does connect, and the run failed with the address |
| Android lint and the release build | No errors, 14 warnings, explained in Task 36 |
| Size of the APK | 3,890,316 bytes signed, 3,878,028 bytes unsigned. The limit is 8,000,000 |
| What is in it | Bytecode 3.3 MB: Compose 37 %, Media3 31 %, own code 9 %, Kotlin and coroutines 8 %, other AndroidX 8 %, DataStore 4 %, the rest 3 %. The two fonts take 210 KB, all texts and drawings 160 KB |
| Navigation 3 | It adds 131,678 bytes, which is under the 300 KB that were allowed for it |
| One new minute on the main screen | 30 of 98 parts are looked at again, and nothing is drawn when no text changed |
| Release tools | Run with a throwaway key, a local repository instead of GitHub, and stand-ins for `gh` and `curl`. All refusals of Task 39 were seen |
| The check for private things | All nine cases of its test |
| Licence and font downloads | All checksums fit. The server of gnu.org often did not answer, so Task 1 names a second source with the same bytes |

Not checked, because it needs the car: real sound, focus between two real apps, DiPlay's session, boot broadcasts, the home screen app, GPS, the relay's sound, memory and processor use, whether the car lets an app install another one, and what the car does after it is switched off.
Not checked, because it needs the public repository: a real check, download and installation from GitHub.
The commands of Tasks 17, 37 and 40 were not run.
In Task 16 only the build and the signature check were tried.

## State on 24 December 2026

| Tasks | State |
|---|---|
| 1 to 16, 18 to 36, 39 | Done |
| 17, 37 | Open, because they need the car |
| 38 | Only if the first start in the car takes more than 1.5 s |
| 40 | Begun. The user said yes to the upload, chose the version 0.1.0, and wanted the APK published before the test in the car |

Three reviews at the end found faults in this plan's code, and they are corrected in the repository.
Where the code here differs from the files of the repository, the files count.

### Changes after the first drive

The user tried version 0.1.0 in the car and asked for these changes.
All but the last belong to version 0.2.0, and the spec already says the new rules.

| What the user saw or asked | Cause | Change |
|---|---|---|
| The radio came back 13 s after a CarPlay song | 5 s of waiting, 5 s more because DiPlay's silent track counted as music, 3 s for a new connection | It waits 0.5 s, believes DiPlay's session, and keeps the stream loaded: `RadioAction.Hold` |
| The radio ended when Twitter was opened on the phone, and did not come back | Twitter opened CarPlay's sound without a session that plays, and the radio took it for an app of the car | It pauses, and comes back when that player closes: `waitsForTrack` |
| The button and the picture were not aligned | The picture was 180 dp high and the button 240 dp | The picture is as high as the button, and the row stands in the middle. A trial that also scaled every page to the window was too large for the user |
| No prayer times, because the car has no GPS | Only the GPS was asked | `PlaceSearch` also asks for the approximate place of the internet address, and takes it if it is right to 100 km |
| Playing took 11 to 13 % of one processor core, measured in the car | Steady volume, and a player that woke up 100 times a second | `Decibels` from tables, and no track for data beside the sound |
| The screen should open when the car starts | The first decision was a start in the background | `BootStart` also opens the main screen |
| After the adhan, how long until the iqama, and then how long until the next prayer | The app knew only the adhan | `iqama()` with the minutes of the Saudi ministry, and `Details.shownPrayer`. It comes after version 0.2.0 |

## Phase 1: project and decision core

At the end every playing rule of the spec works and is tested, without any Android code.

### Task 1: Project

A Gradle project that builds for the car and runs tests on Android 9 (API 28).
AGP 9 brings its own Kotlin support, so the plugin `org.jetbrains.kotlin.android` is not applied.
The Compose compiler plugin at 2.5.0 raises that built-in Kotlin to 2.5.0.

The repository will be public, so everything that keeps private things out of it is here from the first commit.
One value stays empty until the public repository exists: `githubRepository` in `gradle.properties`.
The app is complete without it.

No test may use the internet, and the build watches over it.
Every connection of a test that leaves this computer ends at a small proxy inside the build.
It refuses the connection, and the test run fails with the address.
Robolectric would load Android's code during the tests, so Gradle loads it before them.

**Files:**

- Create: `.gitignore`
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `README.md`
- Create: `tools/check-public.sh`
- Create: `tools/check-public-test.sh`
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `LICENSE`
- Create: `gradlew`
- Create: `gradlew.bat`
- Create: `gradle/wrapper/gradle-wrapper.jar`
- Create: `gradle/wrapper/gradle-wrapper.properties`
- Test: `app/src/test/kotlin/app/quranradio/SetupTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
// Version catalog names in gradle/libs.versions.toml, and:
BuildConfig.BUILD_EPOCH_DAY: Long       // the day the app was built
BuildConfig.UPDATE_REPOSITORY: String   // OWNER/REPOSITORY in a release build, empty while it is not set, always empty in a debug build
BuildConfig.SOURCE_ADDRESS: String      // the public source code, empty while it is not set
// :app:checkReleaseApkSize runs with :app:assembleRelease, prints the size and fails above 8,000,000 bytes
// NetworkGuard: a test run that tries to reach the internet fails and names the host
```

- [ ] **Step 1: Create the worktree on its own branch, starting from the branch that holds the spec and this plan**

Run it in the main checkout.
Every later command runs in the root of the new worktree.

```shell
git worktree add -b feature/radio-app ../quran-radio-worktrees/radio-app dev
cd ../quran-radio-worktrees/radio-app
```

Expected: `Preparing worktree (new branch 'radio-app')`

- [ ] **Step 2: Set the tools for this shell**

`ANDROID_HOME` is the folder of the Android SDK.
On a Mac it is usually `~/Library/Android/sdk`.
`sdkmanager` belongs to the "Android SDK Command-line Tools".
If it is not there, install the two packages in the SDK Manager of Android Studio.

```shell
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
export ANDROID_HOME="$HOME/Library/Android/sdk"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.1" "build-tools;37.0.0"
echo "sdk.dir=$ANDROID_HOME" > local.properties
```

Expected: Both packages are installed.
`local.properties` is not committed.

- [ ] **Step 3: The user sets the address for commits**

A public commit shows its author's email address for ever.
GitHub offers a no-reply address for this, on its page Settings, Emails.
The user fills in the two values.
They count for this repository only, never use `--global`.

```shell
git config --local user.name 'NAME TO SHOW'
git config --local user.email 'ID+LOGIN@users.noreply.github.com'
git config --local user.email
```

Expected: An address that ends in `@users.noreply.github.com`.

- [ ] **Step 4: Write the project files**

Create `.gitignore`:

```text
# SPDX-License-Identifier: GPL-3.0-only
.gradle/
.idea/
.kotlin/
build/
local.properties

# The release key and its passwords
*.jks
*.keystore
*.p12
*.pfx
*.pem
signing.properties

# What a car reports can hold addresses, tokens and positions
*.log
captures/
dumps/
```

Create `settings.gradle.kts`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "quran-radio"
include(":app")
```

Create `build.gradle.kts`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.roborazzi) apply false
}
```

Create `gradle.properties`:

```properties
# SPDX-License-Identifier: GPL-3.0-only
org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8
org.gradle.configuration-cache=true
android.useAndroidX=true
kotlin.code.style=official

# OWNER/REPOSITORY on GitHub. It holds the source code, and its releases hold the app. The app looks for updates
# there and shows the address on the About page. While it is empty, updates are off and no release can be made.
githubRepository=
```

Create `gradle/libs.versions.toml`:

```toml
# SPDX-License-Identifier: GPL-3.0-only
[versions]
agp = "9.5.3"
kotlin = "2.5.0"
media3 = "1.11.2"
composeBom = "2026.12.00"
activityCompose = "1.13.1"
coreKtx = "1.20.0"
lifecycle = "2.11.1"
navigation3 = "1.2.2"
datastore = "1.3.0"
profileInstaller = "1.4.1"
coroutines = "1.11.0"
adhan2 = "0.0.7"
junit = "4.13.2"
robolectric = "4.18.1"
androidForTests = "9-robolectric-4913185-2-i7" # Android 9, made for this Robolectric
roborazzi = "1.83.0"

[libraries]
androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "coreKtx" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-navigation3 = { module = "androidx.lifecycle:lifecycle-viewmodel-navigation3", version.ref = "lifecycle" }
androidx-navigation3-runtime = { module = "androidx.navigation3:navigation3-runtime", version.ref = "navigation3" }
androidx-navigation3-ui = { module = "androidx.navigation3:navigation3-ui", version.ref = "navigation3" }
androidx-datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
androidx-profileinstaller = { module = "androidx.profileinstaller:profileinstaller", version.ref = "profileInstaller" }
compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
compose-foundation = { module = "androidx.compose.foundation:foundation" }
compose-material3 = { module = "androidx.compose.material3:material3" }
compose-ui = { module = "androidx.compose.ui:ui" }
compose-ui-test-junit4 = { module = "androidx.compose.ui:ui-test-junit4" }
compose-ui-test-manifest = { module = "androidx.compose.ui:ui-test-manifest" }
media3-exoplayer = { module = "androidx.media3:media3-exoplayer", version.ref = "media3" }
media3-exoplayer-hls = { module = "androidx.media3:media3-exoplayer-hls", version.ref = "media3" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
adhan2 = { module = "com.batoulapps.adhan:adhan2", version.ref = "adhan2" }
junit = { module = "junit:junit", version.ref = "junit" }
robolectric = { module = "org.robolectric:robolectric", version.ref = "robolectric" }
robolectric-android = { module = "org.robolectric:android-all-instrumented", version.ref = "androidForTests" }
roborazzi = { module = "io.github.takahirom.roborazzi:roborazzi", version.ref = "roborazzi" }
roborazzi-compose = { module = "io.github.takahirom.roborazzi:roborazzi-compose", version.ref = "roborazzi" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
roborazzi = { id = "io.github.takahirom.roborazzi", version.ref = "roborazzi" }
```

- [ ] **Step 5: Get the licence**

The text must be the unchanged one.
The server sometimes does not answer.

```shell
curl --fail --silent --show-error --max-time 60 -o LICENSE https://www.gnu.org/licenses/gpl-3.0.txt
echo "3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986  LICENSE" | shasum -a 256 -c -
```

Expected: `LICENSE: OK`
If the server stays silent, GitHub gives out the same text, with the same checksum.

```shell
curl --fail --silent --show-error --max-time 60 https://api.github.com/licenses/gpl-3.0 |
  python3 -I -c 'import json,sys; sys.stdout.write(json.load(sys.stdin)["body"])' > LICENSE
echo "3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986  LICENSE" | shasum -a 256 -c -
```

- [ ] **Step 6: Write the page of the repository**

Create `README.md`:

````markdown
# Quran Radio

A small Android app for a car: it plays the live Quran radio from Cairo, and stays out of the way of calls, prompts and CarPlay music.

**This app is unofficial.**
It is not made by the broadcaster, not connected to it and not approved by it.
The broadcast, the schedule and the programme pictures belong to the broadcaster.
None of them is in this repository.

## What it does

- Plays the live stream, starts with the car, and comes back by itself after CarPlay music.
- Shows the programme from the broadcaster's own schedule, the next prayer, and both dates.
- Has three widgets for the home screen: Play, On air, and Prayer times.
- Follows the car between day and night, in English and Arabic.

It has no accounts, no advertisements and no analytics, and uses no Google services.

## Build

You need JDK 21 and the Android SDK with the platform 37.1 and the build tools 37.0.0.

```shell
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

No test uses the internet.
The design is in [docs/architecture.md](docs/architecture.md).

## Licence

Copyright (C) 2026 the authors of Quran Radio.

This program is free software under the GNU General Public License, version 3 only.
It comes with no warranty.
See [LICENSE](LICENSE), and [NOTICE](NOTICE) for the libraries and the font.
````

- [ ] **Step 7: Write the check for private things**

It looks at every line that any commit ever added, at what is staged, and at the messages, names and email addresses of all commits and tags.
It names only the commit and the file, and never prints the secret itself.
The second script tries it on throwaway repositories.

Create `tools/check-public.sh`:

```shell
#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# The repository is public, and so is every old commit and tag of it. This looks for what must not be in them:
# in each line that a commit ever added, in what is staged now, and in the messages of all commits and tags.
# It prints only where something is, never the text itself, because that may be a secret.
set -eu
cd "$(dirname "$0")/.."
stop() { echo "STOP: $1" >&2; exit 1; }
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
found=0
mark=$(printf '\001')

# Each search ends in this shell and not in $(...), where a failure would only end the part inside.
# report TITLE FILE: any line is a reason to stop
report() {
    [ -s "$2" ] || return 0
    echo "$1"
    LC_ALL=C sort -u "$2"
    echo
    found=1
}
# pick PATTERN IN OUT: the numbers of the lines that match. Only status 1 means that there is none.
pick() {
    LC_ALL=C grep -nE -e "$1" "$2" > "$work/hits" || [ $? = 1 ] || stop 'the search failed'
    cut -d: -f1 "$work/hits" > "$3"
}
# search TITLE PATTERN
search() {
    pick "$2" "$work/text" "$work/numbers"
    LC_ALL=C awk 'NR == FNR { hit[$1]; next } FNR in hit' "$work/numbers" "$work/where" > "$work/places"
    report "$1" "$work/places"
}

[ "$(git rev-parse --is-shallow-repository)" = false ] || stop 'this clone does not have the whole history'
{
    git log --all -m -p -U0 --no-color --no-ext-diff --no-textconv --format="$mark%h"
    echo "${mark}staged"
    git diff --cached -U0 --no-color --no-ext-diff --no-textconv
} > "$work/diffs"
git log --all --format="$mark%h%n%B" > "$work/messages"
git for-each-ref --format="$mark%(refname:short)%0a%(contents)" refs/tags >> "$work/messages"

# "where" and "text" have the same lines: the place, and what was added there.
LC_ALL=C awk -v where="$work/where" -v text="$work/text" -v mark="$mark" '
    substr($0, 1, 1) == mark { place = substr($0, 2); inside = 0; next }
    FILENAME ~ /messages$/ { print place " message" > where; print > text; next }
    /^diff --git / { inside = 0; next }
    !inside && /^\+\+\+ / { file = substr($0, 7); next }
    /^@@ / { inside = 1; next }
    inside && /^\+/ { print place " " file > where; print substr($0, 2) > text }
' "$work/diffs" "$work/messages"
[ -s "$work/text" ] || stop 'there is nothing to search'

git -c core.quotePath=false log --all -m --format= --name-only > "$work/names"
git -c core.quotePath=false ls-files >> "$work/names"
pick '\.([jJ][kK][sS]|keystore|p12|pfx|pem|log|apk)$|(^|/)(signing|local)\.properties$|(^|/)(captures|dumps)/' \
    "$work/names" "$work/numbers"
awk 'NR == FNR { hit[$1]; next } FNR in hit' "$work/numbers" "$work/names" > "$work/places"
report 'Files that never belong here, now or in an old commit:' "$work/places"

search 'A private key or a password:' '-----BEGIN [A-Z ]*PRIVATE KEY|^(store|key)Password *='
search 'A home folder:' '/(Users|home)/[A-Za-z0-9_]'
search 'An address with a token:' 'https?://[^ ]*[?&/~](token|hdnts|hdntl|hmac|sig|signature|expires)[=~]'
search 'An address in a private network:' \
    '(^|[^0-9.])(10|192\.168|172\.(1[6-9]|2[0-9]|3[01]))(\.[0-9]{1,3}){2,3}([^0-9.]|$)'

git log --all --format='%h <%ae>%n%h <%ce>' > "$work/people"
git for-each-ref --format='%(refname:short) %(taggeremail)' refs/tags >> "$work/people"
awk '$2 != "" && $2 !~ /@users\.noreply\.github\.com>$/ { print $1 }' "$work/people" > "$work/places"
report 'An email address that is not hidden by GitHub, in these commits and tags:' "$work/places"

[ "$found" = 0 ] || stop 'do not push.'
echo 'Nothing private found.'
```

Create `tools/check-public-test.sh`:

```shell
#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Tries tools/check-public.sh on throwaway repositories. Every example is put together here, so that this file
# holds nothing that the check would find.
set -eu
script=$(cd "$(dirname "$0")" && pwd)/check-public.sh
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
hidden='-c user.name=x -c user.email=1+x@users.noreply.github.com'
own='-c user.name=x -c user.email=x@private.example'
password="storePass$(echo word)=hunter2"

new() {
    rm -rf "$work/r"
    mkdir -p "$work/r/tools"
    cd "$work/r"
    git init -q -b main
    cp "$script" tools/
    git add -A
    git $hidden commit -q -m 'Add the check'
}
# expect WORDS NAME: the check must say WORDS, must fail unless they are good news, and must not show the secret
expect() {
    said=$(sh tools/check-public.sh 2>&1) && status=0 || status=$?
    good=1
    case "$1" in Nothing*) good=0 ;; esac
    case "$said" in *hunter2*) echo "FAILED, $2: it shows the secret"; exit 1 ;; esac
    case "$said" in *"$1"*) [ "$status" = "$good" ] && echo "ok: $2" && return ;; esac
    echo "FAILED, $2: status $status, $said"
    exit 1
}

new; expect 'Nothing private found.' 'a clean repository'
new; echo "$password" > a; git add a; git $hidden commit -q -m a; git rm -q a; git $hidden commit -q -m b
expect 'A private key or a password:' 'a secret that was added and then deleted'
new; git $hidden commit -q --allow-empty -m "$password"; expect 'A private key or a password:' 'a secret in a message'
new; git $hidden tag -a v1 -m "$password"; expect 'v1 message' 'a secret in the message of a tag'
new; git $own tag -a v1 -m one; expect 'An email address' 'a tag with a personal address'
new; git $own commit -q --allow-empty -m a; expect 'An email address' 'a commit with a personal address'
new; echo "$password" > a; git add a; expect 'staged a' 'a secret that is only staged'
new; mkdir captures; echo a > captures/a; git add .; git $hidden commit -q -m a; expect 'captures/a' 'a forbidden file'
new; mkdir "$work/bin"; printf '#!/bin/sh\nexit 2\n' > "$work/bin/grep"; chmod +x "$work/bin/grep"
PATH="$work/bin:$PATH" expect 'the search failed' 'a search that does not work'
```

```shell
chmod +x tools/check-public.sh tools/check-public-test.sh
tools/check-public-test.sh
```

Expected: Nine lines that begin with `ok:`.

```shell
git add -A
tools/check-public.sh
```

Expected for now: `STOP: do not push.`
It may name home folders in `BRIEF.md` and in documents of old commits, and old commits for their email address.
It looks at every branch of this computer, so other designs can be among them.
Both end with the clean first commit in [Task 39](#task-39-release-tools).
It must name nothing else, and no line may begin with `staged`.

- [ ] **Step 8: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/SetupTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.app.Application
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SetupTest {
    @Test fun testsRunOnTheCarsAndroid() {
        assertEquals(28, Build.VERSION.SDK_INT)
        assertEquals("app.quranradio", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.BUILD_EPOCH_DAY > 20_000)
    }
}
```

- [ ] **Step 9: Create the Gradle wrapper, so that later steps do not depend on the installed Gradle**

```shell
gradle wrapper --gradle-version 9.9.4
```

Expected: `BUILD SUCCESSFUL`, and the files `gradlew`, `gradlew.bat` and `gradle/wrapper/` exist.

- [ ] **Step 10: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: FAILED: the project `:app` has no build file yet, so the task `testDebugUnitTest` is not found.

- [ ] **Step 11: Write the app's build file and a first manifest**

Create `app/build.gradle.kts`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
import com.android.build.api.artifact.SingleArtifact
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDate
import java.util.Properties
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.roborazzi)
}

// The release key and its passwords live outside the repository.
val signingFile = File(
    providers.gradleProperty("signingFile").getOrElse("${System.getProperty("user.home")}/.quran-radio/signing.properties")
)
val signing = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use { load(it) }
}

val githubRepository = providers.gradleProperty("githubRepository").getOrElse("")
require(githubRepository.isEmpty() || githubRepository.matches(Regex("[\\w.-]+/[\\w.-]+"))) { "githubRepository is OWNER/REPOSITORY" }
val sourceAddress = if (githubRepository.isEmpty()) "" else "https://github.com/$githubRepository"

android {
    namespace = "app.quranradio"
    compileSdk {
        version = release(37) { minorApiLevel = 1 } // the newest Compose needs 37.1
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "app.quranradio"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        // A car clock earlier than this day is not set yet.
        buildConfigField("long", "BUILD_EPOCH_DAY", "${LocalDate.now().toEpochDay()}L")
        buildConfigField("String", "UPDATE_REPOSITORY", "\"\"") // a debug build has another key, so nothing could update it
        buildConfigField("String", "SOURCE_ADDRESS", "\"$sourceAddress\"")
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = File(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
            buildConfigField("String", "UPDATE_REPOSITORY", "\"$githubRepository\"")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
}

/** The app must stay light. A library that is too heavy for it stops the build here. */
abstract class ApkSizeCheck : DefaultTask() {
    @get:InputDirectory abstract val folder: DirectoryProperty
    @get:Input abstract val maxBytes: Property<Long>

    @TaskAction fun check() {
        folder.get().asFile.walk().filter { it.extension == "apk" }.forEach { apk ->
            logger.lifecycle("${apk.name}: ${apk.length()} bytes")
            if (apk.length() > maxBytes.get()) throw GradleException("The APK is larger than ${maxBytes.get()} bytes")
        }
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    val sizeCheck = tasks.register<ApkSizeCheck>("checkReleaseApkSize") {
        folder = variant.artifacts.get(SingleArtifact.APK)
        maxBytes = 8_000_000
    }
    tasks.matching { it.name == "assembleRelease" }.configureEach { dependsOn(sizeCheck) }
}

/**
 * No test may reach the internet. Every connection of the tests that leaves this computer ends here, as a SOCKS
 * proxy that refuses all of them and remembers their addresses. Java sends loopback connections past it.
 */
abstract class NetworkGuard : BuildService<BuildServiceParameters.None>, AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val seen = ConcurrentLinkedQueue<String>()
    val port get() = server.localPort

    init {
        thread(isDaemon = true) {
            try {
                while (true) server.accept().use(::refuse)
            } catch (_: IOException) { // closed at the end of the build
            }
        }
    }

    private fun refuse(socket: Socket) = try {
        socket.soTimeout = 5_000
        val input = DataInputStream(socket.getInputStream())
        input.readByte()
        input.readFully(ByteArray(input.readUnsignedByte()))
        socket.getOutputStream().write(byteArrayOf(5, 0))
        input.readFully(ByteArray(3))
        val host = when (input.readByte().toInt()) {
            3 -> String(ByteArray(input.readUnsignedByte()).also(input::readFully))
            4 -> InetAddress.getByAddress(ByteArray(16).also(input::readFully)).hostAddress
            else -> InetAddress.getByAddress(ByteArray(4).also(input::readFully)).hostAddress
        }
        seen += "$host:${input.readUnsignedShort()}"
    } catch (e: IOException) {
        seen += "an unknown address"
    }

    fun check() {
        val hosts = generateSequence(seen::poll).toSortedSet()
        if (hosts.isNotEmpty()) throw GradleException("A test tried to reach the internet: ${hosts.joinToString()}")
    }

    override fun close() = server.close()
}

/** The port is another one each time, so it is no input of the tests. */
class GuardArguments(@get:Internal val guard: Provider<NetworkGuard>) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-DsocksProxyHost=127.0.0.1", "-DsocksProxyPort=${guard.get().port}")
}

val networkGuard = gradle.sharedServices.registerIfAbsent("networkGuard", NetworkGuard::class) {}

// Robolectric would load Android itself while the tests run. So Gradle loads it before.
val androidForTests = configurations.create("androidForTests") { isTransitive = false }
val androidForTestsFolder = tasks.register<Sync>("copyAndroidForTests") {
    from(androidForTests)
    into(layout.buildDirectory.dir("android-for-tests"))
}

tasks.withType<Test>().configureEach {
    val guard = networkGuard
    usesService(guard)
    dependsOn(androidForTestsFolder)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("android-for-tests").get().asFile.path)
    jvmArgumentProviders += GuardArguments(guard)
    doLast { guard.get().check() }
}

roborazzi {
    outputDir = file("src/test/screens") // the reference pictures, kept in git
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.adhan2)

    androidForTests(libs.robolectric.android)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.ui.test.manifest)
}
```

Create `app/src/main/AndroidManifest.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <application android:label="Quran Radio" />
</manifest>
```

- [ ] **Step 12: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, 1 test passed.

- [ ] **Step 13: Commit**

```shell
git add \
  .gitignore \
  settings.gradle.kts \
  build.gradle.kts \
  gradle.properties \
  gradle/libs.versions.toml \
  README.md \
  tools/check-public.sh \
  tools/check-public-test.sh \
  app/src/test/kotlin/app/quranradio/SetupTest.kt \
  app/build.gradle.kts \
  app/src/main/AndroidManifest.xml \
  LICENSE \
  gradlew \
  gradlew.bat \
  gradle/wrapper
git commit -m "Set up the project"
```

### Task 2: State and phases

The data the radio decides with, and the phase that is derived from it.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/radio/StreamSource.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/RadioState.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/RadioEvent.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/RadioAction.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/PhaseTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
enum class StreamSource(val url: String) { OFFICIAL, RELAY; val other: StreamSource }
enum class StartKind { DRIVER, AUTOMATIC }
enum class FocusAnswer { GRANTED, DELAYED, FAILED }
enum class FocusChange { GAIN, LOSS, LOSS_TRANSIENT, LOSS_TRANSIENT_CAN_DUCK }
data class SessionSnapshot(
    val access: Boolean = false,              // notification access is granted
    val carPlayPresent: Boolean = false,      // DiPlay has an active session
    val carPlayAppearedAtMs: Long? = null,    // null if it was there when the watch started
    val carPlayPlaying: Boolean = false,
    val otherPlaying: Boolean = false,        // any other app's session is playing
)
data class VoiceSnapshot(callOrAssistant: Boolean, guidance: Boolean)
data class RadioState(
    val wanted: Boolean = false,
    val end: EndReason = EndReason.DRIVER,    // why it is not wanted
    val start: StartKind = StartKind.DRIVER,
    val online: Boolean = false,
    val focus: Focus = Focus.NONE,
    val gate: Gate = Gate.NONE,               // what a start is waiting for
    val player: PlayerPhase = PlayerPhase.IDLE,
    val source: StreamSource = StreamSource.OFFICIAL,
    val otherStreamTried: Boolean = false,    // the other stream already failed in this round
    val failedRounds: Int = 0,
    val sessions: SessionSnapshot = SessionSnapshot(),
    val voice: VoiceSnapshot = VoiceSnapshot(),
    val inCall: Boolean = false,              // a look at the audio mode saw a call, less than 5 quiet seconds ago
    val modeNormalSinceMs: Long? = null,      // the first normal look after that call
    val silentSinceMs: Long? = null,          // the first silent look since a gain is missing
    val afterCarPlay: Boolean = false,        // gave way to CarPlay music and has not come back yet
    val guidanceIgnored: Boolean = false,     // a guidance player that is open but taken as silent
    val lossAtMs: Long? = null,               // set from a loss until focus is held again
    val carPlayPlayedSinceLoss: Boolean = false, // DiPlay's session was playing at some time after the loss
    val reclaimTimesMs: List<Long> = emptyList(), // automatic reclaims in the last 10 minutes
    val resumeAfterCarPlay: Boolean = true,   // the driver's setting
    val pauseFailed: Boolean = false,         // CarPlay did not pause when the driver tapped Play
    val resumedAtMs: Long? = null,            // last automatic return after CarPlay music
    val shortResumesMs: List<Long> = emptyList(), // returns lost again within 10 s, in the last 10 minutes
) {
    val callMutes: Boolean; val guidanceMutes: Boolean; val muted: Boolean; val quiet: Boolean; val gainIsDue: Boolean; val phase: Phase
}
sealed interface RadioEvent    // the spec's events, in full below
sealed interface RadioAction   // the spec's actions, in full below
enum class Timer { LOSS_CHECK, QUIET, SOUND_CHECK, OTHER_SOUND_LIMIT, CARPLAY_PAUSE, GUIDANCE_LIMIT, MUTE_LIMIT, STALL, STEADY, RETRY, RECOVERY }
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/radio/PhaseTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of "Phases", built from the last row up, so that each row also beats those below it. */
class PhaseTest {
    private val playing = RadioState(
        wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING,
    )
    private val connecting = playing.copy(player = PlayerPhase.CONNECTING)
    private val retrying = playing.copy(player = PlayerPhase.RETRY_WAIT)
    private val interrupted = retrying.copy(voice = VoiceSnapshot(callOrAssistant = true))
    private val waitingForQuiet = interrupted.copy(gate = Gate.OTHER_SOUND)
    private val pausingCarPlay = interrupted.copy(gate = Gate.CARPLAY_PAUSE)
    private val offline = pausingCarPlay.copy(online = false)
    private val checking = offline.copy(focus = Focus.CHECKING)
    private val yielded = checking.copy(gate = Gate.CARPLAY_MUSIC)

    @Test fun row11Playing() = assertEquals(Phase.PLAYING, playing.phase)

    @Test fun row10ConnectingWhilePlayerConnects() = assertEquals(Phase.CONNECTING, connecting.phase)

    @Test fun row10ConnectingWhileFocusIsRequested() =
        assertEquals(Phase.CONNECTING, RadioState(wanted = true, online = true).phase)

    @Test fun row9Retrying() = assertEquals(Phase.RETRYING, retrying.phase)

    @Test fun row8Interrupted() = assertEquals(Phase.INTERRUPTED, interrupted.phase)

    @Test fun row7WaitingForQuiet() = assertEquals(Phase.WAITING_FOR_QUIET, waitingForQuiet.phase)

    @Test fun row6PausingCarPlay() = assertEquals(Phase.PAUSING_CARPLAY, pausingCarPlay.phase)

    @Test fun row5WaitingForInternet() = assertEquals(Phase.WAITING_FOR_INTERNET, offline.phase)

    @Test fun row4CheckingSound() = assertEquals(Phase.CHECKING_SOUND, checking.phase)

    @Test fun row3Yielded() = assertEquals(Phase.YIELDED, yielded.phase)

    @Test fun row2GaveWay() {
        listOf(EndReason.CARPLAY_MUSIC, EndReason.OTHER_APP).forEach {
            assertEquals(Phase.GAVE_WAY, yielded.copy(wanted = false, end = it).phase)
        }
    }

    @Test fun row1StoppedByDriverOrNeverStarted() {
        assertEquals(Phase.STOPPED, yielded.copy(wanted = false, end = EndReason.DRIVER).phase)
        assertEquals(Phase.STOPPED, RadioState().phase)
    }

    @Test fun everyMuteReasonIsEnough() {
        assertTrue(playing.copy(focus = Focus.LOST_FOR_NOW).muted)
        assertTrue(playing.copy(focus = Focus.DELAYED).muted)
        assertTrue(playing.copy(focus = Focus.CHECKING).muted)
        assertTrue(playing.copy(voice = VoiceSnapshot(callOrAssistant = true)).muted)
        assertTrue(playing.copy(voice = VoiceSnapshot(guidance = true)).muted)
        assertFalse(playing.copy(voice = VoiceSnapshot(guidance = true), guidanceIgnored = true).muted)
        assertFalse(playing.muted)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.PhaseTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'RadioState'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/radio/StreamSource.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

enum class StreamSource(val url: String) {
    OFFICIAL("https://service.webvideocore.net/CL1olYogIrDWvwqiIKK7eCxOS4PStqG9DuEjAr2ZjZQtvS3d4y9r0cvRhvS17SGN/a_7a4vuubc6mo8.m3u8"),
    RELAY("https://stream.radiojar.com/8s5u5tpdtwzuv");

    val other: StreamSource
        get() = if (this == OFFICIAL) RELAY else OFFICIAL
}
```

Create `app/src/main/kotlin/app/quranradio/radio/RadioState.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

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
    val access: Boolean = false,              // notification access is granted
    val carPlayPresent: Boolean = false,      // DiPlay has an active session
    val carPlayAppearedAtMs: Long? = null,    // null if it was there when the watch started
    val carPlayPlaying: Boolean = false,
    val otherPlaying: Boolean = false,        // any other app's session is playing
)

data class VoiceSnapshot(
    val callOrAssistant: Boolean = false,
    val guidance: Boolean = false,
)

data class RadioState(
    val wanted: Boolean = false,
    val end: EndReason = EndReason.DRIVER,    // why it is not wanted
    val start: StartKind = StartKind.DRIVER,
    val online: Boolean = false,
    val focus: Focus = Focus.NONE,
    val gate: Gate = Gate.NONE,               // what a start is waiting for
    val player: PlayerPhase = PlayerPhase.IDLE,
    val source: StreamSource = StreamSource.OFFICIAL,
    val otherStreamTried: Boolean = false,    // the other stream already failed in this round
    val failedRounds: Int = 0,
    val sessions: SessionSnapshot = SessionSnapshot(),
    val voice: VoiceSnapshot = VoiceSnapshot(),
    val inCall: Boolean = false,              // a look at the audio mode saw a call, less than 5 quiet seconds ago
    val modeNormalSinceMs: Long? = null,      // the first normal look after that call
    val silentSinceMs: Long? = null,          // the first silent look since a gain is missing
    val afterCarPlay: Boolean = false,        // gave way to CarPlay music and has not come back yet
    val guidanceIgnored: Boolean = false,     // a guidance player that is open but taken as silent
    val lossAtMs: Long? = null,               // set from a loss until focus is held again
    val carPlayPlayedSinceLoss: Boolean = false, // DiPlay's session was playing at some time after the loss
    val reclaimTimesMs: List<Long> = emptyList(), // automatic reclaims in the last 10 minutes
    val resumeAfterCarPlay: Boolean = true,   // the driver's setting
    val pauseFailed: Boolean = false,         // CarPlay did not pause when the driver tapped Play
    val resumedAtMs: Long? = null,            // last automatic return after CarPlay music
    val shortResumesMs: List<Long> = emptyList(), // returns lost again within 10 s, in the last 10 minutes
) {
    val callMutes: Boolean
        get() = voice.callOrAssistant || inCall

    val guidanceMutes: Boolean
        get() = voice.guidance && !guidanceIgnored

    val muted: Boolean
        get() = callMutes || guidanceMutes ||
            focus == Focus.LOST_FOR_NOW || focus == Focus.DELAYED || focus == Focus.CHECKING

    /** Nothing else is heard, as far as events can tell. The audio mode is looked at separately. */
    val quiet: Boolean
        get() = !sessions.carPlayPlaying && !sessions.otherPlaying && !voice.callOrAssistant && !guidanceMutes

    /** The focus is lost for a moment and nobody can be heard, so the gain should come now. */
    val gainIsDue: Boolean
        get() = wanted && online && (focus == Focus.LOST_FOR_NOW || focus == Focus.DELAYED) && quiet

    val phase: Phase
        get() = when {
            !wanted && end == EndReason.DRIVER -> Phase.STOPPED
            !wanted -> Phase.GAVE_WAY
            gate == Gate.CARPLAY_MUSIC -> Phase.YIELDED
            focus == Focus.CHECKING -> Phase.CHECKING_SOUND
            !online -> Phase.WAITING_FOR_INTERNET
            gate == Gate.CARPLAY_PAUSE -> Phase.PAUSING_CARPLAY
            gate == Gate.OTHER_SOUND -> Phase.WAITING_FOR_QUIET
            muted -> Phase.INTERRUPTED
            player == PlayerPhase.RETRY_WAIT -> Phase.RETRYING
            player == PlayerPhase.PLAYING && focus == Focus.HELD -> Phase.PLAYING
            else -> Phase.CONNECTING
        }
}
```

Create `app/src/main/kotlin/app/quranradio/radio/RadioEvent.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

sealed interface RadioEvent {
    data class Play(
        val kind: StartKind,
        val sessions: SessionSnapshot,
        val voice: VoiceSnapshot,
        val musicActive: Boolean,
        val inCall: Boolean,                 // Android's audio mode is not normal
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
    data object PlayerReady : RadioEvent     // sound is coming out
    data object PlayerBuffering : RadioEvent // playback ran dry
    data class PlayerFailed(val message: String) : RadioEvent
    data class TimerFired(val timer: Timer) : RadioEvent
}

enum class FocusAnswer { GRANTED, DELAYED, FAILED }
enum class FocusChange { GAIN, LOSS, LOSS_TRANSIENT, LOSS_TRANSIENT_CAN_DUCK }

enum class Timer {
    LOSS_CHECK, QUIET, SOUND_CHECK, OTHER_SOUND_LIMIT, CARPLAY_PAUSE, GUIDANCE_LIMIT,
    MUTE_LIMIT, RECOVERY, STALL, STEADY, RETRY
}
```

Create `app/src/main/kotlin/app/quranradio/radio/RadioAction.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

sealed interface RadioAction {
    data class Connect(val source: StreamSource) : RadioAction // replaces any connection, starts unmuted
    data class SetMuted(val muted: Boolean) : RadioAction
    data object Disconnect : RadioAction
    data object RequestFocus : RadioAction     // answers with FocusResult
    data object AbandonFocus : RadioAction
    data object PauseCarPlay : RadioAction     // through DiPlay's media session
    data object SendPauseKey : RadioAction     // only without notification access
    data object CheckSound : RadioAction       // answers with SoundCheck
    data class StartTimer(val timer: Timer, val delayMs: Long) : RadioAction // replaces a running one
    data class CancelTimer(val timer: Timer) : RadioAction
    data object EndService : RadioAction
    data class Log(val text: String) : RadioAction
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.PhaseTest"
```

Expected: `BUILD SUCCESSFUL`, 13 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/radio/PhaseTest.kt \
  app/src/main/kotlin/app/quranradio/radio/StreamSource.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioState.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioEvent.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioAction.kt
git commit -m "Add the radio state and its phases"
```

### Task 3: State machine

The heart of the app.
Every row of the spec's state tables has a test; [the table after this task](#which-test-covers-which-row) names it.
Timers are actions, so the machine never waits by itself.
Each timer checks that it still applies when it fires, so a stale one does nothing.

Four rules need care, because Android tells nothing by itself here:

| Rule | How |
|---|---|
| Nobody may be playing when the radio comes back by itself | `isMusicActive` is asked at the end of each `QUIET`. While it says yes, the 5 s start again. Our own player is closed before, so it can never answer for itself |
| A call that only the audio mode shows ends without a word | The mode is looked at every 5 s, and the call is over when it was normal for 5 s |
| A focus gain that never comes | `RECOVERY`: after 10 s in which every look found silence, the radio asks for the focus again |
| A tap on Play while the focus is away | It asks for the focus at once, unless a call is seen |

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/radio/RadioMachine.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/FakeRadio.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/StartTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/FocusTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/RecoveryTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/YieldTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/VoiceAndSessionTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/StreamTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/InvariantTest.kt`

**Interfaces:**

- Consumes: Everything from Task 2.
- Produces:

```kotlin
data class Step(val state: RadioState, val actions: List<RadioAction>)
class RadioMachine { fun reduce(state: RadioState, event: RadioEvent, nowMs: Long): Step }
// Test helper, used again in Tasks 10 and 15:
class FakeRadio(online: Boolean = true) {
    companion object {
        fun access(
            carPlayPlaying: Boolean = false,
            otherPlaying: Boolean = false,
            carPlayPresent: Boolean = carPlayPlaying,
            appearedAtMs: Long? = null,
        ): SessionSnapshot
        val noAccess: SessionSnapshot
    }
}
```

- [ ] **Step 1: Write the test driver**

It answers `RequestFocus` and `CheckSound` at once, as the controller will.

Create `app/src/test/kotlin/app/quranradio/radio/FakeRadio.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.RadioAction.CancelTimer
import app.quranradio.radio.RadioAction.CheckSound
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.StartTimer

/** Drives the real machine with a fake clock, and answers its questions the way the controller does. */
class FakeRadio(online: Boolean = true) {
    private data class Running(val timer: Timer, val dueMs: Long, val order: Int)

    private val machine = RadioMachine()
    private val running = mutableListOf<Running>()
    private var order = 0

    var nowMs = 1_000_000L
        private set
    var state = RadioState(online = online)
        private set
    val actions = mutableListOf<RadioAction>()

    var focusAnswer = FocusAnswer.GRANTED
    var musicActive = false
    var inCall = false
    var resumeAfterCarPlay = true

    val phase get() = state.phase
    val timers get() = running.map { it.timer }.toSet()

    /** Told of each focus request that does not come directly from a tap, with the states before and after. */
    var onRequest: (RadioState, RadioState) -> Unit = { _, _ -> }

    fun send(event: RadioEvent) {
        val before = state
        val step = machine.reduce(state, event, nowMs)
        state = step.state
        step.actions.forEach { action ->
            actions += action
            when (action) {
                is StartTimer -> {
                    running.removeAll { it.timer == action.timer }
                    running += Running(action.timer, nowMs + action.delayMs, order++)
                }
                is CancelTimer -> running.removeAll { it.timer == action.timer }
                RequestFocus -> {
                    if ((event as? RadioEvent.Play)?.kind != StartKind.DRIVER) onRequest(before, step.state)
                    send(RadioEvent.FocusResult(focusAnswer))
                }
                CheckSound -> send(RadioEvent.SoundCheck(musicActive, inCall))
                else -> Unit
            }
        }
    }

    /** Moves the clock and fires every timer that ends on the way, in order. */
    fun advance(ms: Long) {
        val until = nowMs + ms
        while (true) {
            val next = running.filter { it.dueMs <= until }
                .minWithOrNull(compareBy({ it.dueMs }, { it.order })) ?: break
            running -= next
            nowMs = next.dueMs
            send(RadioEvent.TimerFired(next.timer))
        }
        nowMs = until
    }

    fun play(
        kind: StartKind = StartKind.DRIVER,
        sessions: SessionSnapshot = access(),
        voice: VoiceSnapshot = VoiceSnapshot(),
    ) = send(RadioEvent.Play(kind, sessions, voice, musicActive, inCall, resumeAfterCarPlay))

    /** Taps Play and lets the sound begin. */
    fun playing(sessions: SessionSnapshot = access()): FakeRadio {
        play(sessions = sessions)
        send(RadioEvent.PlayerReady)
        actions.clear()
        return this
    }

    /** Plays, then CarPlay music takes the sound and the radio yields. */
    fun yielded(): FakeRadio {
        playing()
        carPlayMusicStarts()
        actions.clear()
        return this
    }

    fun carPlayMusicStarts() {
        focus(FocusChange.LOSS)
        sessions(access(carPlayPlaying = true))
        advance(3_000)
    }

    fun carPlayPauses() = sessions(access(carPlayPresent = true))
    fun sessions(sessions: SessionSnapshot) = send(RadioEvent.SessionsChanged(sessions))
    fun focus(change: FocusChange) = send(RadioEvent.FocusChanged(change))
    fun voice(call: Boolean = false, guidance: Boolean = false) =
        send(RadioEvent.VoiceChanged(VoiceSnapshot(callOrAssistant = call, guidance = guidance)))
    fun fail() = send(RadioEvent.PlayerFailed("ERROR_CODE_IO_BAD_HTTP_STATUS"))

    /** What was done, without timers, checks and log lines. */
    fun done(): List<RadioAction> = actions.filterNot {
        it is StartTimer || it is CancelTimer || it is RadioAction.Log || it == CheckSound
    }

    companion object {
        fun access(
            carPlayPlaying: Boolean = false,
            otherPlaying: Boolean = false,
            carPlayPresent: Boolean = carPlayPlaying,
            appearedAtMs: Long? = null,
        ) = SessionSnapshot(true, carPlayPresent, appearedAtMs, carPlayPlaying, otherPlaying)

        val noAccess = SessionSnapshot(access = false)
    }
}
```

- [ ] **Step 2: Write the tests for the "Start" tables**

Create `app/src/test/kotlin/app/quranradio/radio/StartTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SendPauseKey
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "Start" tables. */
class StartTest {
    private val radio = FakeRadio()
    private val call = VoiceSnapshot(callOrAssistant = true)

    @Test fun playWhenAlreadyWantedChangesNothing() {
        radio.playing()
        val before = radio.state
        radio.play()
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun secondTapAfterAFailedPauseAlwaysWins() {
        val music = access(carPlayPlaying = true)
        radio.play(sessions = music)
        radio.advance(3_000)
        assertTrue(radio.state.pauseFailed)
        radio.actions.clear()
        radio.play(sessions = music)
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
        assertFalse(radio.state.pauseFailed)
        assertEquals(setOf(Timer.STALL), radio.timers)
    }

    @Test fun secondTapAlsoWinsWhenTheResumeSettingIsOff() {
        val music = access(carPlayPlaying = true)
        radio.resumeAfterCarPlay = false
        radio.play(sessions = music)
        radio.advance(3_000)
        assertEquals(Phase.GAVE_WAY, radio.phase)
        radio.actions.clear()
        radio.play(sessions = music)
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun playWhileYieldedAsksCarPlayToPause() {
        radio.yielded()
        radio.play(sessions = access(carPlayPlaying = true))
        assertEquals(listOf<RadioAction>(PauseCarPlay), radio.done())
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
        radio.carPlayPauses()
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun playWhenNotWantedBecomesWanted() {
        assertFalse(radio.state.wanted)
        radio.play()
        assertTrue(radio.state.wanted)
    }

    @Test fun driverStartRequestsFocusThenConnects() {
        radio.play()
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun driverStartAsksCarPlayMusicToPause() {
        radio.play(sessions = access(carPlayPlaying = true))
        assertEquals(listOf<RadioAction>(PauseCarPlay), radio.done())
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
    }

    @Test fun carPlayPausesInTime() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.advance(2_900)
        radio.carPlayPauses()
        assertEquals(listOf(PauseCarPlay, RequestFocus, Connect(OFFICIAL)), radio.done())
        assertEquals(setOf(Timer.STALL), radio.timers)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun carPlayDoesNotPauseInTime() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.advance(3_000)
        assertEquals(Phase.YIELDED, radio.phase)
        assertTrue(radio.state.pauseFailed)
        assertEquals(listOf(PauseCarPlay, Disconnect, AbandonFocus), radio.done())
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        assertFalse(radio.state.pauseFailed)
    }

    @Test fun losingAccessWhileCarPlayPausesDoesNotStartTheRadio() {
        radio.play(sessions = access(carPlayPlaying = true))
        radio.sessions(noAccess)
        assertEquals(Phase.PAUSING_CARPLAY, radio.phase)
        radio.advance(3_000)
        assertEquals(EndReason.CARPLAY_MUSIC, radio.state.end)
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertFalse(RequestFocus in radio.actions)
    }

    @Test fun driverStartWithoutAccessSendsOnePauseKeyWhenMusicIsActive() {
        radio.musicActive = true
        radio.play(sessions = noAccess)
        assertEquals(listOf(SendPauseKey, RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartWithoutAccessSendsNoKeyWhenQuiet() {
        radio.play(sessions = noAccess)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartTakesFocusFromAnotherApp() {
        radio.musicActive = true
        radio.play(sessions = access(otherPlaying = true))
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartIgnoresAnOpenNavigationVoiceUntilItDisappears() {
        radio.play(voice = VoiceSnapshot(guidance = true))
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        radio.voice(guidance = false)
        radio.voice(guidance = true)
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun driverStartDuringACallWaitsForItsEnd() {
        radio.play(voice = call)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(120_000)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun driverStartDuringACallSeenOnlyThroughTheAudioModeWaitsForItsEnd() {
        radio.inCall = true
        radio.play()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(120_000)
        assertTrue(radio.done().isEmpty())
        radio.inCall = false
        radio.advance(5_000)
        assertTrue("only the first normal look", radio.done().isEmpty())
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(5_000)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun aCallThatOutlivesItsPlayerIsStillWaitedFor() {
        radio.inCall = true
        radio.play(voice = call)
        radio.advance(12_000)
        radio.voice(call = false)
        assertTrue(radio.done().isEmpty())
        radio.inCall = false
        radio.advance(10_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun driverStartDuringACallPausesCarPlayMusicAfterIt() {
        radio.play(sessions = access(carPlayPlaying = true), voice = call)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        assertEquals(listOf<RadioAction>(PauseCarPlay), radio.done())
    }

    @Test fun automaticStartDuringACallRequestsFocusOnlyAfterIt() {
        radio.play(StartKind.AUTOMATIC, voice = call)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(10_000)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun automaticStartOutlastsALongCall() {
        radio.play(StartKind.AUTOMATIC, voice = call)
        radio.advance(600_000)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun automaticStartOutlastsALongCallSeenOnlyThroughTheAudioMode() {
        radio.inCall = true
        radio.play(StartKind.AUTOMATIC)
        radio.advance(600_000)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.inCall = false
        radio.advance(5_999)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun automaticStartDuringCarPlayMusicYieldsAtOnce() {
        radio.play(StartKind.AUTOMATIC, access(carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        assertFalse(RequestFocus in radio.actions)
    }

    @Test fun automaticStartWaitsSixtySecondsThenGivesWay() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true))
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.advance(59_999)
        assertTrue(radio.state.wanted)
        radio.advance(1)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertFalse(RequestFocus in radio.actions)
    }

    @Test fun automaticStartYieldsWhenCarPlayMusicBeginsDuringTheWait() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true))
        radio.advance(20_000)
        radio.sessions(access(otherPlaying = true, carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun automaticStartGoesOnWhenOtherSoundEnds() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true))
        radio.advance(20_000)
        radio.sessions(access())
        radio.advance(1_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        assertEquals(setOf(Timer.STALL), radio.timers)
    }

    @Test fun automaticStartWhenQuiet() {
        radio.play(StartKind.AUTOMATIC)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun startWithoutInternetWaitsWithNoTimeLimitAndNoTimer() {
        val offline = FakeRadio(online = false)
        offline.inCall = true
        offline.play()
        assertEquals(Phase.WAITING_FOR_INTERNET, offline.phase)
        assertTrue(offline.timers.isEmpty())
        offline.advance(24 * 3_600_000L)
        assertEquals(Phase.WAITING_FOR_INTERNET, offline.phase)
        assertTrue(offline.done().isEmpty())
    }

    @Test fun driverStartThatWaitedForInternetDoesNotTakeSoundFromCarPlay() {
        val offline = FakeRadio(online = false)
        offline.play()
        offline.sessions(access(carPlayPlaying = true))
        offline.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.YIELDED, offline.phase)
        assertFalse(PauseCarPlay in offline.actions)
    }

    @Test fun driverStartThatWaitedForInternetDoesNotTakeSoundFromOthers() {
        val offline = FakeRadio(online = false)
        offline.play()
        offline.musicActive = true
        offline.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.WAITING_FOR_QUIET, offline.phase)
        offline.advance(60_000)
        assertEquals(EndReason.OTHER_APP, offline.state.end)
    }

    @Test fun startThatWaitedForInternetGoesOnWhenQuiet() {
        val offline = FakeRadio(online = false)
        offline.play()
        offline.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.CONNECTING, offline.phase)
        assertEquals(setOf(Timer.STALL), offline.timers)
    }

    // How "other sound" is judged

    @Test fun voicesAndTheAudioModeCountAsOtherSound() {
        listOf(call, VoiceSnapshot(guidance = true)).forEach {
            val fresh = FakeRadio()
            fresh.play(StartKind.AUTOMATIC, voice = it)
            assertEquals(Phase.WAITING_FOR_QUIET, fresh.phase)
        }
        radio.inCall = true
        radio.play(StartKind.AUTOMATIC)
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
        radio.inCall = false
        radio.advance(6_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anIgnoredNavigationVoiceDoesNotCount() {
        radio.play(StartKind.AUTOMATIC, voice = VoiceSnapshot(guidance = true))
        radio.advance(31_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppsPlayingSessionCounts() {
        radio.play(StartKind.AUTOMATIC, access(otherPlaying = true, carPlayPresent = true))
        assertEquals(Phase.WAITING_FOR_QUIET, radio.phase)
    }

    @Test fun activeMusicIsNotUsedWhileDiPlayHasASilentSession() {
        radio.musicActive = true
        radio.play(StartKind.AUTOMATIC, access(carPlayPresent = true))
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun activeMusicCountsInAllOtherCases() {
        listOf(access(), noAccess).forEach {
            val fresh = FakeRadio()
            fresh.musicActive = true
            fresh.play(StartKind.AUTOMATIC, it)
            assertEquals(Phase.WAITING_FOR_QUIET, fresh.phase)
        }
    }
}
```

- [ ] **Step 3: Write the tests for the "Audio focus" table**

Create `app/src/test/kotlin/app/quranradio/radio/FocusTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "Audio focus" table, and for the reclaim rule. */
class FocusTest {
    private val radio = FakeRadio()

    private fun connectCarPlaySilently() {
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_000)
    }

    @Test fun grantedConnects() {
        radio.play()
        assertEquals(Focus.HELD, radio.state.focus)
        assertEquals(PlayerPhase.CONNECTING, radio.state.player)
    }

    @Test fun grantedDoesNotUnmuteWhileANavigationVoiceSounds() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(guidance = true)
        radio.advance(3_000)
        assertEquals(Focus.HELD, radio.state.focus)
        assertFalse(SetMuted(false) in radio.actions)
        radio.voice(guidance = false)
        assertEquals(SetMuted(false), radio.done().last())
    }

    @Test fun delayedWaitsForGain() {
        radio.focusAnswer = FocusAnswer.DELAYED
        radio.play()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertEquals(listOf<RadioAction>(RequestFocus), radio.done())
        radio.focus(FocusChange.GAIN)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
    }

    @Test fun failedGivesWay() {
        radio.focusAnswer = FocusAnswer.FAILED
        radio.play()
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertEquals(Phase.GAVE_WAY, radio.phase)
    }

    @Test fun transientLossMutesUntilGain() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
    }

    @Test fun duckingIsTreatedAsSilence() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT_CAN_DUCK)
        assertEquals(Focus.LOST_FOR_NOW, radio.state.focus)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
    }

    @Test fun gainUnmutes() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.advance(4_000)
        radio.focus(FocusChange.GAIN)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun gainReconnectsAfterTheMuteLimit() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.sessions(access(otherPlaying = true))
        radio.advance(30_000)
        radio.focus(FocusChange.GAIN)
        assertEquals(listOf(SetMuted(true), Disconnect, Connect(OFFICIAL)), radio.done())
    }

    @Test fun lossWithoutAccessGivesWayAtOnce() {
        radio.playing(noAccess)
        radio.focus(FocusChange.LOSS)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertEquals(listOf(SetMuted(true), Disconnect, AbandonFocus, EndService), radio.done())
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun lossWithAccessMutesAndChecks() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertTrue(Timer.LOSS_CHECK in radio.timers)
    }

    @Test fun silentCarPlayConnectionGoesOnAfterThreeSeconds() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.advance(500)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(2_499)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
        radio.advance(1)
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(listOf(SetMuted(true), RequestFocus, SetMuted(false)), radio.done())
        assertFalse(Timer.MUTE_LIMIT in radio.timers)
    }

    @Test fun silentSessionMayAppearUpToThreeSecondsBeforeTheLoss() {
        radio.playing()
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_000)
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun sessionThatAppearedEarlierIsNoReasonToReclaim() {
        radio.playing()
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_001)
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun sessionThatWasThereWhenTheWatchStartedIsNoReasonToReclaim() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun reclaimDuringACallAsksAfterTheCall() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(call = true)
        radio.advance(3_000)
        assertFalse(RequestFocus in radio.actions)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.voice(call = false)
        assertEquals(1, radio.actions.count { it == RequestFocus })
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun reclaimWhileTheAudioModeShowsACallAsksAfterIt() {
        radio.playing()
        radio.inCall = true
        connectCarPlaySilently()
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(90_000)
        assertFalse(RequestFocus in radio.actions)
        assertEquals(PlayerPhase.IDLE, radio.state.player)
        radio.inCall = false
        radio.advance(5_000)
        assertFalse("only the first normal look", RequestFocus in radio.actions)
        radio.advance(5_000)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    /** Our own silent player counts as active music, so it must not be open while the radio looks for music. */
    @Test fun ourOwnPlayerIsClosedWhileACallHoldsTheReclaimBack() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.voice(call = true)
        radio.advance(3_000)
        assertEquals(PlayerPhase.IDLE, radio.state.player)
    }

    @Test fun lossCheckYieldsWhenCarPlayPlays() {
        radio.playing()
        radio.carPlayMusicStarts()
        assertEquals(Phase.YIELDED, radio.phase)
        assertEquals(listOf(SetMuted(true), Disconnect, AbandonFocus), radio.done())
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun musicThatStopsBeforeTheCheckEndsIsStillWaitedFor() {
        radio.playing(access(carPlayPresent = true))
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(carPlayPlaying = true))
        radio.advance(2_000)
        radio.carPlayPauses()
        radio.advance(1_000)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aCallThatPausesTheMusicBeforeTheCheckEndsIsWaitedForToo() {
        radio.playing(access(carPlayPresent = true))
        radio.sessions(access(carPlayPlaying = true)) // the session may change just before the loss
        radio.focus(FocusChange.LOSS)
        radio.voice(call = true)
        radio.carPlayPauses()
        radio.advance(300_000)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppGivesWayAndNeverResumes() {
        radio.playing()
        radio.focus(FocusChange.LOSS)
        radio.sessions(access(otherPlaying = true, carPlayPresent = true, appearedAtMs = radio.nowMs))
        radio.advance(3_000)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertTrue(radio.timers.isEmpty())
        radio.actions.clear()
        radio.sessions(access())
        radio.focus(FocusChange.GAIN)
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(3_600_000)
        assertFalse(radio.state.wanted)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun threeReclaimsInTenMinutesThenItGivesWay() {
        radio.playing()
        repeat(3) {
            connectCarPlaySilently()
            assertEquals(Phase.PLAYING, radio.phase)
            radio.advance(60_000)
        }
        connectCarPlaySilently()
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun reclaimsOlderThanTenMinutesDoNotCount() {
        radio.playing()
        repeat(3) { connectCarPlaySilently() }
        radio.advance(600_000)
        connectCarPlaySilently()
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(1, radio.state.reclaimTimesMs.size)
    }

    @Test fun focusIsKeptWhileWaitingForInternet() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        assertEquals(Focus.HELD, radio.state.focus)
        assertFalse(AbandonFocus in radio.actions)
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf(Disconnect, Connect(OFFICIAL)), radio.done())
    }

    @Test fun lossWhileWaitingForInternetIsHandledTheSameWay() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        connectCarPlaySilently()
        assertEquals(Focus.HELD, radio.state.focus)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        radio.carPlayMusicStarts()
        assertEquals(Phase.YIELDED, radio.phase)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/radio/RecoveryTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Firmware that takes the focus for a moment and never gives it back. */
class RecoveryTest {
    private val radio = FakeRadio()

    private fun requests() = radio.actions.count { it == RequestFocus }

    private fun interrupted() = radio.apply {
        playing()
        focus(FocusChange.LOSS_TRANSIENT)
        actions.clear()
    }

    /** 5 s until our own player is closed, one second for that, and then 10 s without any sound. */
    @Test fun withoutAGainTheRadioAsksAgainAfterTenSilentSeconds() {
        interrupted()
        radio.advance(15_999)
        assertEquals(0, requests())
        assertEquals("our own player would count as music", PlayerPhase.IDLE, radio.state.player)
        radio.advance(1)
        assertEquals(1, requests())
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        assertFalse(Timer.RECOVERY in radio.timers)
    }

    @Test fun aGainInTimeKeepsThePlayer() {
        interrupted()
        radio.advance(4_999)
        radio.focus(FocusChange.GAIN)
        assertEquals(Phase.PLAYING, radio.phase)
        assertFalse(RadioAction.Disconnect in radio.actions)
        radio.advance(60_000)
        assertEquals(0, requests())
    }

    @Test fun aRefusalStartsTheTenSecondsAgain() {
        interrupted()
        radio.focusAnswer = FocusAnswer.FAILED
        radio.advance(16_000)
        assertEquals(1, requests())
        assertEquals("the radio does not give up", Phase.INTERRUPTED, radio.phase)
        radio.advance(9_999)
        assertEquals(1, requests())
        radio.focusAnswer = FocusAnswer.GRANTED
        radio.advance(1)
        assertEquals(2, requests())
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aRequestThatIsOnlyDelayedDoesNotStaySilentForEver() {
        radio.focusAnswer = FocusAnswer.DELAYED
        radio.play()
        radio.focusAnswer = FocusAnswer.GRANTED
        radio.advance(11_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aLongCallCostsNoLookAndIsWaitedFor() {
        interrupted()
        radio.voice(call = true)
        radio.advance(60_000)
        radio.actions.clear()
        radio.advance(3_600_000)
        assertTrue(radio.actions.isEmpty())
        radio.voice(call = false)
        radio.advance(10_999)
        assertEquals(0, requests())
        radio.advance(1)
        assertEquals(1, requests())
    }

    @Test fun aLongCallSeenOnlyThroughTheAudioModeIsWaitedFor() {
        interrupted()
        radio.inCall = true
        radio.advance(3_600_000)
        assertEquals(0, requests())
        radio.inCall = false
        radio.advance(9_999)
        assertEquals(0, requests())
        radio.advance(5_001)
        assertEquals(1, requests())
    }

    @Test fun aCallWithPausesIsOneCall() {
        interrupted()
        repeat(20) {
            radio.voice(call = true)
            radio.advance(20_000)
            radio.voice(call = false)
            radio.advance(9_000)
        }
        assertEquals(0, requests())
        radio.advance(2_000)
        assertEquals(1, requests())
    }

    @Test fun activeMusicAndPlayingSessionsHoldItBack() {
        interrupted()
        radio.musicActive = true
        radio.advance(120_000)
        radio.sessions(access(otherPlaying = true))
        radio.musicActive = false
        radio.advance(120_000)
        assertEquals(0, requests())
        radio.sessions(access())
        radio.advance(11_000)
        assertEquals(1, requests())
    }

    @Test fun directionsDuringItStartTheTenSecondsAgain() {
        interrupted()
        radio.advance(14_000)
        radio.voice(guidance = true)
        radio.advance(5_000)
        radio.voice(guidance = false)
        radio.advance(10_999)
        assertEquals(0, requests())
        radio.advance(1)
        assertEquals(1, requests())
    }

    @Test fun directionsThatNeverCloseAreIgnoredAfterThirtySeconds() {
        interrupted()
        radio.voice(guidance = true)
        radio.advance(30_000 + 11_000)
        assertEquals(1, requests())
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun withoutInternetNothingIsLookedAt() {
        interrupted()
        radio.send(RadioEvent.NetworkLost)
        assertTrue(radio.timers.isEmpty())
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(11_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aTapOnPlayAsksAtOnce() {
        interrupted()
        radio.play()
        assertEquals(1, requests())
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aTapOnPlayAlsoPausesCarPlayAndPassesOpenDirections() {
        interrupted()
        radio.play(sessions = access(carPlayPlaying = true), voice = VoiceSnapshot(guidance = true))
        assertTrue(PauseCarPlay in radio.actions)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aTapOnPlayDuringACallWaits() {
        interrupted()
        radio.play(voice = VoiceSnapshot(callOrAssistant = true))
        radio.inCall = true
        radio.play()
        assertEquals(0, requests())
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.inCall = false
        radio.focus(FocusChange.GAIN)
        assertEquals("the call is not remembered", Phase.PLAYING, radio.phase)
    }

    @Test fun aTapOnPlayAfterACallDoesNotWaitForTheFiveQuietSeconds() {
        radio.inCall = true
        radio.play()
        radio.advance(20_000)
        radio.inCall = false
        radio.play()
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anAutomaticStartIsNoTap() {
        interrupted()
        radio.play(StartKind.AUTOMATIC)
        assertEquals(0, requests())
    }
}
```

- [ ] **Step 4: Write the tests for the "After CarPlay music" table**

Create `app/src/test/kotlin/app/quranradio/radio/YieldTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "After CarPlay music" table, and for each part of "quiet". */
class YieldTest {
    private val radio = FakeRadio()

    private fun assertStillWaiting() {
        assertEquals(Phase.YIELDED, radio.phase)
        assertFalse(RequestFocus in radio.actions)
    }

    private fun assertEndedForCarPlay() {
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertEquals(EndReason.CARPLAY_MUSIC, radio.state.end)
        assertTrue(EndService in radio.actions)
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun withTheSettingOffItEnds() {
        radio.resumeAfterCarPlay = false
        radio.playing()
        radio.carPlayMusicStarts()
        assertEndedForCarPlay()
    }

    @Test fun yieldingKeepsTheServiceAndGivesUpTheRest() {
        radio.playing()
        radio.carPlayMusicStarts()
        assertTrue(radio.state.wanted)
        assertEquals(Focus.NONE, radio.state.focus)
        assertEquals(PlayerPhase.IDLE, radio.state.player)
        assertFalse(EndService in radio.actions)
        assertEquals(listOf(Disconnect, AbandonFocus), radio.done().takeLast(2))
    }

    @Test fun aLongWaitCostsNoTimer() {
        radio.yielded()
        radio.advance(3_600_000)
        assertStillWaiting()
        assertTrue(radio.timers.isEmpty())
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun itComesBackFiveSecondsAfterTheMusic() {
        radio.yielded()
        radio.advance(600_000)
        radio.carPlayPauses()
        radio.advance(4_999)
        assertStillWaiting()
        radio.advance(1)
        assertEquals(listOf(RequestFocus, Connect(OFFICIAL)), radio.done())
        assertEquals(radio.nowMs, radio.state.resumedAtMs)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun itComesBackWhenDiPlaysSessionIsGone() {
        radio.yielded()
        radio.sessions(access())
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aNewSongWithinFiveSecondsStartsTheWaitAgain() {
        radio.yielded()
        radio.carPlayPauses()
        radio.advance(4_000)
        radio.sessions(access(carPlayPlaying = true))
        assertFalse(Timer.QUIET in radio.timers)
        radio.advance(180_000)
        assertStillWaiting()
        radio.carPlayPauses()
        radio.advance(4_999)
        assertStillWaiting()
        radio.advance(1)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aFurtherChangeThatStaysQuietDoesNotRestartTheTimer() {
        radio.yielded()
        radio.carPlayPauses()
        radio.advance(3_000)
        radio.sessions(access())
        radio.advance(2_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aCallOrSiriHoldsItBack() {
        radio.yielded()
        radio.carPlayPauses()
        radio.advance(2_000)
        radio.voice(call = true)
        radio.advance(300_000)
        assertStillWaiting()
        radio.voice(call = false)
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aNavigationVoiceHoldsItBackUntilItIsIgnored() {
        radio.yielded()
        radio.voice(guidance = true)
        radio.carPlayPauses()
        radio.advance(29_999)
        assertStillWaiting()
        radio.advance(5_001)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aNavigationVoiceThatWasOpenBeforeYieldingIsIgnoredInTime() {
        radio.playing()
        radio.voice(guidance = true)
        radio.carPlayMusicStarts()
        radio.carPlayPauses()
        radio.advance(27_000 + 5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anotherAppHoldsItBack() {
        radio.yielded()
        radio.sessions(access(carPlayPresent = true, otherPlaying = true))
        radio.advance(300_000)
        assertStillWaiting()
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun aCallSeenOnlyThroughTheAudioModeHoldsItBack() {
        radio.yielded()
        radio.inCall = true
        radio.carPlayPauses()
        radio.advance(300_000)
        assertStillWaiting()
        assertEquals(setOf(Timer.QUIET), radio.timers)
        radio.inCall = false
        radio.advance(5_000)
        assertStillWaiting() // the first normal look only starts the five quiet seconds
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    /** An app without a media session, or CarPlay sound while DiPlay's session says "paused". */
    @Test fun activeMusicThatNoSessionShowsHoldsItBack() {
        listOf(access(), access(carPlayPresent = true)).forEach { sessions ->
            val fresh = FakeRadio().yielded()
            fresh.musicActive = true
            fresh.sessions(sessions)
            fresh.advance(600_000)
            assertEquals(Phase.YIELDED, fresh.phase)
            assertFalse(RequestFocus in fresh.actions)
            assertEquals(setOf(Timer.QUIET), fresh.timers)
            fresh.musicActive = false
            fresh.advance(5_000)
            assertEquals(Phase.CONNECTING, fresh.phase)
        }
    }

    @Test fun activeMusicAlsoCountsWhenTheReturnHadToWaitForInternet() {
        radio.yielded()
        radio.send(RadioEvent.NetworkLost)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        radio.musicActive = true
        radio.send(RadioEvent.NetworkAvailable)
        radio.advance(600_000)
        assertStillWaiting()
        radio.musicActive = false
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    private fun shortReturn() {
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.advance(9_999)
        radio.carPlayMusicStarts()
    }

    @Test fun threeShortReturnsEndIt() {
        radio.yielded()
        shortReturn()
        assertEquals(Phase.YIELDED, radio.phase)
        shortReturn()
        assertEquals(Phase.YIELDED, radio.phase)
        shortReturn()
        assertEndedForCarPlay()
    }

    @Test fun shortReturnsOlderThanTenMinutesDoNotCount() {
        radio.yielded()
        shortReturn()
        shortReturn()
        radio.advance(600_000)
        shortReturn()
        assertEquals(Phase.YIELDED, radio.phase)
    }

    @Test fun aReturnThatLastedTenSecondsIsNotShort() {
        radio.yielded()
        repeat(4) {
            radio.carPlayPauses()
            radio.advance(5_000 + 10_000)
            radio.carPlayMusicStarts()
            assertEquals(Phase.YIELDED, radio.phase)
        }
        assertTrue(radio.state.shortResumesMs.isEmpty())
    }

    @Test fun aRefusedRequestAfterAReturnGivesWay() {
        radio.yielded()
        radio.focusAnswer = FocusAnswer.FAILED
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.GAVE_WAY, radio.phase)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun theNetworkOnlyChangesOnline() {
        radio.yielded()
        val before = radio.state
        radio.send(RadioEvent.NetworkLost)
        assertEquals(before.copy(online = false), radio.state)
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun comingBackWithoutInternetWaitsForItWithoutFocus() {
        radio.yielded()
        radio.send(RadioEvent.NetworkLost)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        assertFalse(RequestFocus in radio.actions)
        radio.sessions(access(carPlayPlaying = true))
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(Phase.YIELDED, radio.phase)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun switchingTheSettingOffEndsTheWait() {
        radio.yielded()
        radio.send(RadioEvent.ResumeSettingChanged(false))
        assertEndedForCarPlay()
    }

    @Test fun switchingTheSettingOffWhilePlayingAppliesToTheNextLoss() {
        radio.playing()
        radio.send(RadioEvent.ResumeSettingChanged(false))
        assertEquals(Phase.PLAYING, radio.phase)
        radio.carPlayMusicStarts()
        assertEndedForCarPlay()
    }

    @Test fun losingAccessEndsTheWait() {
        radio.yielded()
        radio.sessions(noAccess)
        assertEndedForCarPlay()
    }

    @Test fun stopEndsTheWaitAndTheRadioStaysStopped() {
        radio.yielded()
        radio.carPlayPauses()
        radio.send(RadioEvent.Stop)
        assertEquals(Phase.STOPPED, radio.phase)
        assertTrue(EndService in radio.actions)
        radio.actions.clear()
        radio.advance(60_000)
        assertEquals(Phase.STOPPED, radio.phase)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun aRestartedProcessYieldsAgainDuringCarPlayMusic() {
        radio.play(StartKind.AUTOMATIC, access(carPlayPlaying = true))
        assertEquals(Phase.YIELDED, radio.phase)
        radio.carPlayPauses()
        radio.advance(5_000)
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun anAutomaticStartDoesNotEndTheWait() {
        radio.yielded()
        radio.play(StartKind.AUTOMATIC, access())
        assertStillWaiting()
    }
}
```

- [ ] **Step 5: Write the tests for the "Sessions and voices" table**

Create `app/src/test/kotlin/app/quranradio/radio/VoiceAndSessionTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.FakeRadio.Companion.access
import app.quranradio.radio.FakeRadio.Companion.noAccess
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.RadioAction.StartTimer
import app.quranradio.radio.StreamSource.OFFICIAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of the "Sessions and voices" table. */
class VoiceAndSessionTest {
    private val radio = FakeRadio()

    @Test fun anotherSessionStartingWhileFocusIsHeldChangesNothing() {
        radio.playing()
        radio.sessions(access(carPlayPlaying = true, otherPlaying = true))
        assertEquals(Phase.PLAYING, radio.phase)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun accessGrantedLaterAppliesToTheNextLoss() {
        radio.playing(noAccess)
        radio.sessions(access())
        assertTrue(radio.actions.isEmpty())
        radio.focus(FocusChange.LOSS)
        assertEquals(Phase.CHECKING_SOUND, radio.phase)
    }

    @Test fun accessTakenAwayAppliesToTheNextLoss() {
        radio.playing()
        radio.sessions(noAccess)
        radio.focus(FocusChange.LOSS)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
    }

    @Test fun aCallMutesAtOnce() {
        radio.playing()
        radio.voice(call = true)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun theEndOfACallUnmutes() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(10_000)
        radio.voice(call = false)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertFalse(Timer.MUTE_LIMIT in radio.timers)
    }

    @Test fun theEndOfALongCallReconnects() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(300_000)
        radio.voice(call = false)
        assertEquals(listOf(SetMuted(true), Disconnect, Connect(OFFICIAL)), radio.done())
    }

    @Test fun theEndOfACallDoesNotUnmuteWhileFocusIsLost() {
        radio.playing()
        radio.focus(FocusChange.LOSS_TRANSIENT)
        radio.voice(call = true)
        radio.voice(call = false)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertEquals(Phase.INTERRUPTED, radio.phase)
    }

    @Test fun aNavigationVoiceMutesAndStartsItsLimitBeforeTheMuteLimit() {
        radio.playing()
        radio.voice(guidance = true)
        assertEquals(listOf<RadioAction>(SetMuted(true)), radio.done())
        assertEquals(
            listOf(StartTimer(Timer.GUIDANCE_LIMIT, 30_000), StartTimer(Timer.MUTE_LIMIT, 30_000)),
            radio.actions.filterIsInstance<StartTimer>(),
        )
    }

    @Test fun aShortNavigationVoiceUnmutes() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(15_000)
        radio.voice(guidance = false)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertFalse(Timer.GUIDANCE_LIMIT in radio.timers)
    }

    @Test fun aLongNavigationVoiceIsIgnoredWithoutDisconnecting() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(29_999)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.advance(1)
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
        assertFalse(Timer.MUTE_LIMIT in radio.timers)
    }

    @Test fun theNextNavigationVoiceCountsAgain() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(30_000)
        radio.voice(guidance = false)
        assertEquals(Phase.PLAYING, radio.phase)
        radio.voice(guidance = true)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        assertTrue(Timer.GUIDANCE_LIMIT in radio.timers)
    }

    @Test fun aCallDuringAnIgnoredNavigationVoiceStillMutes() {
        radio.playing()
        radio.voice(guidance = true)
        radio.advance(30_000)
        radio.voice(call = true, guidance = true)
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.voice(guidance = true)
        assertEquals(Phase.PLAYING, radio.phase)
    }
}
```

- [ ] **Step 6: Write the tests for "Network and stream", "Mute, stop and restart", and stale events**

Create `app/src/test/kotlin/app/quranradio/radio/StreamTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.RadioAction.StartTimer
import app.quranradio.radio.StreamSource.OFFICIAL
import app.quranradio.radio.StreamSource.RELAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test for each row of "Network and stream" and "Mute, stop and restart", and for stale events. */
class StreamTest {
    private val radio = FakeRadio()

    // Network and stream

    @Test fun networkAvailableResetsFailuresAndReturnsToTheOfficialStream() {
        radio.playing()
        radio.fail()
        radio.fail()
        assertEquals(Phase.RETRYING, radio.phase)
        radio.actions.clear()
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf<RadioAction>(Connect(OFFICIAL)), radio.done())
        assertEquals(0, radio.state.failedRounds)
        assertFalse(Timer.RETRY in radio.timers)
    }

    @Test fun networkAvailableWhileMutedWaitsForTheMuteToEnd() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        radio.voice(call = true)
        radio.send(RadioEvent.NetworkAvailable)
        assertFalse(radio.done().any { it is Connect })
        radio.voice(call = false)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun aChangedNetworkMakesANewConnectionFromTheRelayToo() {
        radio.playing()
        radio.fail()
        radio.send(RadioEvent.PlayerReady)
        assertEquals(RELAY, radio.state.source)
        radio.actions.clear()
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf<RadioAction>(Connect(OFFICIAL)), radio.done())
        assertEquals(setOf(Timer.STALL), radio.timers)
    }

    @Test fun aChangedNetworkWhileMutedDropsTheOldConnection() {
        radio.playing()
        radio.voice(call = true)
        radio.send(RadioEvent.NetworkAvailable)
        assertEquals(listOf(SetMuted(true), Disconnect), radio.done())
        radio.voice(call = false)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun networkLostDisconnectsAndKeepsFocus() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        assertEquals(Phase.WAITING_FOR_INTERNET, radio.phase)
        assertEquals(listOf<RadioAction>(Disconnect), radio.done())
        assertEquals(Focus.HELD, radio.state.focus)
        assertTrue(radio.timers.isEmpty())
    }

    @Test fun playerReadyPlaysAndStartsTheSteadyTimer() {
        radio.play()
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
        assertEquals(setOf(Timer.STEADY), radio.timers)
    }

    @Test fun connectingForTwentySecondsIsAFailure() {
        radio.play()
        radio.advance(19_999)
        assertEquals(OFFICIAL, radio.state.source)
        radio.advance(1)
        assertEquals(Connect(RELAY), radio.done().last())
    }

    /** The official stream must not wait long behind a relay that does not answer either. */
    @Test fun theRelayHasEightSeconds() {
        radio.play()
        radio.fail()
        radio.advance(7_999)
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.advance(1)
        assertEquals(Phase.RETRYING, radio.phase)
    }

    @Test fun duringALongFailureTheOfficialStreamIsTriedAtLeastEveryFiftySeconds() {
        radio.play()
        var last = radio.nowMs
        var seen = 0
        repeat(3_600) {
            radio.actions.clear()
            radio.advance(1_000)
            if (Connect(OFFICIAL) in radio.actions) {
                assertTrue("${radio.nowMs - last}", radio.nowMs - last <= 50_000)
                last = radio.nowMs
                seen++
            }
        }
        assertTrue("$seen", seen > 60)
    }

    @Test fun bufferingForTwentySecondsIsAFailure() {
        radio.playing()
        radio.send(RadioEvent.PlayerBuffering)
        assertEquals(Phase.CONNECTING, radio.phase)
        radio.advance(20_000)
        assertEquals(listOf<RadioAction>(Connect(RELAY)), radio.done())
    }

    @Test fun shortBufferingIsNoFailure() {
        radio.playing()
        radio.send(RadioEvent.PlayerBuffering)
        radio.advance(5_000)
        radio.send(RadioEvent.PlayerReady)
        radio.advance(60_000)
        assertTrue(radio.done().isEmpty())
        assertEquals(Phase.PLAYING, radio.phase)
    }

    @Test fun aFailureTriesTheOtherStreamAtOnce() {
        radio.playing()
        radio.fail()
        assertEquals(listOf<RadioAction>(Connect(RELAY)), radio.done())
        assertEquals(Phase.CONNECTING, radio.phase)
    }

    @Test fun roundsFollowTheRetryTable() {
        radio.play()
        listOf(2_000L, 4_000L, 8_000L, 16_000L, 20_000L, 20_000L, 20_000L).forEach { wait ->
            assertEquals(OFFICIAL, radio.state.source)
            radio.fail()
            assertEquals(RELAY, radio.state.source)
            radio.fail()
            assertEquals(Phase.RETRYING, radio.phase)
            assertEquals(StartTimer(Timer.RETRY, wait), radio.actions.last())
            radio.advance(wait - 1)
            assertEquals(Phase.RETRYING, radio.phase)
            radio.advance(1)
            assertEquals(Phase.CONNECTING, radio.phase)
        }
    }

    @Test fun failuresResetOnlyAfterThirtySecondsOfPlay() {
        radio.play()
        radio.fail()
        radio.fail()
        radio.advance(2_000)
        radio.send(RadioEvent.PlayerReady)
        radio.advance(29_999)
        assertEquals(1, radio.state.failedRounds)
        radio.advance(1)
        assertEquals(0, radio.state.failedRounds)
    }

    @Test fun aFailureWhileMutedOnlyDisconnects() {
        radio.playing()
        radio.voice(call = true)
        radio.fail()
        assertEquals(listOf(SetMuted(true), Disconnect), radio.done())
        assertEquals(Phase.INTERRUPTED, radio.phase)
        radio.voice(call = false)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun aRetryThatEndsWhileMutedWaitsForTheMuteToEnd() {
        radio.playing()
        radio.fail()
        radio.fail()
        radio.voice(call = true)
        radio.actions.clear()
        radio.advance(60_000)
        assertTrue(radio.done().isEmpty())
        radio.voice(call = false)
        assertEquals(listOf<RadioAction>(Connect(OFFICIAL)), radio.done())
    }

    @Test fun theRelayIsKeptWhileItPlaysWellAndLeftOnTheNextFailure() {
        radio.playing()
        radio.fail()
        radio.send(RadioEvent.PlayerReady)
        radio.advance(3_600_000)
        assertEquals(RELAY, radio.state.source)
        radio.fail()
        assertEquals(listOf<RadioAction>(Connect(RELAY), Connect(OFFICIAL)), radio.done())
    }

    // Mute, stop and restart

    @Test fun thirtySecondsOfMuteDisconnectsAndKeepsFocus() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(30_000)
        assertEquals(listOf(SetMuted(true), Disconnect), radio.done())
        assertTrue(radio.state.wanted)
        assertEquals(Focus.HELD, radio.state.focus)
    }

    @Test fun aShortMuteKeepsTheConnection() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(29_999)
        radio.voice(call = false)
        assertEquals(listOf<RadioAction>(SetMuted(true), SetMuted(false)), radio.done())
    }

    @Test fun aLongMuteConnectsAgain() {
        radio.playing()
        radio.voice(call = true)
        radio.advance(30_001)
        radio.voice(call = false)
        assertEquals(Connect(OFFICIAL), radio.done().last())
    }

    @Test fun stopEndsEveryPhase() {
        val phases = mapOf<Phase, FakeRadio.() -> Unit>(
            Phase.CONNECTING to { play() },
            Phase.PLAYING to { playing() },
            Phase.INTERRUPTED to { playing(); voice(call = true) },
            Phase.CHECKING_SOUND to { playing(); focus(FocusChange.LOSS) },
            Phase.YIELDED to { yielded() },
            Phase.WAITING_FOR_INTERNET to { send(RadioEvent.NetworkLost); play() },
            Phase.WAITING_FOR_QUIET to { play(StartKind.AUTOMATIC, FakeRadio.access(otherPlaying = true)) },
            Phase.PAUSING_CARPLAY to { play(sessions = FakeRadio.access(carPlayPlaying = true)) },
            Phase.RETRYING to { play(); fail(); fail() },
        )
        phases.forEach { (phase, prepare) ->
            val fresh = FakeRadio().apply(prepare)
            assertEquals(phase, fresh.phase)
            fresh.actions.clear()
            fresh.send(RadioEvent.Stop)
            assertEquals(Phase.STOPPED, fresh.phase)
            assertEquals(listOf(Disconnect, AbandonFocus, EndService), fresh.done())
            assertTrue(fresh.timers.isEmpty())
        }
    }

    @Test fun stopWhenAlreadyEndedChangesNothing() {
        radio.focusAnswer = FocusAnswer.FAILED
        radio.play()
        radio.actions.clear()
        radio.send(RadioEvent.Stop)
        assertEquals(EndReason.OTHER_APP, radio.state.end)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun sleepAndWakeGoesOn() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        radio.advance(8 * 3_600_000L)
        radio.send(RadioEvent.NetworkAvailable)
        radio.send(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, radio.phase)
    }

    // Stale timers and events

    @Test fun staleTimersDoNothing() {
        radio.playing()
        val before = radio.state
        (Timer.entries - Timer.STEADY).forEach { radio.send(RadioEvent.TimerFired(it)) }
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun staleTimersDoNotEndTheWaitForCarPlay() {
        radio.yielded()
        val before = radio.state
        Timer.entries.forEach { radio.send(RadioEvent.TimerFired(it)) }
        assertEquals(before, radio.state)
        assertTrue(radio.done().isEmpty())
    }

    @Test fun nothingButPlayMovesAStoppedRadio() {
        val stopped = radio.state
        Timer.entries.forEach { radio.send(RadioEvent.TimerFired(it)) }
        radio.focus(FocusChange.GAIN)
        radio.voice(call = true)
        radio.sessions(FakeRadio.access(carPlayPlaying = true))
        radio.send(RadioEvent.SoundCheck(musicActive = false, inCall = false))
        radio.send(RadioEvent.FocusResult(FocusAnswer.GRANTED))
        radio.send(RadioEvent.PlayerReady)
        radio.fail()
        assertEquals(stopped, radio.state)
        assertTrue(radio.actions.isEmpty())
    }

    @Test fun lateEventsOfAClosedPlayerDoNothing() {
        radio.playing()
        radio.send(RadioEvent.NetworkLost)
        val before = radio.state
        radio.actions.clear()
        radio.send(RadioEvent.PlayerReady)
        radio.send(RadioEvent.PlayerBuffering)
        radio.fail()
        assertEquals(before, radio.state)
        assertTrue(radio.actions.isEmpty())
    }
}
```

- [ ] **Step 7: Write the test with 6,000 random histories**

It finds order problems that no table names.

Create `app/src/test/kotlin/app/quranradio/radio/InvariantTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Random histories: the radio must never sound when it may not, and must never get stuck. */
class InvariantTest {
    private val sessions = listOf(
        FakeRadio.noAccess,
        FakeRadio.access(),
        FakeRadio.access(carPlayPresent = true),
        FakeRadio.access(carPlayPlaying = true),
        FakeRadio.access(otherPlaying = true),
        FakeRadio.access(carPlayPlaying = true, otherPlaying = true),
    )

    /** Whether the player can be heard, worked out from the actions alone. */
    private fun audible(actions: List<RadioAction>): Boolean {
        var open = false
        var muted = false
        actions.forEach {
            when (it) {
                is RadioAction.Connect -> { open = true; muted = false }
                RadioAction.Disconnect -> open = false
                is RadioAction.SetMuted -> muted = it.muted
                else -> Unit
            }
        }
        return open && !muted
    }

    private fun FakeRadio.randomStep(random: Random) {
        when (random.nextInt(16)) {
            0 -> play(StartKind.DRIVER, sessions.random(random), VoiceSnapshot(random.nextBoolean(), random.nextBoolean()))
            1 -> play(StartKind.AUTOMATIC, sessions.random(random))
            2 -> if (random.nextInt(4) == 0) send(RadioEvent.Stop)
            3 -> send(RadioEvent.NetworkAvailable)
            4 -> send(RadioEvent.NetworkLost)
            5 -> focus(FocusChange.entries.random(random))
            6, 7 -> sessions(sessions.random(random).let { if (it.carPlayPresent) it.copy(carPlayAppearedAtMs = nowMs) else it })
            8, 9 -> voice(random.nextBoolean(), random.nextBoolean())
            10 -> send(RadioEvent.PlayerReady)
            11 -> send(if (random.nextBoolean()) RadioEvent.PlayerBuffering else RadioEvent.PlayerFailed("x"))
            12 -> inCall = random.nextBoolean()
            13 -> focusAnswer = FocusAnswer.entries.random(random)
            14, 15 -> musicActive = random.nextBoolean()
        }
        advance(random.nextLong(40_000))
    }

    /**
     * Every request that a tap did not make directly, judged by what is really heard at that moment.
     * Active music does not count in two cases: while DiPlay's silent session is there at a first start,
     * and when the radio takes the sound back 3 s after a silent connection, because it hears itself.
     */
    private fun FakeRadio.assertNobodyElseIsHeard(seed: Int) {
        onRequest = { before, now ->
            val say = "seed $seed: $before"
            val reclaims = before.focus == Focus.CHECKING
            assertFalse("a call, $say", now.voice.callOrAssistant || inCall)
            if (!reclaims) assertTrue("our own player is open, $say", now.player == PlayerPhase.IDLE)
            val driverWaited = before.focus == Focus.NONE && before.start == StartKind.DRIVER
            if (!driverWaited) {
                val sessions = now.sessions
                assertFalse("a session, $say", sessions.access && (sessions.carPlayPlaying || sessions.otherPlaying))
                if (!reclaims) assertFalse("directions, $say", now.guidanceMutes)
                val firstStart = before.focus == Focus.NONE && !before.afterCarPlay
                val silentCarPlay = sessions.access && sessions.carPlayPresent
                if (!reclaims && !(firstStart && silentCarPlay)) assertFalse("music, $say", musicActive)
            }
        }
    }

    private fun FakeRadio.assertSafe(seed: Int) {
        if (audible(actions)) {
            assertEquals("seed $seed", Focus.HELD, state.focus)
            assertTrue("seed $seed", !state.muted && state.gate == Gate.NONE && state.wanted && state.online)
        }
        if (!state.wanted) assertTrue("seed $seed: ${timers}", timers.isEmpty())
    }

    @Test fun neverSoundsWhenItMayNot() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val radio = FakeRadio()
            radio.assertNobodyElseIsHeard(seed)
            repeat(40) {
                radio.randomStep(random)
                radio.assertSafe(seed)
            }
        }
    }

    @Test fun neverGetsStuckOnceAllIsQuiet() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val radio = FakeRadio()
            repeat(40) { radio.randomStep(random) }
            radio.focusAnswer = FocusAnswer.GRANTED
            radio.inCall = false
            radio.musicActive = false
            radio.voice()
            radio.sessions(FakeRadio.access())
            radio.send(RadioEvent.NetworkAvailable) // and no gain: some firmware never sends it
            repeat(61) {
                radio.advance(1_000)
                radio.send(RadioEvent.PlayerReady) // the station answers
            }
            if (radio.state.wanted) {
                assertEquals("seed $seed: ${radio.state}", Phase.PLAYING, radio.phase)
            }
        }
    }
}
```

- [ ] **Step 8: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'RadioMachine'` among the errors.

- [ ] **Step 9: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/radio/RadioMachine.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import app.quranradio.radio.RadioAction.AbandonFocus
import app.quranradio.radio.RadioAction.CancelTimer
import app.quranradio.radio.RadioAction.CheckSound
import app.quranradio.radio.RadioAction.Connect
import app.quranradio.radio.RadioAction.Disconnect
import app.quranradio.radio.RadioAction.EndService
import app.quranradio.radio.RadioAction.Log
import app.quranradio.radio.RadioAction.PauseCarPlay
import app.quranradio.radio.RadioAction.RequestFocus
import app.quranradio.radio.RadioAction.SendPauseKey
import app.quranradio.radio.RadioAction.SetMuted
import app.quranradio.radio.RadioAction.StartTimer

data class Step(val state: RadioState, val actions: List<RadioAction>)

/** Decides everything about playing. Pure: it holds no state and touches no Android class. */
class RadioMachine {
    fun reduce(state: RadioState, event: RadioEvent, nowMs: Long): Step = Turn(state, nowMs).run(event)

    companion object {
        const val LOSS_CHECK_MS = 3_000L
        const val SESSION_NEAR_LOSS_MS = 3_000L
        const val QUIET_MS = 5_000L
        const val CARPLAY_PAUSE_MS = 3_000L
        const val GUIDANCE_LIMIT_MS = 30_000L
        const val MUTE_LIMIT_MS = 30_000L
        const val RECOVERY_MS = 10_000L
        const val STALL_MS = 20_000L
        const val RELAY_STALL_MS = 8_000L
        const val STEADY_MS = 30_000L
        const val OTHER_SOUND_LIMIT_MS = 60_000L
        const val SOUND_CHECK_MS = 1_000L
        const val SHORT_RESUME_MS = 10_000L
        const val MAX_RECLAIMS = 3
        const val MAX_SHORT_RESUMES = 3
        const val WINDOW_MS = 600_000L
        val RETRY_MS = listOf(2_000L, 4_000L, 8_000L, 16_000L, 20_000L)
    }
}

/** One event being worked through. `s` is the state so far and `actions` what must be done. */
private class Turn(private var s: RadioState, private val nowMs: Long) {
    private val actions = mutableListOf<RadioAction>()

    /** The player is open, whether or not it can be heard. */
    private val connected: Boolean
        get() = s.player == PlayerPhase.CONNECTING || s.player == PlayerPhase.PLAYING

    /** The radio may sound only with focus and without a mute reason. */
    private val maySound: Boolean
        get() = s.focus == Focus.HELD && !s.muted

    private val yielded: Boolean
        get() = s.wanted && s.gate == Gate.CARPLAY_MUSIC

    fun run(event: RadioEvent): Step {
        val gainWasDue = s.gainIsDue
        when (event) {
            is RadioEvent.Play -> play(event)
            RadioEvent.Stop -> if (s.wanted) finish(EndReason.DRIVER)
            RadioEvent.NetworkAvailable -> networkAvailable()
            RadioEvent.NetworkLost -> networkLost()
            is RadioEvent.ResumeSettingChanged -> resumeSettingChanged(event.on)
            else -> if (s.wanted) runWanted(event)
        }
        if (s.gainIsDue != gainWasDue) watchForGain()
        return Step(s, actions)
    }

    private fun runWanted(event: RadioEvent) {
        when (event) {
            is RadioEvent.FocusResult -> focusResult(event.result)
            is RadioEvent.FocusChanged -> focusChanged(event.change)
            is RadioEvent.SessionsChanged -> sessionsChanged(event.sessions)
            is RadioEvent.VoiceChanged -> voiceChanged(event.voice)
            is RadioEvent.SoundCheck -> soundCheck(event.musicActive, event.inCall)
            RadioEvent.PlayerReady -> playerReady()
            RadioEvent.PlayerBuffering -> playerBuffering()
            is RadioEvent.PlayerFailed -> if (connected) streamFailed(event.message)
            is RadioEvent.TimerFired -> timerFired(event.timer)
            else -> Unit
        }
    }

    // Start

    private fun play(event: RadioEvent.Play) {
        val driver = event.kind == StartKind.DRIVER
        if (driver && s.wanted && s.phase == Phase.INTERRUPTED) return playWhileInterrupted(event)
        if (s.wanted && !(yielded && driver)) return
        val askCarPlay = !s.pauseFailed // the second tap after a failed pause does not wait again
        closeGate()
        s = RadioState(
            wanted = true,
            start = event.kind,
            online = s.online,
            sessions = event.sessions,
            voice = event.voice,
            inCall = event.inCall,
            guidanceIgnored = driver && event.voice.guidance,
            reclaimTimesMs = s.reclaimTimesMs,
            resumeAfterCarPlay = event.resumeAfterCarPlay,
            shortResumesMs = s.shortResumesMs,
        )
        if (s.guidanceMutes) start(Timer.GUIDANCE_LIMIT, RadioMachine.GUIDANCE_LIMIT_MS)
        when {
            !s.online -> waitForInternet()
            driver -> driverStart(event.musicActive, askCarPlay)
            else -> automaticStart(event.musicActive)
        }
    }

    /** The driver hears nothing and asks for it, so nothing but a call is waited for. */
    private fun playWhileInterrupted(event: RadioEvent.Play) {
        if (s.focus == Focus.HELD || event.voice.callOrAssistant || event.inCall) return
        s = s.copy(
            sessions = event.sessions, voice = event.voice, guidanceIgnored = event.voice.guidance,
            inCall = false, modeNormalSinceMs = null,
        )
        if (s.focus == Focus.NONE) {
            cancel(Timer.QUIET)
            driverStart(event.musicActive, askCarPlay = true)
        } else {
            if (s.sessions.carPlayPlaying) actions += PauseCarPlay
            actions += RequestFocus
        }
    }

    /** From here on the automatic rule applies, because the driver may start something else meanwhile. */
    private fun waitForInternet() {
        cancel(Timer.QUIET)
        s = s.copy(start = StartKind.AUTOMATIC, inCall = false, modeNormalSinceMs = null, lossAtMs = null)
    }

    private fun driverStart(musicActive: Boolean, askCarPlay: Boolean) {
        when {
            s.callMutes -> waitForCallEnd()
            s.sessions.access && s.sessions.carPlayPlaying && askCarPlay -> {
                s = s.copy(gate = Gate.CARPLAY_PAUSE)
                actions += PauseCarPlay
                start(Timer.CARPLAY_PAUSE, RadioMachine.CARPLAY_PAUSE_MS)
            }
            else -> {
                if (s.sessions.access && s.sessions.carPlayPlaying) actions += PauseCarPlay // asked again, not waited for
                if (!s.sessions.access && musicActive) actions += SendPauseKey
                actions += RequestFocus
            }
        }
    }

    /** The audio mode sends no event. A call that it showed is over when it was normal for 5 s. */
    private fun lookAtMode(inCall: Boolean) {
        val normalSince = if (inCall || !s.inCall) null else s.modeNormalSinceMs ?: nowMs
        val over = normalSince != null && nowMs - normalSince >= RadioMachine.QUIET_MS
        s = s.copy(
            inCall = inCall || (s.inCall && !over),
            modeNormalSinceMs = normalSince.takeUnless { over },
        )
    }

    /** A call player reports its own end. The audio mode does not, so it is looked at again. */
    private fun waitForCallEnd() {
        if (s.inCall) start(Timer.QUIET, RadioMachine.QUIET_MS)
    }

    private fun automaticStart(musicActive: Boolean) {
        when {
            s.sessions.access && s.sessions.carPlayPlaying -> yieldToCarPlay()
            // The way back from CarPlay music led through a time without internet. The same rule still holds.
            s.afterCarPlay && s.sessions.access && (musicActive || otherSound(musicActive)) -> {
                s = s.copy(gate = Gate.CARPLAY_MUSIC)
                if (s.quiet) start(Timer.QUIET, RadioMachine.QUIET_MS)
            }
            otherSound(musicActive) -> {
                s = s.copy(gate = Gate.OTHER_SOUND)
                start(Timer.OTHER_SOUND_LIMIT, RadioMachine.OTHER_SOUND_LIMIT_MS)
                start(Timer.SOUND_CHECK, RadioMachine.SOUND_CHECK_MS)
            }
            else -> actions += RequestFocus
        }
    }

    private fun otherSound(musicActive: Boolean): Boolean = when {
        s.callMutes || s.guidanceMutes -> true
        s.sessions.access && s.sessions.otherPlaying -> true
        // DiPlay's open but silent track may count as active music.
        s.sessions.access && s.sessions.carPlayPresent -> false
        else -> musicActive
    }

    /** The answer to CheckSound. What it means depends on what the radio is waiting for. */
    private fun soundCheck(musicActive: Boolean, inCall: Boolean) {
        if (s.focus != Focus.NONE && s.focus != Focus.CHECKING) {
            if (s.gainIsDue) recoverAfterSilence(musicActive || inCall)
            return
        }
        lookAtMode(inCall)
        when {
            s.focus == Focus.CHECKING -> judgeLoss()
            s.gate == Gate.CARPLAY_MUSIC -> comeBackIfQuiet(musicActive)
            s.gate == Gate.OTHER_SOUND -> if (!otherSound(musicActive)) {
                closeGate()
                actions += RequestFocus
            }
            s.gate == Gate.CARPLAY_PAUSE || !s.online -> Unit
            s.callMutes && (s.start == StartKind.DRIVER || s.lossAtMs != null) -> waitForCallEnd()
            s.start == StartKind.DRIVER -> driverStart(musicActive, askCarPlay = true)
            else -> automaticStart(musicActive)
        }
    }

    private fun closeGate() {
        when (s.gate) {
            Gate.NONE -> return
            Gate.OTHER_SOUND -> {
                cancel(Timer.OTHER_SOUND_LIMIT)
                cancel(Timer.SOUND_CHECK)
            }
            Gate.CARPLAY_PAUSE -> cancel(Timer.CARPLAY_PAUSE)
            Gate.CARPLAY_MUSIC -> cancel(Timer.QUIET)
        }
        s = s.copy(gate = Gate.NONE)
    }

    // Audio focus

    private fun focusResult(result: FocusAnswer) {
        if (s.focus == Focus.HELD || s.focus == Focus.CHECKING) return
        when (result) {
            FocusAnswer.GRANTED -> focusHeld()
            FocusAnswer.DELAYED -> s = s.copy(focus = Focus.DELAYED)
            // While a gain is missing, the timer asks again after the next 10 silent seconds.
            FocusAnswer.FAILED -> if (s.focus == Focus.NONE) finish(EndReason.OTHER_APP)
        }
    }

    private fun focusHeld() {
        s = s.copy(focus = Focus.HELD, lossAtMs = null, afterCarPlay = false)
        goOn()
    }

    /** Some firmware takes the focus for a moment and never gives it back. */
    private fun watchForGain() {
        s = s.copy(silentSinceMs = null)
        if (s.gainIsDue) {
            // An ordinary gain comes at once. It finds the player still open for the first 5 s.
            start(Timer.RECOVERY, if (connected) RadioMachine.QUIET_MS else RadioMachine.SOUND_CHECK_MS)
        } else {
            cancel(Timer.RECOVERY)
        }
    }

    /** Asks for the focus again after 10 s in which every look found silence. */
    private fun recoverAfterSilence(sound: Boolean) {
        val since = if (sound) null else s.silentSinceMs ?: nowMs
        val asks = since != null && nowMs - since >= RadioMachine.RECOVERY_MS
        s = s.copy(silentSinceMs = if (asks) nowMs else since) // a refusal starts the 10 s again
        start(Timer.RECOVERY, if (sound) RadioMachine.QUIET_MS else RadioMachine.SOUND_CHECK_MS)
        if (asks) {
            actions += Log("No focus gain came, asking again")
            actions += RequestFocus
        }
    }

    private fun focusChanged(change: FocusChange) {
        when (change) {
            FocusChange.GAIN -> if (s.focus == Focus.LOST_FOR_NOW || s.focus == Focus.DELAYED) focusHeld()
            FocusChange.LOSS_TRANSIENT, FocusChange.LOSS_TRANSIENT_CAN_DUCK -> if (s.focus == Focus.HELD) {
                silencing { s = s.copy(focus = Focus.LOST_FOR_NOW) }
            }
            FocusChange.LOSS -> if (s.focus != Focus.NONE && s.focus != Focus.CHECKING) focusLost()
        }
    }

    private fun focusLost() {
        silencing {
            s = s.copy(
                focus = Focus.CHECKING,
                lossAtMs = nowMs,
                carPlayPlayedSinceLoss = s.sessions.carPlayPlaying,
            )
        }
        if (s.sessions.access) {
            start(Timer.LOSS_CHECK, RadioMachine.LOSS_CHECK_MS)
        } else {
            finish(EndReason.OTHER_APP)
        }
    }

    private fun judgeLoss() {
        val loss = s.lossAtMs ?: return
        val sessions = s.sessions
        val appeared = sessions.carPlayAppearedAtMs
        val near = RadioMachine.SESSION_NEAR_LOSS_MS
        val carPlayJustConnected =
            sessions.carPlayPresent && appeared != null && appeared in (loss - near)..(loss + near)
        val reclaims = recent(s.reclaimTimesMs)
        when {
            sessions.carPlayPlaying -> yieldToCarPlay()
            carPlayJustConnected && !sessions.otherPlaying && reclaims.size < RadioMachine.MAX_RECLAIMS -> {
                actions += Log("Taking focus back, ${reclaims.size + 1} of ${RadioMachine.MAX_RECLAIMS}")
                s = s.copy(
                    focus = Focus.NONE,
                    start = StartKind.AUTOMATIC, // if a call delays it, look again before asking
                    reclaimTimesMs = reclaims + nowMs,
                )
                if (s.callMutes) {
                    disconnect() // our own silent player would count as music when the radio looks again
                    waitForCallEnd()
                } else {
                    actions += RequestFocus
                }
            }
            // The music took the focus and stopped again, or a call paused it, before the 3 s ended.
            s.carPlayPlayedSinceLoss && !sessions.otherPlaying -> yieldToCarPlay()
            else -> finish(EndReason.OTHER_APP)
        }
    }

    private fun recent(times: List<Long>) = times.filter { nowMs - it < RadioMachine.WINDOW_MS }

    // After CarPlay music

    private fun yieldToCarPlay(pauseFailed: Boolean = false) {
        val loss = s.lossAtMs
        val resumed = s.resumedAtMs
        val short = loss != null && resumed != null && loss - resumed < RadioMachine.SHORT_RESUME_MS
        val shortResumes = recent(s.shortResumesMs) + listOfNotNull(nowMs.takeIf { short })
        s = s.copy(pauseFailed = pauseFailed, shortResumesMs = shortResumes)
        val takingTurns = short && shortResumes.size >= RadioMachine.MAX_SHORT_RESUMES
        if (takingTurns || !s.resumeAfterCarPlay || !s.sessions.access) {
            finish(EndReason.CARPLAY_MUSIC)
            return
        }
        // GUIDANCE_LIMIT goes on: a navigation voice left open must not hold the radio back for ever.
        Timer.entries.filter { it != Timer.GUIDANCE_LIMIT }.forEach(::cancel)
        actions += Disconnect
        actions += AbandonFocus
        actions += Log("Waiting for CarPlay music to end")
        s = s.copy(
            start = StartKind.AUTOMATIC,
            focus = Focus.NONE,
            gate = Gate.CARPLAY_MUSIC,
            afterCarPlay = true,
            player = PlayerPhase.IDLE,
            source = StreamSource.OFFICIAL,
            otherStreamTried = false,
            failedRounds = 0,
            lossAtMs = null,
            resumedAtMs = null,
        )
        if (s.quiet) start(Timer.QUIET, RadioMachine.QUIET_MS)
    }

    /** Makes a change, and starts or cancels the 5 quiet seconds when it ends or breaks the quiet. */
    private fun watchingQuiet(change: () -> Unit) {
        val wasQuiet = s.quiet
        change()
        if (!yielded || s.quiet == wasQuiet) return
        if (s.quiet) start(Timer.QUIET, RadioMachine.QUIET_MS) else cancel(Timer.QUIET)
    }

    /** Our own player is closed here, so active music is always somebody else's. */
    private fun comeBackIfQuiet(musicActive: Boolean) {
        if (!s.quiet) return
        if (s.inCall || musicActive) {
            start(Timer.QUIET, RadioMachine.QUIET_MS)
            return
        }
        closeGate()
        s = s.copy(pauseFailed = false)
        if (s.online) {
            s = s.copy(resumedAtMs = nowMs)
            actions += Log("CarPlay music ended")
            actions += RequestFocus
        } else {
            waitForInternet()
        }
    }

    private fun resumeSettingChanged(on: Boolean) {
        s = s.copy(resumeAfterCarPlay = on)
        if (yielded && !on) finish(EndReason.CARPLAY_MUSIC)
    }

    // Sessions and voices

    private fun sessionsChanged(sessions: SessionSnapshot) {
        watchingQuiet { s = s.copy(sessions = sessions) }
        if (s.focus == Focus.CHECKING && sessions.carPlayPlaying) s = s.copy(carPlayPlayedSinceLoss = true)
        when (s.gate) {
            Gate.NONE -> Unit
            Gate.CARPLAY_MUSIC -> if (!sessions.access) finish(EndReason.CARPLAY_MUSIC)
            Gate.OTHER_SOUND -> if (sessions.access && sessions.carPlayPlaying) yieldToCarPlay()
            // Without access nobody can say that the music stopped, so the 3 s go on.
            Gate.CARPLAY_PAUSE -> if (sessions.access && !sessions.carPlayPlaying) {
                closeGate()
                goOn()
            }
        }
    }

    private fun voiceChanged(voice: VoiceSnapshot) {
        val before = s
        // Started before MUTE_LIMIT, so it is handled first when both end together.
        if (voice.guidance && !before.voice.guidance) start(Timer.GUIDANCE_LIMIT, RadioMachine.GUIDANCE_LIMIT_MS)
        if (!voice.guidance && before.voice.guidance) cancel(Timer.GUIDANCE_LIMIT)
        silencing {
            watchingQuiet {
                s = s.copy(voice = voice, guidanceIgnored = s.guidanceIgnored && voice.guidance)
            }
        }
        if (before.muted && !s.muted) goOn()
    }

    /** Makes a change, and mutes the player at once if it may no longer sound. */
    private fun silencing(change: () -> Unit) {
        val couldSound = maySound
        change()
        if (couldSound && !maySound && connected) {
            actions += SetMuted(true)
            start(Timer.MUTE_LIMIT, RadioMachine.MUTE_LIMIT_MS)
        }
    }

    /** Called whenever something that held the radio back may have ended. */
    private fun goOn() {
        if (s.gate != Gate.NONE || s.muted || !s.online) return
        when {
            s.focus == Focus.NONE -> actions += CheckSound // soundCheck() starts again from there
            connected -> {
                cancel(Timer.MUTE_LIMIT)
                actions += SetMuted(false)
            }
            s.player == PlayerPhase.IDLE -> connect(s.source)
            else -> Unit // RETRY_WAIT: the retry timer goes on
        }
    }

    // Network and stream

    private fun networkAvailable() {
        val wasOnline = s.online
        s = s.copy(online = true)
        if (!s.wanted || yielded) return
        cancelStreamTimers()
        s = s.copy(source = StreamSource.OFFICIAL, otherStreamTried = false, failedRounds = 0)
        when {
            maySound -> connect(StreamSource.OFFICIAL)
            s.player != PlayerPhase.IDLE -> disconnect()
            !wasOnline && s.focus == Focus.NONE -> actions += CheckSound
        }
    }

    private fun networkLost() {
        s = s.copy(online = false)
        if (!s.wanted || yielded) return
        disconnect()
        closeGate()
        if (s.focus == Focus.NONE) waitForInternet()
    }

    private fun connect(source: StreamSource) {
        s = s.copy(source = source, player = PlayerPhase.CONNECTING)
        actions += Connect(source)
        startStallTimer()
    }

    /** The relay gets less time, because the official stream is tried again only after it. */
    private fun startStallTimer() = start(Timer.STALL, stallMs)

    private val stallMs: Long
        get() = if (s.source == StreamSource.RELAY) RadioMachine.RELAY_STALL_MS else RadioMachine.STALL_MS

    private fun disconnect() {
        cancelStreamTimers()
        cancel(Timer.MUTE_LIMIT)
        s = s.copy(player = PlayerPhase.IDLE)
        actions += Disconnect
    }

    private fun cancelStreamTimers() {
        cancel(Timer.STALL)
        cancel(Timer.STEADY)
        cancel(Timer.RETRY)
    }

    private fun playerReady() {
        if (s.player != PlayerPhase.CONNECTING) return
        s = s.copy(player = PlayerPhase.PLAYING)
        cancel(Timer.STALL)
        start(Timer.STEADY, RadioMachine.STEADY_MS)
    }

    private fun playerBuffering() {
        if (s.player != PlayerPhase.PLAYING) return
        s = s.copy(player = PlayerPhase.CONNECTING)
        cancel(Timer.STEADY)
        startStallTimer()
    }

    private fun streamFailed(reason: String) {
        actions += Log("Stream ${s.source} failed: $reason")
        when {
            !maySound -> {
                disconnect()
                s = s.copy(source = StreamSource.OFFICIAL, otherStreamTried = false)
            }
            !s.otherStreamTried -> {
                cancelStreamTimers()
                s = s.copy(otherStreamTried = true)
                connect(s.source.other)
            }
            else -> {
                disconnect()
                val wait = RadioMachine.RETRY_MS[s.failedRounds.coerceAtMost(RadioMachine.RETRY_MS.lastIndex)]
                s = s.copy(
                    player = PlayerPhase.RETRY_WAIT,
                    source = StreamSource.OFFICIAL,
                    otherStreamTried = false,
                    failedRounds = s.failedRounds + 1,
                )
                start(Timer.RETRY, wait)
            }
        }
    }

    // Timers. Each one checks that it still applies, so a stale timer does nothing.

    private fun timerFired(timer: Timer) {
        when (timer) {
            Timer.LOSS_CHECK -> if (s.focus == Focus.CHECKING) actions += CheckSound
            Timer.QUIET -> if (yielded || (s.inCall && s.focus == Focus.NONE)) actions += CheckSound
            Timer.SOUND_CHECK -> if (s.gate == Gate.OTHER_SOUND) {
                start(Timer.SOUND_CHECK, RadioMachine.SOUND_CHECK_MS)
                actions += CheckSound
            }
            Timer.OTHER_SOUND_LIMIT -> if (s.gate == Gate.OTHER_SOUND) {
                // A call may last long, and the radio must still come when it ends.
                if (s.callMutes) {
                    start(Timer.OTHER_SOUND_LIMIT, RadioMachine.OTHER_SOUND_LIMIT_MS)
                } else {
                    finish(EndReason.OTHER_APP)
                }
            }
            Timer.CARPLAY_PAUSE -> if (s.gate == Gate.CARPLAY_PAUSE) yieldToCarPlay(pauseFailed = true)
            Timer.GUIDANCE_LIMIT -> if (s.guidanceMutes) {
                watchingQuiet { s = s.copy(guidanceIgnored = true) }
                goOn()
            }
            Timer.MUTE_LIMIT -> if (connected && !maySound) disconnect()
            Timer.RECOVERY -> if (s.gainIsDue) {
                if (connected) { // our own silent player counts as music, so it goes first
                    disconnect()
                    start(Timer.RECOVERY, RadioMachine.SOUND_CHECK_MS)
                } else {
                    actions += CheckSound
                }
            }
            Timer.STALL -> if (s.player == PlayerPhase.CONNECTING) streamFailed("no sound for ${stallMs / 1_000} s")
            Timer.STEADY -> if (s.player == PlayerPhase.PLAYING) {
                s = s.copy(failedRounds = 0, otherStreamTried = false)
            }
            Timer.RETRY -> if (s.player == PlayerPhase.RETRY_WAIT) {
                s = s.copy(player = PlayerPhase.IDLE)
                goOn()
            }
        }
    }

    private fun start(timer: Timer, delayMs: Long) {
        actions += StartTimer(timer, delayMs)
    }

    private fun cancel(timer: Timer) {
        actions += CancelTimer(timer)
    }

    // End

    private fun finish(reason: EndReason) {
        Timer.entries.forEach(::cancel)
        actions += Disconnect
        actions += AbandonFocus
        actions += Log("Ended: $reason")
        actions += EndService
        s = RadioState(
            wanted = false,
            end = reason,
            start = s.start,
            online = s.online,
            source = s.source,
            reclaimTimesMs = s.reclaimTimesMs,
            resumeAfterCarPlay = s.resumeAfterCarPlay,
            pauseFailed = s.pauseFailed && reason == EndReason.CARPLAY_MUSIC,
            shortResumesMs = s.shortResumesMs,
        )
    }
}
```

- [ ] **Step 10: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.*"
```

Expected: `BUILD SUCCESSFUL`, 156 tests passed.

- [ ] **Step 11: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/radio/FakeRadio.kt \
  app/src/test/kotlin/app/quranradio/radio/StartTest.kt \
  app/src/test/kotlin/app/quranradio/radio/FocusTest.kt \
  app/src/test/kotlin/app/quranradio/radio/RecoveryTest.kt \
  app/src/test/kotlin/app/quranradio/radio/YieldTest.kt \
  app/src/test/kotlin/app/quranradio/radio/VoiceAndSessionTest.kt \
  app/src/test/kotlin/app/quranradio/radio/StreamTest.kt \
  app/src/test/kotlin/app/quranradio/radio/InvariantTest.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioMachine.kt
git commit -m "Decide playing in a pure state machine"
```

#### Which test covers which row

| Table and row in the spec | Test |
|---|---|
| Phases, rows 1 to 11, and the mute reasons | `PhaseTest`, one test named after each row (Task 2) |
| Start: Play, already wanted, not `YIELDED` | `StartTest.playWhenAlreadyWantedChangesNothing` |
| Start: Play, `YIELDED`, `pauseFailed` true | `StartTest.secondTapAfterAFailedPauseAlwaysWins`, `secondTapAlsoWinsWhenTheResumeSettingIsOff` |
| Start: Play, `YIELDED`, `pauseFailed` false | `StartTest.playWhileYieldedAsksCarPlayToPause` |
| Start: Play, not wanted | `StartTest.playWhenNotWantedBecomesWanted`, `RadioControllerTest.playSavesStartsTheWatchesAndConnects` |
| Start: driver, quiet and online | `StartTest.driverStartRequestsFocusThenConnects` |
| Start: driver, DiPlay playing | `StartTest.driverStartAsksCarPlayMusicToPause` |
| Start: pauses within 3 s | `StartTest.carPlayPausesInTime` |
| Start: still plays after 3 s | `StartTest.carPlayDoesNotPauseInTime` |
| Start: driver, no access, music active | `StartTest.driverStartWithoutAccessSendsOnePauseKeyWhenMusicIsActive`, `driverStartWithoutAccessSendsNoKeyWhenQuiet` |
| Start: driver, another app plays | `StartTest.driverStartTakesFocusFromAnotherApp` |
| Start: driver, navigation voice open | `StartTest.driverStartIgnoresAnOpenNavigationVoiceUntilItDisappears` |
| Start: any, call or Siri | `StartTest.driverStartDuringACallWaitsForItsEnd`, `driverStartDuringACallSeenOnlyThroughTheAudioModeWaitsForItsEnd`, `automaticStartDuringACallRequestsFocusOnlyAfterIt` |
| Start: automatic, DiPlay playing | `StartTest.automaticStartDuringCarPlayMusicYieldsAtOnce` |
| Start: automatic, other sound | `StartTest.automaticStartWaitsSixtySecondsThenGivesWay`, `automaticStartOutlastsALongCall`, `automaticStartOutlastsALongCallSeenOnlyThroughTheAudioMode`, `automaticStartYieldsWhenCarPlayMusicBeginsDuringTheWait`, `automaticStartGoesOnWhenOtherSoundEnds` |
| Start: driver taps Play while interrupted | `RecoveryTest.aTapOnPlayAsksAtOnce`, `aTapOnPlayAlsoPausesCarPlayAndPassesOpenDirections`, `aTapOnPlayDuringACallWaits`, `aTapOnPlayAfterACallDoesNotWaitForTheFiveQuietSeconds`, `anAutomaticStartIsNoTap` |
| Start: automatic, quiet | `StartTest.automaticStartWhenQuiet` |
| Start: not online | `StartTest.startWithoutInternetWaitsWithNoTimeLimitAndNoTimer`, `driverStartThatWaitedForInternetDoesNotTakeSoundFromCarPlay`, `driverStartThatWaitedForInternetDoesNotTakeSoundFromOthers` |
| Other sound: voices and audio mode | `StartTest.voicesAndTheAudioModeCountAsOtherSound`, `anIgnoredNavigationVoiceDoesNotCount` |
| Other sound: another session | `StartTest.anotherAppsPlayingSessionCounts` |
| Other sound: DiPlay silent | `StartTest.activeMusicIsNotUsedWhileDiPlayHasASilentSession` |
| Other sound: all other cases | `StartTest.activeMusicCountsInAllOtherCases` |
| Focus: granted | `FocusTest.grantedConnects`, `grantedDoesNotUnmuteWhileANavigationVoiceSounds` |
| Focus: delayed | `FocusTest.delayedWaitsForGain` |
| Focus: failed | `FocusTest.failedGivesWay` |
| Focus: `LOSS_TRANSIENT` | `FocusTest.transientLossMutesUntilGain` |
| Focus: `LOSS_TRANSIENT_CAN_DUCK` | `FocusTest.duckingIsTreatedAsSilence` |
| Focus: `GAIN` | `FocusTest.gainUnmutes`, `gainReconnectsAfterTheMuteLimit` |
| Focus: no gain comes | `RecoveryTest.withoutAGainTheRadioAsksAgainAfterTenSilentSeconds`, `aGainInTimeKeepsThePlayer`, `aRefusalStartsTheTenSecondsAgain`, `aRequestThatIsOnlyDelayedDoesNotStaySilentForEver` |
| Focus: no gain comes, but somebody can be heard | `RecoveryTest.aLongCallCostsNoLookAndIsWaitedFor`, `aLongCallSeenOnlyThroughTheAudioModeIsWaitedFor`, `aCallWithPausesIsOneCall`, `activeMusicAndPlayingSessionsHoldItBack`, `directionsDuringItStartTheTenSecondsAgain`, `directionsThatNeverCloseAreIgnoredAfterThirtySeconds`, `withoutInternetNothingIsLookedAt` |
| Focus: `LOSS`, no access | `FocusTest.lossWithoutAccessGivesWayAtOnce` |
| Focus: `LOSS`, access | `FocusTest.lossWithAccessMutesAndChecks` |
| Focus: `LOSS_CHECK`, all three true | `FocusTest.silentCarPlayConnectionGoesOnAfterThreeSeconds`, `silentSessionMayAppearUpToThreeSecondsBeforeTheLoss`, `reclaimDuringACallAsksAfterTheCall`, `reclaimWhileTheAudioModeShowsACallAsksAfterIt`, `ourOwnPlayerIsClosedWhileACallHoldsTheReclaimBack` |
| Focus: `LOSS_CHECK`, DiPlay playing | `FocusTest.lossCheckYieldsWhenCarPlayPlays` |
| Focus: `LOSS_CHECK`, DiPlay played since the loss | `FocusTest.musicThatStopsBeforeTheCheckEndsIsStillWaitedFor`, `aCallThatPausesTheMusicBeforeTheCheckEndsIsWaitedForToo` |
| Focus: `LOSS_CHECK`, any other case | `FocusTest.anotherAppGivesWayAndNeverResumes`, `sessionThatAppearedEarlierIsNoReasonToReclaim`, `sessionThatWasThereWhenTheWatchStartedIsNoReasonToReclaim`, `threeReclaimsInTenMinutesThenItGivesWay` |
| Focus kept without internet | `FocusTest.focusIsKeptWhileWaitingForInternet`, `lossWhileWaitingForInternetIsHandledTheSameWay` |
| After music: setting off or access missing | `YieldTest.withTheSettingOffItEnds`, `StartTest.losingAccessWhileCarPlayPausesDoesNotStartTheRadio` |
| After music: setting on | `YieldTest.yieldingKeepsTheServiceAndGivesUpTheRest`, `aLongWaitCostsNoTimer` |
| After music: now quiet | `YieldTest.itComesBackFiveSecondsAfterTheMusic`, `itComesBackWhenDiPlaysSessionIsGone`, `aFurtherChangeThatStaysQuietDoesNotRestartTheTimer` |
| After music: not quiet | `YieldTest.aNewSongWithinFiveSecondsStartsTheWaitAgain`, `aCallOrSiriHoldsItBack`, `aNavigationVoiceHoldsItBackUntilItIsIgnored`, `anotherAppHoldsItBack` |
| After music: `QUIET` ends, active music | `YieldTest.activeMusicThatNoSessionShowsHoldsItBack`, `activeMusicAlsoCountsWhenTheReturnHadToWaitForInternet` |
| After music: `QUIET` ends, mode not normal | `YieldTest.aCallSeenOnlyThroughTheAudioModeHoldsItBack` |
| After music: 3rd short return | `YieldTest.threeShortReturnsEndIt`, `shortReturnsOlderThanTenMinutesDoNotCount`, `aReturnThatLastedTenSecondsIsNotShort` |
| After music: request failed | `YieldTest.aRefusedRequestAfterAReturnGivesWay` |
| After music: network | `YieldTest.theNetworkOnlyChangesOnline`, `comingBackWithoutInternetWaitsForItWithoutFocus` |
| After music: setting switched off | `YieldTest.switchingTheSettingOffEndsTheWait` |
| After music: access taken away | `YieldTest.losingAccessEndsTheWait` |
| After music: Stop | `YieldTest.stopEndsTheWaitAndTheRadioStaysStopped` |
| Sessions: another session starts | `VoiceAndSessionTest.anotherSessionStartingWhileFocusIsHeldChangesNothing` |
| Sessions: access granted or taken away | `VoiceAndSessionTest.accessGrantedLaterAppliesToTheNextLoss`, `accessTakenAwayAppliesToTheNextLoss` |
| Voices: call starts | `VoiceAndSessionTest.aCallMutesAtOnce` |
| Voices: call goes | `VoiceAndSessionTest.theEndOfACallUnmutes`, `theEndOfALongCallReconnects`, `theEndOfACallDoesNotUnmuteWhileFocusIsLost` |
| Voices: navigation starts | `VoiceAndSessionTest.aNavigationVoiceMutesAndStartsItsLimitBeforeTheMuteLimit` |
| Voices: navigation goes within 30 s | `VoiceAndSessionTest.aShortNavigationVoiceUnmutes` |
| Voices: navigation open after 30 s | `VoiceAndSessionTest.aLongNavigationVoiceIsIgnoredWithoutDisconnecting` |
| Voices: ignored one disappears | `VoiceAndSessionTest.theNextNavigationVoiceCountsAgain` |
| Network available | `StreamTest.networkAvailableResetsFailuresAndReturnsToTheOfficialStream`, `networkAvailableWhileMutedWaitsForTheMuteToEnd` |
| Default network changes | `StreamTest.aChangedNetworkMakesANewConnectionFromTheRelayToo`, `aChangedNetworkWhileMutedDropsTheOldConnection` |
| Network lost | `StreamTest.networkLostDisconnectsAndKeepsFocus` |
| Player ready | `StreamTest.playerReadyPlaysAndStartsTheSteadyTimer`, `failuresResetOnlyAfterThirtySecondsOfPlay` |
| Buffering or connecting too long | `StreamTest.connectingForTwentySecondsIsAFailure`, `bufferingForTwentySecondsIsAFailure`, `theRelayHasEightSeconds`, `shortBufferingIsNoFailure` |
| Failure, other stream not tried | `StreamTest.aFailureTriesTheOtherStreamAtOnce` |
| Failure, both failed | `StreamTest.roundsFollowTheRetryTable`, `duringALongFailureTheOfficialStreamIsTriedAtLeastEveryFiftySeconds` |
| Failure, muted | `StreamTest.aFailureWhileMutedOnlyDisconnects`, `aRetryThatEndsWhileMutedWaitsForTheMuteToEnd` |
| Behind the live window | Not a machine event. `Media3StreamPlayer.jumpToLive` handles it (Task 9). It has no automatic test, because it needs a live stream |
| The relay stays while it plays | `StreamTest.theRelayIsKeptWhileItPlaysWellAndLeftOnTheNextFailure` |
| Muted for 30 s | `StreamTest.thirtySecondsOfMuteDisconnectsAndKeepsFocus` |
| Mute ends before 30 s | `StreamTest.aShortMuteKeepsTheConnection` |
| Mute ends after 30 s | `StreamTest.aLongMuteConnectsAgain` |
| Stop, any phase | `StreamTest.stopEndsEveryPhase`, `RadioControllerTest.stopEndsEverythingAndIsSaved` |
| Gives way | `FocusTest.anotherAppGivesWayAndNeverResumes` |
| Restarted process, same boot | `RadioServiceTest.aRestartInTheSameBootStartsAutomatically`, `YieldTest.aRestartedProcessYieldsAgainDuringCarPlayMusic` |
| Restarted process, earlier boot | `RadioServiceTest.aRestartAfterAnEarlierBootEnds` |
| Sleep and wake | `StreamTest.sleepAndWakeGoesOn` |
| Stale timers and late events | `StreamTest.staleTimersDoNothing`, `staleTimersDoNotEndTheWaitForCarPlay`, `lateEventsOfAClosedPlayerDoNothing`, `nothingButPlayMovesAStoppedRadio` |

## Phase 2: hearing and playing

At the end the machine drives real Android parts, each tested alone on API 28.

### Task 4: Event log and saved values

Both write on other threads, so the main thread never waits for the disk.
The saved values are DataStore files.
Each owner reads its file once at the start and then answers from memory, so nothing may be decided before `load()` returned.
The task also has the small helpers that later tests share.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/log/EventLog.kt`
- Create: `app/src/main/kotlin/app/quranradio/storage/SavedValues.kt`
- Test: `app/src/test/kotlin/app/quranradio/log/EventLogTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/storage/SavedValuesTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/Fakes.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
interface EventLog { fun add(text: String); suspend fun read(): String; fun clear() }
class FileEventLog(file: File, now: () -> LocalDateTime, maxBytes: Int = 64 * 1024) : EventLog
fun savedValues(context: Context, name: String): DataStore<Preferences>      // one for each file
suspend fun DataStore<Preferences>.load(): Preferences                       // empty when it cannot be read
suspend fun DataStore<Preferences>.save(change: (MutablePreferences) -> Unit) // returns when it is on the disk
// Test helpers:
fun testContext(): Context
val mainScope: CoroutineScope
fun <T> onMain(work: suspend () -> T): T       // runs it on the main thread and waits for the other threads
fun eventually(isTrue: () -> Boolean)
class MemoryValues : DataStore<Preferences>    // a test can hold back its reads or writes
class FakeLog : EventLog { val lines: MutableList<String> }
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/log/EventLogTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.log

import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EventLogTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "events.log") }
    private val now = { LocalDateTime.parse("2026-12-24T10:00:00.1234") }
    private val log by lazy { FileEventLog(file, now, Dispatchers.Unconfined, maxBytes = 1_000) }

    @Test fun keepsTimeAndText() = runTest {
        log.add("Play")
        assertEquals("2026-12-24T10:00:00.123 Play\n", log.read())
    }

    @Test fun dropsTheOldestLinesAndNeverGrowsPastTheLimit() = runTest {
        repeat(200) {
            log.add("event $it")
            assertTrue(file.length() <= 1_000)
        }
        val lines = log.read().trim().lines()
        assertTrue(lines.last().endsWith("event 199"))
        assertTrue(lines.all { it.startsWith("2026-12-24T10:00:00.123 event ") })
    }

    @Test fun clearEmptiesIt() = runTest {
        log.add("Play")
        log.clear()
        assertEquals("", log.read())
    }

    @Test fun aFileThatCannotBeWrittenIsIgnored() {
        FileEventLog(File(folder.root, "no/such/folder/events.log"), now, Dispatchers.Unconfined).add("Play")
    }

    @Test fun theCallerNeverWaitsForTheDisk() {
        val worker = StandardTestDispatcher()
        val log = FileEventLog(file, now, worker)
        log.add("first")
        log.add("second")
        assertFalse(file.exists())
        worker.scheduler.advanceUntilIdle()
        assertEquals(listOf("first", "second"), file.readLines().map { it.substringAfter(' ') })
    }
}
```

Create `app/src/test/kotlin/app/quranradio/storage/SavedValuesTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.storage

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.quranradio.testContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The only tests with real files. The others use a store in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SavedValuesTest {
    private val context = testContext()
    private val file = context.preferencesDataStoreFile("test")
    private val number = intPreferencesKey("number")

    @Test fun aSavedValueIsOnTheDiskWhenSaveReturns() = runBlocking {
        val job = Job()
        val first = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        first.save { it[number] = 7 }
        assertTrue(file.length() > 0)
        job.cancelAndJoin() // the process ends
        assertEquals(7, savedValues(context, "test").load()[number])
    }

    @Test fun aBrokenFileStartsEmptyAndCanBeWrittenAgain() = runBlocking {
        file.parentFile!!.mkdirs()
        file.writeBytes(ByteArray(40) { 0x7F })
        val values = savedValues(context, "test")
        assertNull(values.load()[number])
        values.save { it[number] = 8 }
        assertEquals(8, values.load()[number])
    }

    @Test fun aFileThatCannotBeWrittenIsIgnored() = runBlocking {
        file.mkdirs() // a folder stands where the file should be
        val values = savedValues(context, "test")
        values.save { it[number] = 9 }
        assertNull(values.load()[number])
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.log.EventLogTest" --tests "app.quranradio.storage.SavedValuesTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'FileEventLog'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/log/EventLog.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.log

import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface EventLog {
    fun add(text: String)
    suspend fun read(): String
    fun clear()
}

/**
 * Keeps the last 64 KB of events. Callers never pass an address, a token, a song title or the position.
 * One worker does everything in order, so the main thread never waits for the disk.
 */
class FileEventLog(
    private val file: File,
    private val now: () -> LocalDateTime,
    private val worker: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val maxBytes: Int = 64 * 1024,
) : EventLog {
    private val scope = CoroutineScope(SupervisorJob() + worker)

    override fun add(text: String) {
        val time = now().truncatedTo(ChronoUnit.MILLIS)
        scope.launch { write("$time $text\n") }
    }

    private fun write(line: String) {
        // A log that cannot be written must never stop the radio.
        try {
            file.parentFile?.mkdirs()
            file.appendText(line)
            if (file.length() > maxBytes) dropOldest()
        } catch (_: IOException) {
        }
    }

    /** Keeps the newest half, from a line start, so this happens rarely. */
    private fun dropOldest() {
        val bytes = file.readBytes()
        val from = bytes.size - maxBytes / 2
        val lineStart = (from until bytes.size).firstOrNull { bytes[it] == '\n'.code.toByte() } ?: return
        file.writeBytes(bytes.copyOfRange(lineStart + 1, bytes.size))
    }

    override suspend fun read(): String = withContext(worker) { if (file.exists()) file.readText() else "" }

    override fun clear() {
        scope.launch { file.delete() }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/storage/SavedValues.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.first

/** One small file of values. There may be only one of these for each file. */
fun savedValues(context: Context, name: String): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    // The car can lose power at any moment. A broken file is worth less than an app that starts.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
) { context.preferencesDataStoreFile(name) }

/** What is on the disk, or nothing when it cannot be read. */
suspend fun DataStore<Preferences>.load(): Preferences = try {
    data.first()
} catch (_: IOException) {
    emptyPreferences()
}

/** Returns when the values are on the disk. A full disk must never stop the radio. */
suspend fun DataStore<Preferences>.save(change: (MutablePreferences) -> Unit) {
    try {
        edit { change(it) }
    } catch (_: IOException) {
    }
}
```

Create `app/src/test/kotlin/app/quranradio/Fakes.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.Context
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import app.quranradio.log.EventLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.robolectric.Shadows.shadowOf

fun testContext(): Context = ApplicationProvider.getApplicationContext()

val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Runs this on the main thread, as the app does, and lets the other threads answer meanwhile. */
fun <T> onMain(work: suspend () -> T): T {
    check(!waiting) { "onMain inside onMain would wait for ever" }
    waiting = true
    try {
        return waitFor(work)
    } finally {
        waiting = false
    }
}

private var waiting = false

@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> waitFor(work: suspend () -> T): T {
    val result = mainScope.async { work() }
    val until = System.nanoTime() + 10_000_000_000
    while (!result.isCompleted) {
        check(System.nanoTime() < until) { "it never ended" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(1)
    }
    return result.getCompleted()
}

/** Waits for work that ends by itself some time later. */
fun eventually(isTrue: () -> Boolean) {
    val until = System.nanoTime() + 10_000_000_000
    while (!isTrue()) {
        check(System.nanoTime() < until) { "it never happened" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(1)
    }
}

/** Saved values without a disk. A test can hold back the first read or the writes, like a slow disk. */
class MemoryValues : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    private val order = Mutex()
    var readable = CompletableDeferred(Unit)
    var writable = CompletableDeferred(Unit)
    val onDisk: Preferences get() = state.value
    override val data = state.onStart { readable.await() }
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = order.withLock {
        val new = transform(state.value)
        writable.await()
        new.also { state.value = it }
    }
}

class FakeLog : EventLog {
    val lines = mutableListOf<String>()
    override fun add(text: String) { lines += text }
    override suspend fun read() = lines.joinToString("\n")
    override fun clear() = lines.clear()
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.log.EventLogTest" --tests "app.quranradio.storage.SavedValuesTest"
```

Expected: `BUILD SUCCESSFUL`, 8 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/log/EventLogTest.kt \
  app/src/test/kotlin/app/quranradio/storage/SavedValuesTest.kt \
  app/src/main/kotlin/app/quranradio/log/EventLog.kt \
  app/src/main/kotlin/app/quranradio/storage/SavedValues.kt \
  app/src/test/kotlin/app/quranradio/Fakes.kt
git commit -m "Add the event log and the saved values"
```

### Task 5: Focus, voices and call mode

Two of the three signals, and the facts that Android 9 reports only when asked.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/audio/FocusGate.kt`
- Create: `app/src/main/kotlin/app/quranradio/audio/CarSound.kt`
- Create: `app/src/main/kotlin/app/quranradio/audio/VoiceWatch.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/FocusGateTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/CarSoundTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/VoiceWatchTest.kt`

**Interfaces:**

- Consumes: `RadioEvent`, `FocusAnswer`, `FocusChange`, `VoiceSnapshot` from Task 2, and the test helpers from Task 4.
- Produces:

```kotlin
interface FocusGate { fun request(): FocusAnswer; fun abandon() }
class AndroidFocusGate(audio: AudioManager, handler: Handler, emit: (RadioEvent) -> Unit) : FocusGate
interface CarSound { val musicActive: Boolean; val mode: Int; val inCall: Boolean; fun sendPauseKey() }   // inCall: the mode is not normal
class AndroidCarSound(audio: AudioManager) : CarSound
interface VoiceWatch { fun start(); fun stop(); fun snapshot(): VoiceSnapshot }
class AndroidVoiceWatch(audio: AudioManager, handler: Handler, emit: (RadioEvent) -> Unit) : VoiceWatch
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/audio/FocusGateTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import app.quranradio.radio.FocusAnswer
import app.quranradio.radio.FocusChange
import app.quranradio.radio.RadioEvent
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class FocusGateTest {
    private val audio = testContext().getSystemService(AudioManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private val gate = AndroidFocusGate(audio, Handler(Looper.getMainLooper())) { events += it }

    @Test fun asksForLongFocusForSpeechThatPausesAndMayBeDelayed() {
        gate.request()
        val request = shadowOf(audio).lastAudioFocusRequest.audioFocusRequest
        assertEquals(AudioManager.AUDIOFOCUS_GAIN, request.focusGain)
        assertEquals(AudioAttributes.USAGE_MEDIA, request.audioAttributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, request.audioAttributes.contentType)
        assertTrue(request.willPauseWhenDucked())
        assertTrue(request.acceptsDelayedFocusGain())
    }

    @Test fun everyAnswerIsTranslated() {
        val answers = mapOf(
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED to FocusAnswer.GRANTED,
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED to FocusAnswer.DELAYED,
            AudioManager.AUDIOFOCUS_REQUEST_FAILED to FocusAnswer.FAILED,
        )
        answers.forEach { (android, answer) ->
            shadowOf(audio).setNextFocusRequestResponse(android)
            assertEquals(answer, gate.request())
        }
    }

    @Test fun everyChangeIsTranslated() {
        gate.request()
        val listener = shadowOf(audio).lastAudioFocusRequest.listener
        listOf(
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            AudioManager.AUDIOFOCUS_GAIN, AudioManager.AUDIOFOCUS_LOSS,
        ).forEach(listener::onAudioFocusChange)
        assertEquals(
            listOf(
                FocusChange.LOSS_TRANSIENT, FocusChange.LOSS_TRANSIENT_CAN_DUCK, FocusChange.GAIN, FocusChange.LOSS,
            ).map(RadioEvent::FocusChanged),
            events,
        )
    }

    @Test fun abandonGivesUpTheSameRequest() {
        gate.request()
        val request = shadowOf(audio).lastAudioFocusRequest.audioFocusRequest
        gate.abandon()
        assertEquals(request, shadowOf(audio).lastAbandonedAudioFocusRequest)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/audio/CarSoundTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.media.AudioManager
import android.view.KeyEvent
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CarSoundTest {
    private val audio = testContext().getSystemService(AudioManager::class.java)
    private val sound = AndroidCarSound(audio)

    @Test fun everyModeButNormalCountsAsACall() {
        assertFalse(sound.inCall)
        listOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION).forEach {
            audio.mode = it
            assertTrue(sound.inCall)
        }
    }

    @Test fun musicActiveIsReadEachTime() {
        assertFalse(sound.musicActive)
        shadowOf(audio).setIsMusicActive(true)
        assertTrue(sound.musicActive)
    }

    @Test fun thePauseKeyIsPressedAndLetGo() {
        sound.sendPauseKey()
        val keys = shadowOf(audio).dispatchedMediaKeyEvents
        assertEquals(listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP), keys.map { it.action })
        assertTrue(keys.all { it.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE })
    }
}
```

Create `app/src/test/kotlin/app/quranradio/audio/VoiceWatchTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.VoiceSnapshot
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class VoiceWatchTest {
    private val audio = testContext().getSystemService(AudioManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private val watch = AndroidVoiceWatch(audio, Handler(Looper.getMainLooper())) { events += it }

    private fun sounding(vararg usages: Int) {
        shadowOf(audio).setActivePlaybackConfigurationsFor(
            usages.map { AudioAttributes.Builder().setUsage(it).build() }, true,
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun voices() = events.map { (it as RadioEvent.VoiceChanged).voice }

    @Test fun callsSiriAndDirectionsAreReported() {
        watch.start()
        sounding(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        sounding(AudioAttributes.USAGE_ASSISTANT, AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        sounding(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        sounding()
        assertEquals(
            listOf(
                VoiceSnapshot(callOrAssistant = true),
                VoiceSnapshot(callOrAssistant = true, guidance = true),
                VoiceSnapshot(guidance = true),
                VoiceSnapshot(),
            ),
            voices(),
        )
    }

    @Test fun otherUsagesAndRepeatsAreNotReported() {
        watch.start()
        sounding(AudioAttributes.USAGE_MEDIA)
        sounding(AudioAttributes.USAGE_NOTIFICATION, AudioAttributes.USAGE_GAME)
        assertTrue(events.isEmpty())
        sounding(AudioAttributes.USAGE_ASSISTANT)
        sounding(AudioAttributes.USAGE_ASSISTANT, AudioAttributes.USAGE_MEDIA)
        assertEquals(1, events.size)
    }

    @Test fun whatSoundsAtTheStartIsInTheSnapshotWithoutAnEvent() {
        sounding(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        watch.start()
        assertEquals(VoiceSnapshot(guidance = true), watch.snapshot())
        assertTrue(events.isEmpty())
    }

    @Test fun nothingIsReportedAfterStop() {
        watch.start()
        watch.stop()
        sounding(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        assertTrue(events.isEmpty())
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.audio.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'AndroidFocusGate'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/audio/FocusGate.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import app.quranradio.radio.FocusAnswer
import app.quranradio.radio.FocusChange
import app.quranradio.radio.RadioEvent

interface FocusGate {
    fun request(): FocusAnswer
    fun abandon()
}

class AndroidFocusGate(
    private val audio: AudioManager,
    handler: Handler,
    private val emit: (RadioEvent) -> Unit,
) : FocusGate {
    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> FocusChange.GAIN
            AudioManager.AUDIOFOCUS_LOSS -> FocusChange.LOSS
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> FocusChange.LOSS_TRANSIENT
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> FocusChange.LOSS_TRANSIENT_CAN_DUCK
            else -> null
        }?.let { emit(RadioEvent.FocusChanged(it)) }
    }

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setWillPauseWhenDucked(true)     // never half volume under another voice
        .setAcceptsDelayedFocusGain(true) // a tap during a call is granted when the call ends
        .setOnAudioFocusChangeListener(listener, handler)
        .build()

    override fun request(): FocusAnswer = when (audio.requestAudioFocus(focusRequest)) {
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> FocusAnswer.GRANTED
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> FocusAnswer.DELAYED
        else -> FocusAnswer.FAILED
    }

    override fun abandon() {
        audio.abandonAudioFocusRequest(focusRequest)
    }
}
```

Create `app/src/main/kotlin/app/quranradio/audio/CarSound.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.media.AudioManager
import android.view.KeyEvent

/** Facts about the car's sound that send no event on Android 9, and the ordinary pause key. */
interface CarSound {
    val musicActive: Boolean
    val mode: Int // of AudioManager
    val inCall: Boolean get() = mode != AudioManager.MODE_NORMAL
    fun sendPauseKey()
}

class AndroidCarSound(private val audio: AudioManager) : CarSound {
    override val musicActive: Boolean get() = audio.isMusicActive
    override val mode: Int get() = audio.mode

    override fun sendPauseKey() {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
    }
}
```

Create `app/src/main/kotlin/app/quranradio/audio/VoiceWatch.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.VoiceSnapshot

interface VoiceWatch {
    fun start()
    fun stop()
    fun snapshot(): VoiceSnapshot
}

/** Android lists every started player with its usage, but not its app. No permission is needed. */
class AndroidVoiceWatch(
    private val audio: AudioManager,
    private val handler: Handler,
    private val emit: (RadioEvent) -> Unit,
) : VoiceWatch {
    private var last = VoiceSnapshot()

    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val new = read(configs)
            if (new == last) return
            last = new
            emit(RadioEvent.VoiceChanged(new))
        }
    }

    override fun start() {
        last = read(audio.activePlaybackConfigurations)
        audio.registerAudioPlaybackCallback(callback, handler)
    }

    override fun stop() = audio.unregisterAudioPlaybackCallback(callback)

    override fun snapshot(): VoiceSnapshot = last

    private fun read(configs: List<AudioPlaybackConfiguration>): VoiceSnapshot {
        val usages = configs.map { it.audioAttributes.usage }
        return VoiceSnapshot(
            callOrAssistant = AudioAttributes.USAGE_VOICE_COMMUNICATION in usages ||
                AudioAttributes.USAGE_ASSISTANT in usages,
            guidance = AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE in usages,
        )
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.audio.*"
```

Expected: `BUILD SUCCESSFUL`, 11 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/audio/FocusGateTest.kt \
  app/src/test/kotlin/app/quranradio/audio/CarSoundTest.kt \
  app/src/test/kotlin/app/quranradio/audio/VoiceWatchTest.kt \
  app/src/main/kotlin/app/quranradio/audio/FocusGate.kt \
  app/src/main/kotlin/app/quranradio/audio/CarSound.kt \
  app/src/main/kotlin/app/quranradio/audio/VoiceWatch.kt
git commit -m "Listen to audio focus, voices and call mode"
```

### Task 6: Media sessions of other apps

The third signal.
DiPlay exists in three builds with three package names.
A session of any of them is CarPlay, and with two present all of them are.
It reads only which app a session belongs to and whether it is playing.
Each session is asked once, when it appears.
After that Android hands over every new state, and nothing happens unless playing or paused really changed: during CarPlay music there are many such calls.
Changes of notification access are seen through the system setting that holds the list of listeners.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/audio/SessionAccessService.kt`
- Create: `app/src/main/kotlin/app/quranradio/audio/SessionWatch.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/SessionWatchTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/SessionAccessServiceTest.kt`

**Interfaces:**

- Consumes: `RadioEvent.SessionsChanged` and `SessionSnapshot` from Task 2.
- Produces:

```kotlin
interface SessionWatch { fun start(); fun stop(); fun snapshot(): SessionSnapshot; fun pauseCarPlay() }
class AndroidSessionWatch(context: Context, handler: Handler, elapsedMs: () -> Long, emit: (RadioEvent) -> Unit) : SessionWatch
class SessionAccessService : NotificationListenerService() {
    companion object { fun component(context: Context): ComponentName; fun granted(context: Context): Boolean }
}
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/audio/SessionWatchTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.SessionSnapshot
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowMediaSessionManager

/** Refuses to list sessions without notification access, as Android does. */
private const val RELEASE = "com.shihab.diplay"
private const val DEBUG = "com.shihab.diplay.hudtest"
private const val AUTOMOTIVE = "com.shilapi.xcertplay"

@Implements(MediaSessionManager::class)
class SessionsWithAccess : ShadowMediaSessionManager() {
    @Implementation
    override fun getActiveSessions(listener: ComponentName): List<MediaController> {
        if (!granted) throw SecurityException("no notification access")
        return super.getActiveSessions(listener)
    }

    companion object {
        var granted = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, shadows = [SessionsWithAccess::class])
class SessionWatchTest {
    private val context = testContext()
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private var now = 5_000L
    private val watch = AndroidSessionWatch(context, Handler(Looper.getMainLooper()), { now }) { events += it }

    @Before fun grant() {
        SessionsWithAccess.granted = true
    }

    private fun controller(packageName: String, state: Int?): MediaController {
        val controller = MediaController(context, MediaSession(context, packageName).sessionToken)
        shadowOf(controller).setPackageName(packageName)
        shadowOf(controller).setPlaybackState(state?.let(::playback))
        return controller
    }

    private fun playback(state: Int) = PlaybackState.Builder().setState(state, 0, 1f).build()

    private fun MediaController.becomes(state: Int) {
        shadowOf(this).setPlaybackState(playback(state))
        shadowOf(this).executeOnPlaybackStateChanged(playback(state))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun appears(controller: MediaController) {
        shadowOf(manager).addController(controller)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun diPlayPlayingAndPausedAreReported() {
        watch.start()
        val diPlay = controller(RELEASE, PlaybackState.STATE_PAUSED)
        appears(diPlay)
        assertEquals(SessionSnapshot(true, true, 5_000, false, false), watch.snapshot())
        now = 9_000
        diPlay.becomes(PlaybackState.STATE_PLAYING)
        assertEquals(SessionSnapshot(true, true, 5_000, true, false), watch.snapshot())
        assertEquals(RadioEvent.SessionsChanged(watch.snapshot()), events.last())
    }

    @Test fun aSessionThatWasThereAtTheStartDidNotAppear() {
        shadowOf(manager).addController(controller(RELEASE, PlaybackState.STATE_PAUSED))
        watch.start()
        assertTrue(watch.snapshot().carPlayPresent)
        assertNull(watch.snapshot().carPlayAppearedAtMs)
    }

    private fun isCarPlay(packageName: String) {
        watch.start()
        appears(controller(packageName, PlaybackState.STATE_PLAYING))
        assertEquals(SessionSnapshot(true, true, 5_000, carPlayPlaying = true, otherPlaying = false), watch.snapshot())
    }

    @Test fun theReleaseBuildOfDiPlayIsCarPlay() = isCarPlay(RELEASE)

    @Test fun theDebugBuildOfDiPlayIsCarPlay() = isCarPlay(DEBUG)

    @Test fun theAutomotiveBuildOfDiPlayIsCarPlay() = isCarPlay(AUTOMOTIVE)

    @Test fun aSimilarNameIsAnotherApp() {
        watch.start()
        appears(controller("$RELEASE.other", PlaybackState.STATE_PLAYING))
        assertFalse(watch.snapshot().carPlayPresent)
        assertTrue(watch.snapshot().otherPlaying)
    }

    @Test fun twoBuildsTogetherAreBothCarPlay() {
        watch.start()
        appears(controller(RELEASE, PlaybackState.STATE_PAUSED))
        now = 9_000
        appears(controller(DEBUG, PlaybackState.STATE_PLAYING))
        assertEquals(
            "the second one appeared at 9 seconds",
            SessionSnapshot(true, true, 9_000, carPlayPlaying = true, otherPlaying = false), watch.snapshot(),
        )
    }

    /** Asking a session costs a call into another process, so each one is asked only once, when it appears. */
    @Test fun aChangeUsesTheStateThatAndroidHandsOver() {
        watch.start()
        val diPlay = controller(RELEASE, PlaybackState.STATE_PAUSED)
        val other = controller("com.example.music", PlaybackState.STATE_PAUSED)
        appears(diPlay)
        appears(other)
        events.clear()
        shadowOf(other).setPlaybackState(playback(PlaybackState.STATE_PLAYING)) // nobody is told, so nobody may see it
        shadowOf(diPlay).executeOnPlaybackStateChanged(playback(PlaybackState.STATE_PLAYING))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(watch.snapshot().carPlayPlaying)
        assertFalse(watch.snapshot().otherPlaying)
        // A song position comes every few seconds. It is no news.
        shadowOf(diPlay).executeOnPlaybackStateChanged(playback(PlaybackState.STATE_PLAYING))
        appears(controller("com.example.third", null))
        assertFalse("a session that was there is not asked again", watch.snapshot().otherPlaying)
        assertEquals(1, events.size)
    }

    @Test fun onlyPlayingCountsAsPlaying() {
        watch.start()
        val other = controller("com.example.music", null)
        appears(other)
        listOf(PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING, PlaybackState.STATE_STOPPED).forEach {
            other.becomes(it)
            assertFalse(watch.snapshot().otherPlaying)
        }
        other.becomes(PlaybackState.STATE_PLAYING)
        assertTrue(watch.snapshot().otherPlaying)
        assertFalse(watch.snapshot().carPlayPresent)
    }

    @Test fun theRadiosOwnSessionIsNeverCounted() {
        watch.start()
        appears(controller(context.packageName, PlaybackState.STATE_PLAYING))
        assertEquals(SessionSnapshot(access = true), watch.snapshot())
    }

    @Test fun missingAccessIsNoError() {
        SessionsWithAccess.granted = false
        watch.start()
        assertEquals(SessionSnapshot(access = false), watch.snapshot())
        watch.stop()
    }

    @Test fun accessTakenAwayAndGivenBackIsNoticed() {
        watch.start()
        assertTrue(watch.snapshot().access)
        SessionsWithAccess.granted = false
        changeAccess("")
        assertFalse(watch.snapshot().access)
        SessionsWithAccess.granted = true
        changeAccess(SessionAccessService.component(context).flattenToString())
        assertTrue(watch.snapshot().access)
    }

    private fun changeAccess(value: String) {
        val key = AndroidSessionWatch.LISTENERS
        Settings.Secure.putString(context.contentResolver, key, value)
        context.contentResolver.notifyChange(Settings.Secure.getUriFor(key), null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun nothingIsReportedAfterStop() {
        watch.start()
        watch.stop()
        events.clear()
        appears(controller("com.example.music", PlaybackState.STATE_PLAYING))
        assertTrue(events.isEmpty())
    }
}
```

Create `app/src/test/kotlin/app/quranradio/audio/SessionAccessServiceTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SessionAccessServiceTest {
    private val context = testContext()

    @Test fun itAsksToBeDisconnectedAndReadsNothing() {
        val service = Robolectric.setupService(SessionAccessService::class.java)
        service.onListenerConnected()
        assertEquals(1, shadowOf(service).unbindRequestCount)
        // Android passes real notifications here. The service must not even look at them.
        service.onNotificationPosted(null)
        service.onNotificationRemoved(null)
    }

    @Test fun grantedFollowsAndroidsList() {
        assertFalse(SessionAccessService.granted(context))
        Settings.Secure.putString(
            context.contentResolver, "enabled_notification_listeners",
            SessionAccessService.component(context).flattenToString(),
        )
        assertTrue(SessionAccessService.granted(context))
    }

    @Test fun theNameMatchesTheAdbCommand() =
        assertEquals(
            ComponentName("app.quranradio", "app.quranradio.audio.SessionAccessService"),
            SessionAccessService.component(context),
        )
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.audio.Session*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'AndroidSessionWatch'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/audio/SessionAccessService.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

/** Exists only so that Android can grant notification access. It reads nothing. */
class SessionAccessService : NotificationListenerService() {
    override fun onListenerConnected() = requestUnbind()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    companion object {
        fun component(context: Context) = ComponentName(context, SessionAccessService::class.java)

        fun granted(context: Context): Boolean =
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    }
}
```

Create `app/src/main/kotlin/app/quranradio/audio/SessionWatch.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import android.content.Context
import android.database.ContentObserver
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.provider.Settings
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.SessionSnapshot

interface SessionWatch {
    fun start()
    fun stop()
    fun snapshot(): SessionSnapshot
    fun pauseCarPlay()
}

/** Reads two facts of each media session: its app, and whether it is playing. Nothing else. */
class AndroidSessionWatch(
    private val context: Context,
    private val handler: Handler,
    private val elapsedMs: () -> Long,
    private val emit: (RadioEvent) -> Unit,
) : SessionWatch {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val component = SessionAccessService.component(context)
    private var sessions = emptyList<Session>()
    private var last = SessionSnapshot()
    private var carPlayApps = emptySet<String>()

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    /** One session and its last value. It is asked once, and after that Android hands over every change. */
    private inner class Session(val controller: MediaController) : MediaController.Callback() {
        val isCarPlay = controller.packageName in DIPLAY
        var playing = false
            private set

        fun follow() {
            controller.registerCallback(this, handler)
            playing = isPlaying(controller.playbackState)
        }

        fun leave() = controller.unregisterCallback(this)

        /** Comes for each new song position too, and that is no news. */
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (isPlaying(state) == playing) return
            playing = !playing
            report()
        }
    }

    /** Notification access can be granted or taken away while the radio plays. */
    private val accessChanged = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = connect()
    }

    override fun start() {
        last = SessionSnapshot()
        val uri = Settings.Secure.getUriFor(LISTENERS)
        context.contentResolver.registerContentObserver(uri, false, accessChanged)
        connect(first = true)
    }

    override fun stop() {
        context.contentResolver.unregisterContentObserver(accessChanged)
        disconnect()
    }

    override fun snapshot(): SessionSnapshot = last

    override fun pauseCarPlay() {
        sessions.filter { it.isCarPlay }.forEach { it.controller.transportControls.pause() }
    }

    private fun connect(first: Boolean = false) {
        disconnect()
        try {
            val active = manager.getActiveSessions(component)
            manager.addOnActiveSessionsChangedListener(sessionsChanged, component, handler)
            follow(active, first = first || !last.access)
        } catch (_: SecurityException) { // notification access is missing
            update(SessionSnapshot(access = false))
        }
    }

    private fun disconnect() {
        manager.removeOnActiveSessionsChangedListener(sessionsChanged)
        sessions.forEach { it.leave() }
        sessions = emptyList()
    }

    /** `first` marks sessions that were there before the watch: they did not just appear. */
    private fun follow(active: List<MediaController>, first: Boolean = false) {
        val before = sessions.associateBy { it.controller.sessionToken }
        sessions = active.filter { it.packageName != context.packageName }
            .map { before[it.sessionToken] ?: Session(it).also(Session::follow) }
        (before.values - sessions.toSet()).forEach { it.leave() }
        report(first)
    }

    private fun report(first: Boolean = false) {
        val (carPlay, others) = sessions.partition { it.isCarPlay }
        val apps = carPlay.map { it.controller.packageName }.toSet()
        val appearedAt = when {
            apps.isEmpty() || first -> null
            carPlayApps.containsAll(apps) -> last.carPlayAppearedAtMs
            else -> elapsedMs()
        }
        carPlayApps = apps
        update(
            SessionSnapshot(
                access = true,
                carPlayPresent = carPlay.isNotEmpty(),
                carPlayAppearedAtMs = appearedAt,
                carPlayPlaying = carPlay.any { it.playing },
                otherPlaying = others.any { it.playing },
            )
        )
    }

    private fun isPlaying(state: PlaybackState?) = state?.state == PlaybackState.STATE_PLAYING

    private fun update(new: SessionSnapshot) {
        if (new == last) return
        last = new
        emit(RadioEvent.SessionsChanged(new))
    }

    companion object {
        /** The three builds of DiPlay: release, debug and automotive. Each of them is CarPlay. */
        val DIPLAY = setOf("com.shihab.diplay", "com.shihab.diplay.hudtest", "com.shilapi.xcertplay")
        const val LISTENERS = "enabled_notification_listeners"
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.audio.Session*"
```

Expected: `BUILD SUCCESSFUL`, 16 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/audio/SessionWatchTest.kt \
  app/src/test/kotlin/app/quranradio/audio/SessionAccessServiceTest.kt \
  app/src/main/kotlin/app/quranradio/audio/SessionAccessService.kt \
  app/src/main/kotlin/app/quranradio/audio/SessionWatch.kt
git commit -m "Watch the media sessions of other apps"
```

### Task 7: Network and timers

`AndroidNetworkWatch.start()` reports the present state before it returns.
That matters: a driver's tap must not be treated as a start without internet.
The same callback also tells of each new Wi-Fi, so that the check for updates in Task 34 needs no second one.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/radio/NetworkWatch.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/RadioTimers.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/NetworkWatchTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/HandlerTimersTest.kt`

**Interfaces:**

- Consumes: `RadioEvent` and `Timer` from Task 2.
- Produces:

```kotlin
interface NetworkWatch { fun start(); fun stop() }
class AndroidNetworkWatch(connectivity: ConnectivityManager, handler: Handler, onWifi: (Network) -> Unit, emit: (RadioEvent) -> Unit) : NetworkWatch
interface RadioTimers { fun start(timer: Timer, delayMs: Long); fun cancel(timer: Timer) }
class HandlerTimers(handler: Handler, emit: (RadioEvent) -> Unit) : RadioTimers
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/radio/NetworkWatchTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class NetworkWatchTest {
    private val connectivity = testContext().getSystemService(ConnectivityManager::class.java)
    private val events = mutableListOf<RadioEvent>()
    private val wifis = mutableListOf<Network>()
    private val watch = AndroidNetworkWatch(connectivity, Handler(Looper.getMainLooper()), { wifis += it }) { events += it }
    private val other: Network = ShadowNetwork.newInstance(77)

    private fun callback() = shadowOf(connectivity).networkCallbacks.single()

    @Test fun thePresentNetworkIsReportedAtOnceAndOnlyOnce() {
        watch.start()
        assertEquals(listOf<RadioEvent>(RadioEvent.NetworkAvailable), events)
        callback().onAvailable(connectivity.activeNetwork!!) // Android repeats it after the registration
        assertEquals(1, events.size)
    }

    @Test fun noNetworkIsReportedAtOnce() {
        shadowOf(connectivity).setDefaultNetworkActive(false)
        shadowOf(connectivity).setActiveNetworkInfo(null)
        watch.start()
        assertEquals(listOf<RadioEvent>(RadioEvent.NetworkLost), events)
    }

    @Test fun aChangedNetworkIsReportedAndTheOldOnesEndIsNot() {
        watch.start()
        val old = connectivity.activeNetwork!!
        events.clear()
        callback().onAvailable(other)
        callback().onLost(old)
        assertEquals(listOf<RadioEvent>(RadioEvent.NetworkAvailable), events)
        callback().onLost(other)
        assertEquals(RadioEvent.NetworkLost, events.last())
    }

    @Test fun stopEndsTheCallback() {
        watch.start()
        watch.stop()
        assertTrue(shadowOf(connectivity).networkCallbacks.isEmpty())
    }

    private fun can(transport: Int, validated: Boolean) = ShadowNetworkCapabilities.newInstance().also {
        shadowOf(it).addTransportType(transport)
        if (validated) shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    @Test fun eachWifiIsToldAndMobileDataIsNot() {
        watch.start()
        val wifi = connectivity.activeNetwork!!
        callback().onCapabilitiesChanged(wifi, can(NetworkCapabilities.TRANSPORT_CELLULAR, validated = true))
        assertTrue(wifis.isEmpty())
        repeat(3) { callback().onCapabilitiesChanged(wifi, can(NetworkCapabilities.TRANSPORT_WIFI, validated = false)) }
        assertEquals(listOf(wifi), wifis)
        repeat(3) { callback().onCapabilitiesChanged(wifi, can(NetworkCapabilities.TRANSPORT_WIFI, validated = true)) }
        assertEquals("once more with internet", listOf(wifi, wifi), wifis)
        callback().onLost(wifi)
        callback().onAvailable(other)
        callback().onCapabilitiesChanged(other, can(NetworkCapabilities.TRANSPORT_WIFI, validated = true))
        assertEquals(listOf(wifi, wifi, other), wifis)
        assertTrue("the radio hears nothing of it", events.none { it.toString().contains("ifi") })
    }
}
```

Create `app/src/test/kotlin/app/quranradio/radio/HandlerTimersTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.os.Handler
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class HandlerTimersTest {
    private val events = mutableListOf<RadioEvent>()
    private val timers = HandlerTimers(Handler(Looper.getMainLooper())) { events += it }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun fired(vararg timer: Timer) = timer.map(RadioEvent::TimerFired)

    @Test fun firesOnceInTime() {
        timers.start(Timer.QUIET, 5_000)
        pass(4_999)
        assertTrue(events.isEmpty())
        pass(1)
        pass(60_000)
        assertEquals(fired(Timer.QUIET), events)
    }

    @Test fun startingAgainReplacesTheRunningOne() {
        timers.start(Timer.QUIET, 5_000)
        pass(4_000)
        timers.start(Timer.QUIET, 5_000)
        pass(4_999)
        assertTrue(events.isEmpty())
        pass(1)
        assertEquals(fired(Timer.QUIET), events)
    }

    @Test fun aCancelledTimerNeverFiresAndOthersGoOn() {
        timers.start(Timer.STALL, 1_000)
        timers.start(Timer.STEADY, 1_000)
        timers.cancel(Timer.STALL)
        pass(5_000)
        assertEquals(fired(Timer.STEADY), events)
    }

    @Test fun timersThatEndTogetherFireInTheOrderTheyStarted() {
        timers.start(Timer.GUIDANCE_LIMIT, 30_000)
        timers.start(Timer.MUTE_LIMIT, 30_000)
        pass(30_000)
        assertEquals(fired(Timer.GUIDANCE_LIMIT, Timer.MUTE_LIMIT), events)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.NetworkWatchTest" --tests "app.quranradio.radio.HandlerTimersTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'AndroidNetworkWatch'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/radio/NetworkWatch.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler

interface NetworkWatch {
    fun start() // reports the present state at once
    fun stop()
}

/** Follows the default network. Android's "validated" flag is not used: the car has no Google services. */
class AndroidNetworkWatch(
    private val connectivity: ConnectivityManager,
    private val handler: Handler,
    private val onWifi: (Network) -> Unit,
    private val emit: (RadioEvent) -> Unit,
) : NetworkWatch {
    private var current: Network? = null
    private var wifi: Pair<Network, Boolean>? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (network == current) return
            current = network
            emit(RadioEvent.NetworkAvailable)
        }

        override fun onLost(network: Network) {
            if (network != current) return
            current = null
            wifi = null
            emit(RadioEvent.NetworkLost)
        }

        /** Told for each new Wi-Fi, and once more if Android then finds internet behind it. */
        override fun onCapabilitiesChanged(network: Network, can: NetworkCapabilities) {
            val now = (network to can.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                .takeIf { can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }
            if (now == wifi) return
            val better = now != null && (now.first != wifi?.first || now.second)
            wifi = now
            if (better) onWifi(network)
        }
    }

    override fun start() {
        current = connectivity.activeNetwork
        emit(if (current == null) RadioEvent.NetworkLost else RadioEvent.NetworkAvailable)
        connectivity.registerDefaultNetworkCallback(callback, handler)
    }

    override fun stop() {
        connectivity.unregisterNetworkCallback(callback)
        wifi = null
    }
}
```

Create `app/src/main/kotlin/app/quranradio/radio/RadioTimers.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.os.Handler

interface RadioTimers {
    fun start(timer: Timer, delayMs: Long) // replaces a running one
    fun cancel(timer: Timer)
}

/** Runs on the main thread, so a cancelled or replaced timer can never fire. */
class HandlerTimers(
    private val handler: Handler,
    private val emit: (RadioEvent) -> Unit,
) : RadioTimers {
    private val fire = Timer.entries.associateWith { Runnable { emit(RadioEvent.TimerFired(it)) } }

    override fun start(timer: Timer, delayMs: Long) {
        cancel(timer)
        handler.postDelayed(fire.getValue(timer), delayMs)
    }

    override fun cancel(timer: Timer) = handler.removeCallbacks(fire.getValue(timer))
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.NetworkWatchTest" --tests "app.quranradio.radio.HandlerTimersTest"
```

Expected: `BUILD SUCCESSFUL`, 9 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/radio/NetworkWatchTest.kt \
  app/src/test/kotlin/app/quranradio/radio/HandlerTimersTest.kt \
  app/src/main/kotlin/app/quranradio/radio/NetworkWatch.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioTimers.kt
git commit -m "Follow the network and run the timers"
```

### Task 8: Steady volume

`SteadyVolume` is pure maths.
`SteadyVolumeProcessor` puts it into Media3.
The knee is centred on the threshold, which is the form that gives the spec's make-up gains of 11.0 and 1.1 dB.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/audio/SteadyVolume.kt`
- Create: `app/src/main/kotlin/app/quranradio/audio/SteadyVolumeProcessor.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/SteadyVolumeTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/audio/SteadyVolumeProcessorTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
class SteadyVolume(sampleRate: Int, channels: Int) { fun process(frame: FloatArray) }
class SteadyVolumeProcessor(enabled: () -> Boolean) : BaseAudioProcessor()
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/audio/SteadyVolumeTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyVolumeTest {
    private val rate = 44_100

    /** Runs a stereo tone for some seconds and returns every output frame. */
    private fun tone(volume: SteadyVolume, rmsDb: Double, seconds: Int, left: Double = 1.0): List<FloatArray> {
        val peak = fromDb(rmsDb) * sqrt(2.0)
        return List(rate * seconds) { i ->
            val value = peak * sin(2 * PI * 440 * i / rate)
            floatArrayOf((value * left).toFloat(), value.toFloat()).also(volume::process)
        }
    }

    private fun rmsDb(frames: List<FloatArray>) =
        toDb(sqrt(frames.takeLast(rate).sumOf { it[1].toDouble() * it[1] } / rate))

    @Test fun quietIsRaisedAndLoudIsLowered() {
        val quiet = rmsDb(tone(SteadyVolume(rate, 2), -38.0, 12))
        val loud = rmsDb(tone(SteadyVolume(rate, 2), -5.0, 12))
        assertTrue("quiet came out at $quiet dB", quiet > -38.0 + 15)
        assertTrue("loud came out at $loud dB", loud < -5.0 - 2)
        assertTrue("33 dB apart became ${loud - quiet} dB", loud - quiet < 8)
    }

    @Test fun silenceStaysSilentAndDoesNotRaiseTheGain() {
        val volume = SteadyVolume(rate, 2)
        assertTrue(List(rate) { FloatArray(2).also(volume::process) }.all { it[0] == 0f && it[1] == 0f })
        // Below -48 dB the slow gain stays where it was, so only the two make-up gains remain.
        assertEquals(-60 + 12.1, rmsDb(tone(volume, -60.0, 10)), 0.2)
    }

    @Test fun nothingExceedsFullScale() {
        val volume = SteadyVolume(rate, 2)
        tone(volume, -40.0, 8)
        assertTrue(tone(volume, -3.1, 2).all { frame -> frame.all { abs(it) <= 1f } })
    }

    @Test fun allChannelsGetTheSameGain() {
        val frames = tone(SteadyVolume(rate, 2), -30.0, 3, left = 0.5)
        assertTrue(frames.all { abs(it[0] - it[1] * 0.5f) < 1e-6 })
    }

    @Test fun makeUpGainIsSixTenthsOfTheReductionAtFullScale() {
        val compressor = Dynamics(rate, -22.0, 10.0, 6.0, 0.005, 0.200, 11.0)
        val limiter = Dynamics(rate, -2.0, 0.0, 20.0, 0.002, 0.050, 1.1)
        assertEquals(11.0, compressor.reductionAt(0.0) * 0.6, 0.05)
        assertEquals(1.1, limiter.reductionAt(0.0) * 0.6, 0.05)
        assertEquals(0.0, compressor.reductionAt(-27.0), 1e-9)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/audio/SteadyVolumeProcessorTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyVolumeProcessorTest {
    private var enabled = false
    private val processor = SteadyVolumeProcessor { enabled }
    private val input = ShortArray(8_820) { if (it / 100 % 2 == 0) 3_000 else -3_000 }

    private fun run(): ShortArray {
        val buffer = ByteBuffer.allocateDirect(input.size * 2).order(ByteOrder.nativeOrder())
        buffer.asShortBuffer().put(input)
        processor.queueInput(buffer)
        assertFalse(buffer.hasRemaining())
        val output = processor.output
        return ShortArray(output.remaining() / 2).also { output.asShortBuffer().get(it) }
    }

    private fun configure(encoding: Int) {
        processor.configure(AudioFormat(44_100, 2, encoding))
        processor.flush(StreamMetadata.DEFAULT)
    }

    @Test fun offPassesTheSoundThroughUnchanged() {
        configure(C.ENCODING_PCM_16BIT)
        assertArrayEquals(input, run())
    }

    @Test fun theSwitchWorksWhilePlaying() {
        configure(C.ENCODING_PCM_16BIT)
        run()
        enabled = true
        assertFalse(input.contentEquals(run()))
        assertTrue(processor.isActive)
        enabled = false
        assertArrayEquals(input, run())
    }

    @Test fun otherEncodingsAreRefused() {
        assertThrows(UnhandledAudioFormatException::class.java) { configure(C.ENCODING_PCM_FLOAT) }
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.audio.SteadyVolume*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'SteadyVolume'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/audio/SteadyVolume.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Evens out loud and quiet programmes. All channels get the same gain. Samples run from -1 to 1. */
class SteadyVolume(sampleRate: Int, private val channels: Int) {
    private val blockFrames = sampleRate / 10
    private val slide = 1 - exp(-1.0 / (0.08 * sampleRate))
    private val compressor = Dynamics(sampleRate, -22.0, 10.0, 6.0, 0.005, 0.200, 11.0)
    private val limiter = Dynamics(sampleRate, -2.0, 0.0, 20.0, 0.002, 0.050, 1.1)

    private var blockPower = 0.0
    private var blockCount = 0
    private var slowGainDb = 0.0
    private var slowTarget = 1.0
    private var slowGain = 1.0

    /** Changes one frame, one sample for each channel, in place. */
    fun process(frame: FloatArray) {
        var peak = 0.0
        for (i in 0 until channels) {
            val sample = frame[i].toDouble()
            blockPower += sample * sample
            peak = max(peak, abs(sample))
        }
        if (++blockCount == blockFrames) endBlock()
        slowGain += (slowTarget - slowGain) * slide
        val compressed = slowGain * compressor.gainFor(peak * slowGain)
        val gain = compressed * limiter.gainFor(peak * compressed)
        for (i in 0 until channels) frame[i] = (frame[i] * gain).coerceIn(-1.0, 1.0).toFloat()
    }

    private fun endBlock() {
        val levelDb = toDb((blockPower / (blockCount * channels)).pow(0.5))
        blockPower = 0.0
        blockCount = 0
        if (levelDb < SILENCE_DB) return
        val wanted = (TARGET_DB - levelDb).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        val change = wanted - slowGainDb
        if (abs(change) < DEAD_BAND_DB) return
        slowGainDb += change * if (change < 0) 0.30 else 0.08
        slowTarget = fromDb(slowGainDb)
    }

    private companion object {
        const val TARGET_DB = -22.0
        const val MIN_GAIN_DB = -14.0
        const val MAX_GAIN_DB = 18.0
        const val SILENCE_DB = -48.0
        const val DEAD_BAND_DB = 0.8
    }
}

/** A compressor with a soft knee and a fixed make-up gain. With a high ratio it is a limiter. */
internal class Dynamics(
    sampleRate: Int,
    private val thresholdDb: Double,
    private val kneeDb: Double,
    ratio: Double,
    attackSeconds: Double,
    releaseSeconds: Double,
    makeUpDb: Double,
) {
    private val slope = 1 - 1 / ratio
    private val attack = 1 - exp(-1.0 / (attackSeconds * sampleRate))
    private val release = 1 - exp(-1.0 / (releaseSeconds * sampleRate))
    private val makeUp = fromDb(makeUpDb)
    private var reductionDb = 0.0

    /** The gain for a sample with this peak level. */
    fun gainFor(peak: Double): Double {
        val wanted = reductionAt(toDb(peak))
        reductionDb += (wanted - reductionDb) * if (wanted > reductionDb) attack else release
        return makeUp * fromDb(-reductionDb)
    }

    fun reductionAt(levelDb: Double): Double {
        val over = levelDb - thresholdDb
        return when {
            over <= -kneeDb / 2 -> 0.0
            over < kneeDb / 2 -> slope * (over + kneeDb / 2).pow(2) / (2 * kneeDb)
            else -> slope * over
        }
    }
}

internal fun toDb(value: Double): Double = 20 * log10(max(value, 1e-9))

internal fun fromDb(db: Double): Double = 10.0.pow(db / 20)
```

Create `app/src/main/kotlin/app/quranradio/audio/SteadyVolumeProcessor.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Puts [SteadyVolume] into Media3's sound path. The switch works while the radio plays. */
@OptIn(UnstableApi::class)
class SteadyVolumeProcessor(private val enabled: () -> Boolean) : BaseAudioProcessor() {
    private var volume: SteadyVolume? = null
    private var frame = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: StreamMetadata) = start()

    override fun onReset() {
        volume = null
    }

    private fun start() {
        val format = inputAudioFormat
        if (format == AudioFormat.NOT_SET) return
        volume = SteadyVolume(format.sampleRate, format.channelCount)
        frame = FloatArray(format.channelCount)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val steady = volume
        if (steady == null || !enabled()) {
            output.put(inputBuffer)
        } else {
            while (inputBuffer.remaining() >= frame.size * 2) {
                for (i in frame.indices) frame[i] = inputBuffer.short / 32768f
                steady.process(frame)
                for (sample in frame) {
                    output.putShort((sample * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        output.flip()
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.audio.SteadyVolume*"
```

Expected: `BUILD SUCCESSFUL`, 8 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/audio/SteadyVolumeTest.kt \
  app/src/test/kotlin/app/quranradio/audio/SteadyVolumeProcessorTest.kt \
  app/src/main/kotlin/app/quranradio/audio/SteadyVolume.kt \
  app/src/main/kotlin/app/quranradio/audio/SteadyVolumeProcessor.kt
git commit -m "Even out loud and quiet programmes"
```

### Task 9: Player

The player exists only while it is connected, so its wake locks end with it.
When it falls behind the live window it jumps to live by itself and the machine hears nothing.
It keeps 15 to 30 s of sound in memory and never opens a video track.
No test calls `prepare()`, so no test reaches the live streams.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/radio/StreamPlayer.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/Media3StreamPlayer.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/Media3StreamPlayerTest.kt`

**Interfaces:**

- Consumes: `StreamSource`, `RadioEvent` from Task 2 and `SteadyVolumeProcessor` from Task 8.
- Produces:

```kotlin
interface StreamPlayer { fun connect(source: StreamSource); fun setMuted(muted: Boolean); fun disconnect() }
class Media3StreamPlayer(context: Context, steadyVolume: () -> Boolean, addBytes: (Long) -> Unit, emit: (RadioEvent) -> Unit) : StreamPlayer
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/radio/Media3StreamPlayerTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** No test calls prepare(), so nothing here reaches the live streams. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class Media3StreamPlayerTest {
    private var bytes = 0L
    private val events = mutableListOf<RadioEvent>()
    private val player = Media3StreamPlayer(testContext(), { true }, { bytes += it }, { events += it })

    @Test fun thePictureIsOffAndTheSoundIsSpeech() {
        val media3 = player.build()
        assertTrue(C.TRACK_TYPE_VIDEO in media3.trackSelectionParameters.disabledTrackTypes)
        assertEquals(C.USAGE_MEDIA, media3.audioAttributes.usage)
        assertEquals(C.AUDIO_CONTENT_TYPE_SPEECH, media3.audioAttributes.contentType)
        media3.release()
    }

    @Test fun onlyTheOfficialStreamIsHls() {
        val official = player.mediaItem(StreamSource.OFFICIAL).localConfiguration!!
        val relay = player.mediaItem(StreamSource.RELAY).localConfiguration!!
        assertEquals(MimeTypes.APPLICATION_M3U8, official.mimeType)
        assertEquals(StreamSource.OFFICIAL.url, official.uri.toString())
        assertNull(relay.mimeType)
        assertEquals("https://stream.radiojar.com/8s5u5tpdtwzuv", relay.uri.toString())
    }

    @Test fun onlyBytesFromTheNetworkAreCounted() {
        val counter = ByteCounter { bytes += it }
        val source = DefaultHttpDataSource.Factory().createDataSource()
        val spec = DataSpec(android.net.Uri.EMPTY)
        counter.onBytesTransferred(source, spec, true, 1_000)
        counter.onBytesTransferred(source, spec, false, 500)
        assertEquals(1_000, bytes)
    }

    @Test fun mutingAndClosingWithoutAConnectionDoNothing() {
        player.setMuted(true)
        player.disconnect()
        assertTrue(events.isEmpty())
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.Media3StreamPlayerTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'Media3StreamPlayer'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/radio/StreamPlayer.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

interface StreamPlayer {
    fun connect(source: StreamSource) // replaces any connection, starts unmuted
    fun setMuted(muted: Boolean)
    fun disconnect()
}
```

Create `app/src/main/kotlin/app/quranradio/radio/Media3StreamPlayer.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.quranradio.audio.SteadyVolumeProcessor

/** Plays one address with Media3. The player exists only while it is connected. */
@OptIn(UnstableApi::class)
class Media3StreamPlayer(
    private val context: Context,
    private val steadyVolume: () -> Boolean,
    private val addBytes: (Long) -> Unit,
    private val emit: (RadioEvent) -> Unit,
) : StreamPlayer {
    private var player: ExoPlayer? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) emit(RadioEvent.PlayerReady)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_BUFFERING) emit(RadioEvent.PlayerBuffering)
            if (state == Player.STATE_ENDED) emit(RadioEvent.PlayerFailed("the stream ended"))
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                jumpToLive()
            } else {
                emit(RadioEvent.PlayerFailed(error.errorCodeName)) // the name only: a message can hold an address
            }
        }
    }

    override fun connect(source: StreamSource) {
        val player = player ?: build().also { this.player = it }
        player.volume = 1f
        player.setMediaItem(mediaItem(source))
        player.prepare()
        player.play()
    }

    override fun setMuted(muted: Boolean) {
        player?.volume = if (muted) 0f else 1f
    }

    override fun disconnect() {
        player?.removeListener(listener)
        player?.release()
        player = null
    }

    private fun jumpToLive() {
        player?.seekToDefaultPosition()
        player?.prepare()
    }

    internal fun mediaItem(source: StreamSource): MediaItem = MediaItem.Builder()
        .setUri(source.url)
        .setMimeType(if (source == StreamSource.OFFICIAL) MimeTypes.APPLICATION_M3U8 else null)
        .build()

    internal fun build(): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false) // the processor works on 16-bit sound
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .setAudioProcessors(arrayOf(SteadyVolumeProcessor(steadyVolume)))
                .build()
        }
        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpSource()))
            .setLoadControl(loadControl())
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                // The state machine handles audio focus, so Media3 must not.
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build(),
                    false,
                )
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
                addListener(listener)
            }
    }

    /** Media3 keeps 50 s by default. Live sound needs less, and every second of it costs memory and data. */
    private fun loadControl() = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            MIN_BUFFER_MS, MAX_BUFFER_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        )
        .build()

    private fun httpSource() = DefaultHttpDataSource.Factory()
        .setUserAgent(USER_AGENT)
        .setAllowCrossProtocolRedirects(true) // the relay goes from HTTPS to HTTP
        .setTransferListener(ByteCounter(addBytes))

    companion object {
        const val USER_AGENT = "QuranRadio/1.0"
        const val MIN_BUFFER_MS = 15_000
        const val MAX_BUFFER_MS = 30_000
    }
}

/** Counts what arrives from the network. Called on Media3's loading threads. */
@OptIn(UnstableApi::class)
internal class ByteCounter(private val addBytes: (Long) -> Unit) : TransferListener {
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) addBytes(bytesTransferred.toLong())
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.Media3StreamPlayerTest"
```

Expected: `BUILD SUCCESSFUL`, 4 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/radio/Media3StreamPlayerTest.kt \
  app/src/main/kotlin/app/quranradio/radio/StreamPlayer.kt \
  app/src/main/kotlin/app/quranradio/radio/Media3StreamPlayer.kt
git commit -m "Play one stream with Media3"
```

### Task 10: Controller

Runs the machine, carries out its actions in order, and publishes one state after each event.
Everything runs on the main thread, and the disk on others.
"Wanted" is on the disk before the first sound, so a crash never leaves a radio that Android would not bring back.
A Stop that comes while it is still being written wins.

Each look at the sound that finds something new writes one line, so that the car checks can be read from the log.
The same answer again writes nothing.

```text
Sound: mode 0, music true, call or assistant false, guidance false, CarPlay present, not playing, other app playing false
```

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/radio/RadioStore.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/RadioController.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/RadioStoreTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/radio/RadioControllerTest.kt`

**Interfaces:**

- Consumes: `RadioMachine` (Task 3), `EventLog` (4), `FocusGate`, `CarSound`, `VoiceWatch` (5), `SessionWatch` (6), `NetworkWatch`, `RadioTimers` (7), `StreamPlayer` (9), saved values (4).
- Produces:

```kotlin
class RadioStore(file: DataStore<Preferences>, bootCount: () -> Int?) {
    suspend fun load()
    suspend fun saveStart(); suspend fun saveStop(); suspend fun saveEnd(); fun wantedInThisBoot(): Boolean
    suspend fun saveBootHandled(); fun bootHandled(): Boolean
    companion object { fun bootCount(resolver: ContentResolver): Int? }
}
class RadioController(
    player: StreamPlayer,
    focus: FocusGate,
    sessions: SessionWatch,
    voices: VoiceWatch,
    network: NetworkWatch,
    timers: RadioTimers,
    sound: CarSound,
    store: RadioStore,
    log: EventLog,
    elapsedMs: () -> Long,
    resumeAfterCarPlay: () -> Boolean,
    scope: CoroutineScope,
) {
    val state: StateFlow<RadioState>
    var endService: () -> Unit
    suspend fun play(kind: StartKind)
    fun stop()
    fun dispatch(event: RadioEvent)
}
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/radio/RadioStoreTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RadioStoreTest {
    private var boot: Int? = 7
    private val values = MemoryValues()

    /** A new store on the same file, as after a restart of the process. */
    private fun store() = RadioStore(values) { boot }.also { onMain { it.load() } }

    @Test fun wantedIsKeptForThisBootOnly() {
        assertFalse(store().wantedInThisBoot())
        store().let { onMain { it.saveStart() } }
        assertTrue(store().wantedInThisBoot())
        boot = 8
        assertFalse(store().wantedInThisBoot())
    }

    @Test fun anEndIsKeptAndTheBootStaysHandled() {
        store().let { onMain { it.saveStart() } }
        store().let { onMain { it.saveEnd() } }
        assertFalse(store().wantedInThisBoot())
        assertTrue(store().bootHandled())
    }

    @Test fun aBootIsHandledOnce() {
        assertFalse(store().bootHandled())
        store().let { onMain { it.saveBootHandled() } }
        assertTrue(store().bootHandled())
        assertFalse(store().wantedInThisBoot())
        boot = 8
        assertFalse(store().bootHandled())
    }

    @Test fun withoutABootCountOnlyThisProcessCounts() {
        boot = null
        val first = store()
        onMain { first.saveStart() }
        assertFalse(first.wantedInThisBoot())
        assertTrue(first.bootHandled())
        assertFalse(store().bootHandled())
    }

    @Test fun aSaveReturnsOnlyWhenItIsOnTheDisk() {
        val store = store()
        values.writable = CompletableDeferred()
        val saving = mainScope.launch { store.saveStart() }
        assertFalse(saving.isCompleted)
        assertTrue("a second trigger must see it already", store.bootHandled())
        values.writable.complete(Unit)
        onMain { saving.join() }
        assertTrue(store().bootHandled())
    }
}
```

Create `app/src/test/kotlin/app/quranradio/radio/RadioControllerTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Application
import android.media.AudioManager
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.audio.CarSound
import app.quranradio.audio.FocusGate
import app.quranradio.audio.SessionWatch
import app.quranradio.audio.VoiceWatch
import app.quranradio.mainScope
import app.quranradio.onMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RadioControllerTest {
    private val calls = mutableListOf<String>()
    private var online = true
    private var sessions = FakeRadio.access()
    private val log = FakeLog()
    private val values = MemoryValues()
    private val store = RadioStore(values) { 7 }
    private lateinit var controller: RadioController

    private val sound = object : CarSound {
        override var musicActive = false
        override var mode = AudioManager.MODE_NORMAL
        override fun sendPauseKey() { calls += "pause key" }
    }

    init {
        controller = RadioController(
            player = object : StreamPlayer {
                override fun connect(source: StreamSource) { calls += "connect $source" }
                override fun setMuted(muted: Boolean) { calls += "muted $muted" }
                override fun disconnect() { calls += "disconnect" }
            },
            focus = object : FocusGate {
                override fun request() = FocusAnswer.GRANTED.also { calls += "focus" }
                override fun abandon() { calls += "abandon" }
            },
            sessions = object : SessionWatch {
                override fun start() { calls += "sessions on" }
                override fun stop() { calls += "sessions off" }
                override fun snapshot() = sessions
                override fun pauseCarPlay() { calls += "pause CarPlay" }
            },
            voices = object : VoiceWatch {
                override fun start() { calls += "voices on" }
                override fun stop() { calls += "voices off" }
                override fun snapshot() = VoiceSnapshot()
            },
            network = object : NetworkWatch {
                override fun start() {
                    calls += "network on"
                    controller.dispatch(if (online) RadioEvent.NetworkAvailable else RadioEvent.NetworkLost)
                }
                override fun stop() { calls += "network off" }
            },
            timers = object : RadioTimers {
                override fun start(timer: Timer, delayMs: Long) = Unit
                override fun cancel(timer: Timer) = Unit
            },
            sound = sound,
            store = store,
            log = log,
            elapsedMs = { 0 },
            resumeAfterCarPlay = { true },
            scope = mainScope,
        )
        controller.endService = { calls += "end service" }
    }

    private fun play() = onMain { controller.play(StartKind.DRIVER) }

    @Test fun playSavesStartsTheWatchesAndConnects() {
        play()
        assertEquals(listOf("network on", "sessions on", "voices on", "focus", "connect OFFICIAL"), calls)
        assertTrue(store.wantedInThisBoot())
        assertTrue(store.bootHandled())
        controller.dispatch(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, controller.state.value.phase)
    }

    @Test fun aDriverStartWithInternetStaysADriverStart() {
        sessions = FakeRadio.access(carPlayPlaying = true)
        play()
        assertEquals("pause CarPlay", calls.last())
    }

    @Test fun playTwiceStartsNothingTwice() {
        play()
        val before = calls.toList()
        play()
        assertEquals(before, calls)
    }

    @Test fun stopEndsEverythingAndIsSaved() {
        play()
        calls.clear()
        controller.stop()
        assertEquals(
            listOf("disconnect", "abandon", "voices off", "sessions off", "network off", "end service"), calls,
        )
        assertFalse(store.wantedInThisBoot())
        assertEquals(Phase.STOPPED, controller.state.value.phase)
    }

    @Test fun stopBeforeAnyStartOnlyMarksTheBootAsHandled() {
        controller.stop()
        assertTrue(calls.isEmpty())
        assertTrue(store.bootHandled())
    }

    @Test fun waitingForCarPlayKeepsTheRadioWantedAndTheWatchesOn() {
        play()
        controller.dispatch(RadioEvent.FocusChanged(FocusChange.LOSS))
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPlaying = true)))
        controller.dispatch(RadioEvent.TimerFired(Timer.LOSS_CHECK))
        assertEquals(Phase.YIELDED, controller.state.value.phase)
        assertTrue(store.wantedInThisBoot())
        assertFalse("sessions off" in calls)
        assertFalse("end service" in calls)
    }

    @Test fun theAudioModeIsPassedOn() {
        sound.mode = AudioManager.MODE_IN_CALL
        play()
        assertEquals(Phase.INTERRUPTED, controller.state.value.phase)
        assertFalse("focus" in calls)
    }

    @Test fun theStepsBetweenAreNotPublished() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<Phase>()
        backgroundScope.launch { controller.state.collect { seen += it.phase } }
        play()
        controller.dispatch(RadioEvent.NetworkLost)
        controller.dispatch(RadioEvent.NetworkAvailable)
        assertEquals(
            listOf(Phase.STOPPED, Phase.CONNECTING, Phase.WAITING_FOR_INTERNET, Phase.CONNECTING),
            seen.fold(emptyList<Phase>()) { all, phase -> if (all.lastOrNull() == phase) all else all + phase },
        )
    }

    @Test fun theLogHoldsNoAddress() {
        play()
        controller.dispatch(RadioEvent.PlayerFailed("ERROR_CODE_IO_BAD_HTTP_STATUS"))
        controller.stop()
        assertTrue(log.lines.any { it == "CONNECTING -> STOPPED, RELAY" })
        assertFalse(log.lines.any { "http" in it || "webvideocore" in it || "radiojar" in it })
    }

    /** Car checks 5 and 7 are read from the log. */
    @Test fun aSoundCheckIsInTheLogOnlyWhenItsAnswerIsNew() {
        play()
        controller.dispatch(RadioEvent.FocusChanged(FocusChange.LOSS))
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPlaying = true)))
        controller.dispatch(RadioEvent.TimerFired(Timer.LOSS_CHECK))
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPresent = true)))
        log.lines.clear()
        fun look() = controller.dispatch(RadioEvent.TimerFired(Timer.QUIET))
        sound.musicActive = true
        look()
        look()
        sound.mode = AudioManager.MODE_RINGTONE
        look()
        look()
        assertEquals(
            listOf(
                "Sound: mode 0, music true, call or assistant false, guidance false, CarPlay present, not playing, other app playing false",
                "Sound: mode 1, music true, call or assistant false, guidance false, CarPlay present, not playing, other app playing false",
            ),
            log.lines,
        )
    }

    private val onDisk get() = RadioStore(values) { 7 }.also { onMain { it.load() } }

    @Test fun nothingSoundsBeforeTheStartIsOnTheDisk() {
        values.writable = CompletableDeferred()
        val starting = mainScope.launch { controller.play(StartKind.AUTOMATIC) }
        assertTrue(calls.isEmpty())
        assertFalse(onDisk.bootHandled())
        values.writable.complete(Unit)
        onMain { starting.join() }
        assertTrue(onDisk.bootHandled())
        assertEquals("connect OFFICIAL", calls.last())
    }

    @Test fun stopWinsWhileTheDiskIsBusy() {
        values.writable = CompletableDeferred()
        val starting = mainScope.launch { controller.play(StartKind.DRIVER) }
        controller.stop()
        values.writable.complete(Unit)
        onMain { starting.join() }
        assertEquals(listOf("end service"), calls)
        assertFalse(onDisk.wantedInThisBoot())
        assertTrue(onDisk.bootHandled())
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.RadioStoreTest" --tests "app.quranradio.radio.RadioControllerTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'RadioStore'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/radio/RadioStore.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.content.ContentResolver
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import app.quranradio.storage.load
import app.quranradio.storage.save

/**
 * "Wanted" and the last boot that was handled, in the file "radio".
 * After load() the answers come from memory. A save returns when it is on the disk.
 */
class RadioStore(private val file: DataStore<Preferences>, private val bootCount: () -> Int?) {
    private var handledInThisProcess = false
    private var wantedInBoot = UNKNOWN
    private var handledBoot = UNKNOWN

    suspend fun load() {
        val saved = file.load()
        wantedInBoot = saved[WANTED_IN_BOOT] ?: UNKNOWN
        handledBoot = saved[HANDLED_BOOT] ?: UNKNOWN
    }

    /** The radio starts now, so it is wanted, and this boot is handled. */
    suspend fun saveStart() {
        handledInThisProcess = true
        handledBoot = bootCount() ?: UNKNOWN
        wantedInBoot = handledBoot
        write()
    }

    /** The driver said no, so this boot starts nothing any more. */
    suspend fun saveStop() {
        wantedInBoot = UNKNOWN
        saveBootHandled()
    }

    suspend fun saveEnd() {
        wantedInBoot = UNKNOWN
        write()
    }

    suspend fun saveBootHandled() {
        handledInThisProcess = true
        handledBoot = bootCount() ?: UNKNOWN
        write()
    }

    /** False when it was wanted in an earlier boot, or when the boot cannot be told. */
    fun wantedInThisBoot(): Boolean = bootCount().let { it != null && it == wantedInBoot }

    fun bootHandled(): Boolean = bootCount()?.let { it == handledBoot } ?: handledInThisProcess

    private suspend fun write() {
        val wanted = wantedInBoot
        val handled = handledBoot
        file.save {
            it[WANTED_IN_BOOT] = wanted
            it[HANDLED_BOOT] = handled
        }
    }

    companion object {
        private const val UNKNOWN = -1
        private val WANTED_IN_BOOT = intPreferencesKey("wantedInBoot")
        private val HANDLED_BOOT = intPreferencesKey("handledBoot")

        fun bootCount(resolver: ContentResolver): Int? = try {
            Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT)
        } catch (_: Settings.SettingNotFoundException) {
            null
        }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/radio/RadioController.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.media.AudioManager
import app.quranradio.audio.CarSound
import app.quranradio.audio.FocusGate
import app.quranradio.audio.SessionWatch
import app.quranradio.audio.VoiceWatch
import app.quranradio.log.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Runs the machine on the main thread, carries out its actions, and publishes its state. */
class RadioController(
    private val player: StreamPlayer,
    private val focus: FocusGate,
    private val sessions: SessionWatch,
    private val voices: VoiceWatch,
    private val network: NetworkWatch,
    private val timers: RadioTimers,
    private val sound: CarSound,
    private val store: RadioStore,
    private val log: EventLog,
    private val elapsedMs: () -> Long,
    private val resumeAfterCarPlay: () -> Boolean,
    private val scope: CoroutineScope,
) {
    private val machine = RadioMachine()
    private val waiting = ArrayDeque<RadioEvent>()
    private var working = false
    private var current = RadioState()
    private var stops = 0
    private var lastLook = ""
    private val published = MutableStateFlow(current)
    val state: StateFlow<RadioState> = published

    /** Set by the service while it lives. */
    var endService: () -> Unit = {}

    /** The start is on the disk before any sound, so that a crash or a lost battery never starts the radio twice. */
    suspend fun play(kind: StartKind) {
        if (!current.wanted) {
            val before = stops
            store.saveStart()
            lastLook = ""
            if (stops != before) return endService() // Stop came while the disk was busy
        }
        if (!current.wanted) {
            network.start()
            sessions.start()
            voices.start()
        }
        dispatch(
            RadioEvent.Play(
                kind = kind,
                sessions = sessions.snapshot(),
                voice = voices.snapshot(),
                musicActive = sound.musicActive,
                inCall = sound.inCall,
                resumeAfterCarPlay = resumeAfterCarPlay(),
            )
        )
    }

    fun stop() {
        stops++
        scope.launch { store.saveStop() }
        dispatch(RadioEvent.Stop)
    }

    /** Takes events one after another, also those that come while another is being carried out. */
    fun dispatch(event: RadioEvent) {
        waiting += event
        if (working) return
        working = true
        try {
            while (waiting.isNotEmpty()) take(waiting.removeFirst())
        } finally {
            working = false
        }
        if (published.value.phase != current.phase) {
            log.add("${published.value.phase} -> ${current.phase}, ${current.source}")
        }
        published.value = current
    }

    private fun take(event: RadioEvent) {
        describe(event)?.let(log::add)
        val step = machine.reduce(current, event, elapsedMs())
        current = step.state
        step.actions.forEach(::carryOut)
    }

    private fun carryOut(action: RadioAction) {
        when (action) {
            is RadioAction.Connect -> player.connect(action.source)
            is RadioAction.SetMuted -> player.setMuted(action.muted)
            RadioAction.Disconnect -> player.disconnect()
            RadioAction.RequestFocus -> dispatch(RadioEvent.FocusResult(focus.request()))
            RadioAction.AbandonFocus -> focus.abandon()
            RadioAction.PauseCarPlay -> sessions.pauseCarPlay()
            RadioAction.SendPauseKey -> sound.sendPauseKey()
            RadioAction.CheckSound -> look()
            is RadioAction.StartTimer -> timers.start(action.timer, action.delayMs)
            is RadioAction.CancelTimer -> timers.cancel(action.timer)
            RadioAction.EndService -> end()
            is RadioAction.Log -> log.add(action.text)
        }
    }

    /** One look at what sends no event. The log gets a line only when the answer is not the one before. */
    private fun look() {
        val music = sound.musicActive
        val mode = sound.mode
        val line = "Sound: mode $mode, music $music, ${describe(current.voice)}, ${describe(current.sessions)}"
        if (line != lastLook) log.add(line)
        lastLook = line
        dispatch(RadioEvent.SoundCheck(music, inCall = mode != AudioManager.MODE_NORMAL))
    }

    private fun end() {
        scope.launch { store.saveEnd() }
        voices.stop()
        sessions.stop()
        network.stop()
        endService()
    }

    /** What the event log shows. It never holds an address, a title or a position. */
    private fun describe(event: RadioEvent): String? = when (event) {
        is RadioEvent.Play -> "Play, ${event.kind}, music ${event.musicActive}, call mode ${event.inCall}"
        RadioEvent.Stop -> "Stop"
        RadioEvent.NetworkAvailable -> "Network available"
        RadioEvent.NetworkLost -> "Network lost"
        is RadioEvent.FocusResult -> "Focus request ${event.result}"
        is RadioEvent.FocusChanged -> "Focus ${event.change}"
        is RadioEvent.SessionsChanged -> "Sessions: ${describe(event.sessions)}"
        is RadioEvent.VoiceChanged -> "Voices: ${describe(event.voice)}"
        else -> null
    }

    private fun describe(voice: VoiceSnapshot) =
        "call or assistant ${voice.callOrAssistant}, guidance ${voice.guidance}"

    private fun describe(sessions: SessionSnapshot): String {
        val carPlay = when {
            !sessions.access -> return "no notification access"
            sessions.carPlayPlaying -> "playing"
            sessions.carPlayPresent -> "present, not playing"
            else -> "none"
        }
        return "CarPlay $carPlay, other app playing ${sessions.otherPlaying}"
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.RadioStoreTest" --tests "app.quranradio.radio.RadioControllerTest"
```

Expected: `BUILD SUCCESSFUL`, 17 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/radio/RadioStoreTest.kt \
  app/src/test/kotlin/app/quranradio/radio/RadioControllerTest.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioStore.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioController.kt
git commit -m "Run the state machine on the main thread"
```

## Phase 3: programme schedule

At the end the app can load, check, save and answer questions about the schedule.

### Task 11: Cairo time

The car's zone data is not used for Cairo.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/schedule/CairoTime.kt`
- Test: `app/src/test/kotlin/app/quranradio/schedule/CairoTimeTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
object CairoTime {
    fun offsetAt(instant: Instant): ZoneOffset
    fun wallTime(instant: Instant): LocalDateTime
    fun instantOf(cairoWallTime: LocalDateTime): Instant
    fun listDate(instant: Instant): LocalDate
}
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/schedule/CairoTimeTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class CairoTimeTest {
    private fun offset(instant: String) = CairoTime.offsetAt(Instant.parse(instant))
    private fun instant(wall: String) = CairoTime.instantOf(LocalDateTime.parse(wall))

    @Test fun checkValuesFor2026() {
        assertEquals(ZoneOffset.ofHours(2), offset("2026-04-23T21:59:59Z"))
        assertEquals(ZoneOffset.ofHours(3), offset("2026-04-23T22:00:00Z"))
        assertEquals(ZoneOffset.ofHours(3), offset("2026-10-29T20:59:59Z"))
        assertEquals(ZoneOffset.ofHours(2), offset("2026-10-29T21:00:00Z"))
    }

    @Test fun winterAroundNewYear() {
        assertEquals(ZoneOffset.ofHours(2), offset("2026-12-31T23:30:00Z"))
        assertEquals(LocalDateTime.parse("2027-01-01T01:30"), CairoTime.wallTime(Instant.parse("2026-12-31T23:30:00Z")))
    }

    @Test fun aRepeatedTimeMeansTheFirstOne() =
        assertEquals(Instant.parse("2026-10-29T20:30:00Z"), instant("2026-10-29T23:30:00"))

    @Test fun aSkippedTimeMovesOneHourForward() {
        val moved = instant("2026-04-24T00:30:00")
        assertEquals(Instant.parse("2026-04-23T22:30:00Z"), moved)
        assertEquals(LocalDateTime.parse("2026-04-24T01:30"), CairoTime.wallTime(moved))
    }

    @Test fun ordinaryTimesInBothSeasons() {
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), instant("2026-12-24T12:00:00"))
        assertEquals(Instant.parse("2026-07-01T09:00:00Z"), instant("2026-07-01T12:00:00"))
    }

    @Test fun halfPastMidnightBelongsToTheDayBefore() {
        assertEquals(LocalDate.parse("2026-12-23"), CairoTime.listDate(Instant.parse("2026-12-23T22:30:00Z")))
        assertEquals(LocalDate.parse("2026-12-24"), CairoTime.listDate(Instant.parse("2026-12-23T23:00:00Z")))
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.schedule.CairoTimeTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'CairoTime'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/schedule/CairoTime.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** Cairo's clock by its own rule, because the car's zone data may not know Egypt's summer time. */
object CairoTime {
    private val WINTER = ZoneOffset.ofHours(2)
    private val SUMMER = ZoneOffset.ofHours(3)

    fun offsetAt(instant: Instant): ZoneOffset {
        val year = instant.atOffset(WINTER).year
        val summer = !instant.isBefore(summerStart(year)) && instant.isBefore(summerEnd(year))
        return if (summer) SUMMER else WINTER
    }

    fun wallTime(instant: Instant): LocalDateTime = LocalDateTime.ofInstant(instant, offsetAt(instant))

    /** A repeated time in October means the first one. A skipped time in April moves one hour forward. */
    fun instantOf(cairoWallTime: LocalDateTime): Instant {
        val asSummer = cairoWallTime.toInstant(SUMMER)
        return if (offsetAt(asSummer) == SUMMER) asSummer else cairoWallTime.toInstant(WINTER)
    }

    /** The list for a date runs from 01:00 on that date to 00:59 on the next, in Cairo. */
    fun listDate(instant: Instant): LocalDate = wallTime(instant).minusHours(1).toLocalDate()

    private fun summerStart(year: Int): Instant =
        LocalDate.of(year, Month.APRIL, 1)
            .with(TemporalAdjusters.lastInMonth(DayOfWeek.FRIDAY))
            .atTime(LocalTime.MIDNIGHT)
            .toInstant(WINTER)

    private fun summerEnd(year: Int): Instant =
        LocalDate.of(year, Month.OCTOBER, 1)
            .with(TemporalAdjusters.lastInMonth(DayOfWeek.THURSDAY))
            .plusDays(1)
            .atTime(LocalTime.MIDNIGHT)
            .toInstant(SUMMER)
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.schedule.CairoTimeTest"
```

Expected: `BUILD SUCCESSFUL`, 6 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/schedule/CairoTimeTest.kt \
  app/src/main/kotlin/app/quranradio/schedule/CairoTime.kt
git commit -m "Tell Cairo time by its own rule"
```

### Task 12: Schedule parser

The repository is public and the lists belong to the broadcaster, so no real list is in it, not even in a test.
The samples are invented, with the shape of the real ones: a full day of 127 programmes, both ways of writing a time, a gap, an overlap, and an unpublished day.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/schedule/Programme.kt`
- Create: `app/src/main/kotlin/app/quranradio/schedule/ScheduleParser.kt`
- Test: `app/src/test/kotlin/app/quranradio/schedule/ScheduleParserTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
data class Programme(val title: String, val description: String?, val startCairo: LocalDateTime, val endCairoExclusive: LocalDateTime)
data class ProgrammeDay(val listDate: LocalDate, val items: List<Programme>)
data class NowAndNext(val now: Programme?, val next: Programme?)
sealed interface ScheduleResult {
    data class Loaded(val day: ProgrammeDay) : ScheduleResult
    data object NotPublished : ScheduleResult
    data class Failed(val reason: String) : ScheduleResult
}
class ScheduleParser { fun parse(body: String, listDate: LocalDate): ScheduleResult }
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/schedule/ScheduleParserTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) // for Android's own org.json
@Config(sdk = [28], application = android.app.Application::class)
class ScheduleParserTest {
    private val day = LocalDate.parse("2026-12-24")
    private val parser = ScheduleParser()

    private fun row(
        from: String,
        to: String,
        title: Any? = "كتاب الصباح",
        description: Any? = "وصف",
        date: String = "2026-12-24T00:00:00",
    ) = JSONObject()
        .put("day", date).put("fromTime", from).put("toTime", to)
        .put("title", title).put("description", description).put("entityStatus", 4)

    private fun body(vararg rows: JSONObject, success: Boolean = true) =
        JSONObject().put("count", 0).put("data", JSONArray(rows.toList())).put("isSuccess", success).toString()

    private fun items(vararg rows: JSONObject) = (parser.parse(body(*rows), day) as ScheduleResult.Loaded).day.items

    private fun failure(body: String) = (parser.parse(body, day) as ScheduleResult.Failed).reason

    @Test fun readsTheResponseShape() {
        val body = """
            {"count":0,"data":[{"id":"00000000-0000-0000-0000-000000000001","day":"2026-12-24T00:00:00",
            "fromTime":"01:00 AM","toTime":"01:26 AM","title":"كتاب الصباح",
            "description":"وصف مخترع ","imageURL":"https://example.invalid/x","episodesUrl":"null",
            "entityStatus":4,"notify":false}],"isSuccess":true,"errors":[]}
        """.trimIndent()
        val expected = Programme(
            title = "كتاب الصباح",
            description = "وصف مخترع",
            startCairo = LocalDateTime.parse("2026-12-24T01:00"),
            endCairoExclusive = LocalDateTime.parse("2026-12-24T01:27"),
            pictureUrl = "https://example.invalid/x",
        )
        assertEquals(ScheduleResult.Loaded(ProgrammeDay(day, listOf(expected))), parser.parse(body, day))
    }

    /** Invented, but as long and as untidy as a real day: 48 to 131 rows from one in the morning to one in the morning. */
    @Test fun aFullDayIsComplete() {
        val clock = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
        val lengths = listOf(26, 5, 30, 5, 1, 14, 3, 7) // minutes, with the last one counted in
        val rows = mutableListOf<JSONObject>()
        var minute = 0
        while (minute < 24 * 60) {
            val length = lengths[rows.size % lengths.size].coerceAtMost(24 * 60 - minute)
            val start = LocalTime.of(1, 0).plusMinutes(minute.toLong())
            rows += row(
                clock.format(start), clock.format(start.plusMinutes(length - 1L)), " برنامج  ${rows.size} ", "وصف\r\n",
            ).put("imageURL", "https://example.invalid/${rows.size}.jpeg")
            minute += length
        }
        val items = items(*rows.shuffled(Random(1)).toTypedArray())
        assertEquals(rows.size, items.size)
        assertEquals(day.atTime(1, 0), items.first().startCairo)
        assertEquals(day.plusDays(1).atTime(1, 0), items.last().endCairoExclusive)
        assertTrue("no gap", items.zipWithNext().all { (one, next) -> one.endCairoExclusive == next.startCairo })
        assertEquals(List(rows.size) { "برنامج $it" }, items.map { it.title })
        assertTrue(items.all { it.pictureUrl.orEmpty().startsWith("https://") })
    }

    @Test fun anEmptyDayIsNotPublished() {
        val body = """{"count":0,"data":[],"additionalMatchingTypes":[],
            "parentId":"00000000-0000-0000-0000-000000000000","isSuccess":true,"errors":[]}"""
        assertEquals(ScheduleResult.NotPublished, parser.parse(body, day))
    }

    @Test fun spacesAndLineEndsAreTidied() {
        val item = items(row("05:00 AM", "05:09 AM", "  كتاب   الصباح ", "\r\nسطر  أول \r\n سطر ثان\r\n\r\n")).single()
        assertEquals("كتاب الصباح", item.title)
        assertEquals("سطر أول\nسطر ثان", item.description)
    }

    @Test fun missingBlankAndNullDescriptionsAreNone() {
        listOf(null, JSONObject.NULL, "  ", "null").forEach {
            assertNull(items(row("05:00 AM", "05:09 AM", description = it)).single().description)
        }
    }

    @Test fun missingBlankAndNullPicturesAreNone() = listOf(null, JSONObject.NULL, "", " ", "null").forEach {
        assertNull(items(row("01:00 PM", "02:00 PM").put("imageURL", it)).single().pictureUrl)
    }

    @Test fun itemsWithoutATitleAreSkipped() {
        val good = row("05:00 AM", "05:09 AM", "أ")
        listOf(null, JSONObject.NULL, "  ", "null").forEach {
            assertEquals(1, items(row("06:00 AM", "06:09 AM", title = it), good).size)
        }
    }

    @Test fun otherTimeFormsAreSkipped() {
        val good = row("05:00 AM", "05:09 AM", "أ")
        listOf("13:00 PM", "5:00 AM", "05:60 AM", "05:00", "05:00 ص", "").forEach {
            assertEquals("'$it'", 1, items(row(it, "06:09 AM"), good).size)
        }
    }

    @Test fun timesDoNotFollowTheCarsLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals(day.atTime(17, 0), items(row("05:00 PM", "05:09 PM")).single().startCairo)
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun noonAndTheMidnightHour() {
        val (noon, midnight) = items(row("12:30 AM", "12:59 AM"), row("12:00 PM", "12:14 PM"))
        assertEquals(day.atTime(12, 0), noon.startCairo)
        assertEquals(day.plusDays(1).atTime(0, 30), midnight.startCairo)
        assertEquals(day.plusDays(1).atTime(1, 0), midnight.endCairoExclusive)
    }

    @Test fun aProgrammeThatCrossesMidnightEndsTheNextDay() {
        val item = items(row("11:50 PM", "12:10 AM")).single()
        assertEquals(day.atTime(23, 50), item.startCairo)
        assertEquals(day.plusDays(1).atTime(0, 11), item.endCairoExclusive)
    }

    @Test fun aProgrammeThatEndsAtMidnight() =
        assertEquals(day.plusDays(1).atStartOfDay(), items(row("11:50 PM", "11:59 PM")).single().endCairoExclusive)

    @Test fun itemsAreSortedByStart() {
        val titles = items(row("06:00 AM", "06:09 AM", "ب"), row("05:00 AM", "05:09 AM", "أ")).map { it.title }
        assertEquals(listOf("أ", "ب"), titles)
    }

    @Test fun badAnswersFail() {
        assertEquals("isSuccess is false", failure(body(row("05:00 AM", "05:09 AM"), success = false)))
        assertEquals("not valid JSON", failure("<html>busy</html>"))
        assertEquals("not valid JSON", failure("{\"isSuccess\":true,\"data\":[{\"day\""))
        assertEquals("not valid JSON", failure("{\"isSuccess\":true}"))
        assertEquals("not valid JSON", failure(""))
        assertEquals("wrong day", failure(body(row("05:00 AM", "05:09 AM", date = "2026-12-23T00:00:00"))))
        assertEquals("no usable item", failure(body(row("05:00", "05:09"))))
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.schedule.ScheduleParserTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'ScheduleParser'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/schedule/Programme.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.LocalDate
import java.time.LocalDateTime

data class Programme(
    val title: String,
    val description: String?,
    val startCairo: LocalDateTime,
    val endCairoExclusive: LocalDateTime,
    val pictureUrl: String? = null,
)

/** The list for one date: from 01:00 on that date to 00:59 on the next, sorted by start. */
data class ProgrammeDay(val listDate: LocalDate, val items: List<Programme>)

data class NowAndNext(val now: Programme?, val next: Programme?)

sealed interface ScheduleResult {
    data class Loaded(val day: ProgrammeDay) : ScheduleResult
    data object NotPublished : ScheduleResult
    data class Failed(val reason: String) : ScheduleResult
}
```

Create `app/src/main/kotlin/app/quranradio/schedule/ScheduleParser.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONException
import org.json.JSONObject

/** Reads one day of the broadcaster's schedule. It never invents or completes anything. */
class ScheduleParser {
    fun parse(body: String, listDate: LocalDate): ScheduleResult = try {
        read(JSONObject(body), listDate)
    } catch (e: JSONException) {
        ScheduleResult.Failed("not valid JSON")
    }

    private fun read(root: JSONObject, listDate: LocalDate): ScheduleResult {
        if (!root.optBoolean("isSuccess", false)) return ScheduleResult.Failed("isSuccess is false")
        val data = root.getJSONArray("data")
        if (data.length() == 0) return ScheduleResult.NotPublished
        val rows = (0 until data.length()).map(data::getJSONObject)
        if (rows.any { it.optString("day").take(DATE_LENGTH) != listDate.toString() }) {
            return ScheduleResult.Failed("wrong day")
        }
        val items = rows.mapNotNull { programme(it, listDate) }.sortedBy { it.startCairo }
        return if (items.isEmpty()) {
            ScheduleResult.Failed("no usable item")
        } else {
            ScheduleResult.Loaded(ProgrammeDay(listDate, items))
        }
    }

    private fun programme(row: JSONObject, listDate: LocalDate): Programme? {
        val title = text(row, "title") ?: return null
        val from = time(row.optString("fromTime")) ?: return null
        val to = time(row.optString("toTime")) ?: return null
        // The midnight hour closes the list, so it falls on the next calendar day.
        val startDate = if (from.hour == 0) listDate.plusDays(1) else listDate
        val start = startDate.atTime(from)
        val end = startDate.atTime(to).plusMinutes(1) // "to" is the last minute of the programme
        return Programme(
            title = title,
            description = text(row, "description"),
            startCairo = start,
            endCairoExclusive = if (end > start) end else end.plusDays(1),
            pictureUrl = text(row, "imageURL"),
        )
    }

    private fun text(row: JSONObject, field: String): String? {
        if (row.isNull(field)) return null
        val clean = row.optString(field)
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { it.replace(SPACES, " ").trim() }
            .trim('\n')
        return clean.takeUnless { it.isBlank() || it == "null" }
    }

    /** Reads "hh:mm AM" without the car's language. */
    private fun time(text: String): LocalTime? {
        val match = TIME.matchEntire(text.trim()) ?: return null
        val (hour, minute, half) = match.destructured
        val twelve = hour.toInt() % 12
        return LocalTime.of(if (half == "PM") twelve + 12 else twelve, minute.toInt())
    }

    private companion object {
        const val DATE_LENGTH = 10
        val SPACES = Regex("[ \\t\\u00A0]+")
        val TIME = Regex("(0[1-9]|1[0-2]):([0-5][0-9]) (AM|PM)")
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.schedule.ScheduleParserTest"
```

Expected: `BUILD SUCCESSFUL`, 14 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/schedule/ScheduleParserTest.kt \
  app/src/main/kotlin/app/quranradio/schedule/Programme.kt \
  app/src/main/kotlin/app/quranradio/schedule/ScheduleParser.kt
git commit -m "Read the broadcaster's daily schedule"
```

### Task 13: Loading and saving the schedule

Each list is loaded once in each Cairo list day.
A failed or unpublished day waits as the spec says, and the saved list stays.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/schedule/ScheduleApi.kt`
- Create: `app/src/main/kotlin/app/quranradio/schedule/ScheduleRepository.kt`
- Test: `app/src/test/kotlin/app/quranradio/schedule/ScheduleApiTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/schedule/ScheduleRepositoryTest.kt`

**Interfaces:**

- Consumes: `CairoTime` (Task 11), `ScheduleParser` (12), `EventLog` (4).
- Produces:

```kotlin
fun interface ScheduleSource { fun load(date: LocalDate): String }   // throws IOException
class ScheduleApi(addBytes: (Long) -> Unit, address: String = "https://api.misrquran.gov.eg/api/RadioProgrammeSchedule/GetByDay") : ScheduleSource
enum class ScheduleStatus { LOADING, NOT_AVAILABLE, NOT_PUBLISHED }
interface ScheduleRepository {
    val today: StateFlow<ProgrammeDay?>
    val status: StateFlow<ScheduleStatus>
    fun at(now: Instant): NowAndNext
    fun between(from: Instant, to: Instant): List<Programme>   // for the dial
    suspend fun refreshIfDue(now: Instant)
    fun nextCheck(now: Instant): Instant
}
class StoredScheduleRepository(folder: File, source: ScheduleSource, online: () -> Boolean, log: EventLog, io: CoroutineDispatcher = Dispatchers.IO) : ScheduleRepository
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/schedule/ScheduleApiTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Talks to a small server on this Mac, never to the broadcaster. */
class ScheduleApiTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val request = CompletableFuture<String>()
    private var bytes = 0L
    private val api = ScheduleApi({ bytes += it }, "http://127.0.0.1:${server.localPort}/GetByDay")
    private val day = LocalDate.parse("2026-12-24")

    private fun answer(status: String, body: ByteArray) {
        Thread {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                val head = generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList()
                val length = head.first { it.startsWith("Content-Length", ignoreCase = true) }.substringAfter(":").trim()
                val sent = CharArray(length.toInt()).also { input.read(it) }
                request.complete((head + String(sent)).joinToString("\n"))
                val headers = "HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                try {
                    socket.getOutputStream().write(headers.toByteArray() + body)
                } catch (_: IOException) { // the app stops reading an answer that is too large
                }
            }
        }.start()
    }

    @After fun close() = server.close()

    @Test fun sendsTheDateAndTheFixedNameOnly() {
        answer("200 OK", "الفجر".toByteArray())
        assertEquals("الفجر", api.load(day))
        val sent = request.get()
        assertTrue(sent.startsWith("POST /GetByDay HTTP/1.1"))
        assertTrue(sent.contains("User-Agent: QuranRadio/1.0"))
        assertTrue(sent.contains("Content-Type: application/json"))
        assertTrue(sent.endsWith("""{"Date":"2026-12-24"}"""))
        assertEquals(10, bytes)
    }

    @Test fun anotherStatusFails() {
        answer("503 Busy", ByteArray(0))
        assertThrows(IOException::class.java) { api.load(day) }
    }

    @Test fun moreThanOneMegabyteFails() {
        answer("200 OK", ByteArray(1_200_000) { ' '.code.toByte() })
        assertThrows(IOException::class.java) { api.load(day) }
    }
}
```

Create `app/src/test/kotlin/app/quranradio/schedule/ScheduleRepositoryTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import android.app.Application
import app.quranradio.FakeLog
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ScheduleRepositoryTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "schedule") }
    private val asked = mutableListOf<String>()
    private val answers = mutableMapOf<String, String>()
    private var online = true
    private var now = Instant.parse("2026-12-24T10:00:00Z") // 12:00 in Cairo

    private fun repository() = StoredScheduleRepository(
        folder = folder,
        source = { date ->
            asked += "$date"
            answers["$date"] ?: throw IOException("no answer")
        },
        online = { online },
        log = FakeLog(),
        io = UnconfinedTestDispatcher(),
    )

    private fun list(date: String, vararg rows: Triple<String, String, String>) = rows.joinToString(
        prefix = """{"isSuccess":true,"data":[""", postfix = "]}",
    ) { (from, to, title) ->
        """{"day":"${date}T00:00:00","fromTime":"$from","toTime":"$to","title":"$title","description":null}"""
    }

    private val empty = """{"isSuccess":true,"data":[]}"""

    private fun threeProgrammes() {
        answers["2026-12-24"] = list(
            "2026-12-24",
            Triple("11:30 AM", "12:10 PM", "أ"),
            Triple("12:05 PM", "12:14 PM", "ب"),
            Triple("12:30 PM", "12:59 AM", "ج"),
        )
        answers["2026-12-25"] = list("2026-12-25", Triple("01:00 AM", "01:26 AM", "د"))
    }

    private fun StoredScheduleRepository.titlesAt(cairo: String): Pair<String?, String?> {
        val found = at(Instant.parse("2026-12-${cairo}:00+02:00"))
        return found.now?.title to found.next?.title
    }

    @Test fun answersNowAndNext() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals("أ" to "ب", repository.titlesAt("24T12:00"))
        assertEquals("the later start wins", "ب" to "ج", repository.titlesAt("24T12:05"))
        assertEquals("a gap names nothing", null to "ج", repository.titlesAt("24T12:20"))
        assertEquals("the end is exclusive", null to "ج", repository.titlesAt("24T12:15"))
        assertEquals("the midnight hour, then tomorrow", "ج" to "د", repository.titlesAt("25T00:30"))
    }

    @Test fun loadsTodayAndTomorrowOncePerListDay() = runTest {
        threeProgrammes()
        answers["2026-12-26"] = empty
        val repository = repository()
        repository.refreshIfDue(now)
        repository.refreshIfDue(now.plusSeconds(3_600))
        assertEquals(listOf("2026-12-24", "2026-12-25"), asked)
        repository.refreshIfDue(Instant.parse("2026-12-24T22:59:00Z")) // 00:59 in Cairo: still the same list
        assertEquals(2, asked.size)
        repository.refreshIfDue(Instant.parse("2026-12-24T23:00:00Z"))
        assertEquals(listOf("2026-12-25", "2026-12-26"), asked.drop(2))
        assertEquals(LocalDate.parse("2026-12-25"), repository.today.value?.listDate)
    }

    @Test fun aSavedListIsShownWithoutInternet() = runTest {
        threeProgrammes()
        repository().refreshIfDue(now)
        online = false
        asked.clear()
        val afterRestart = repository()
        afterRestart.refreshIfDue(now)
        assertEquals("أ" to "ب", afterRestart.titlesAt("24T12:00"))
        assertTrue(asked.isEmpty())
    }

    @Test fun aSavedListThatIsBrokenIsLoadedAgain() = runTest {
        threeProgrammes()
        repository().refreshIfDue(now)
        File(folder, "2026-12-24.json").run {
            writeText("")
            setLastModified(now.toEpochMilli())
        }
        val afterRestart = repository()
        afterRestart.refreshIfDue(now)
        assertEquals("أ" to "ب", afterRestart.titlesAt("24T12:00"))
    }

    @Test fun failuresAreRetriedAfter1And5And15And60Minutes() = runTest {
        answers["2026-12-25"] = empty
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals(ScheduleStatus.NOT_AVAILABLE, repository.status.value)
        listOf(1L, 5L, 15L, 60L, 60L).forEach { minutes ->
            val due = now + Duration.ofMinutes(minutes)
            asked.clear()
            repository.refreshIfDue(due.minusSeconds(1))
            assertTrue("before $minutes minutes", "2026-12-24" !in asked)
            assertTrue(repository.nextCheck(due.minusSeconds(1)) <= due)
            repository.refreshIfDue(due)
            assertTrue("after $minutes minutes", "2026-12-24" in asked)
            now = due
        }
    }

    @Test fun aFailureKeepsTheSavedList() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        answers["2026-12-25"] = "<html>busy</html>"
        repository.refreshIfDue(now.plus(Duration.ofDays(1)))
        assertEquals("د", repository.today.value?.items?.single()?.title)
        assertNull(repository.at(now.plus(Duration.ofDays(1))).now)
    }

    @Test fun anUnpublishedDayIsAskedForAgainAfterAnHour() = runTest {
        answers["2026-12-24"] = empty
        answers["2026-12-25"] = empty
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals(ScheduleStatus.NOT_PUBLISHED, repository.status.value)
        repository.refreshIfDue(now.plus(Duration.ofMinutes(59)))
        assertEquals(2, asked.size)
        repository.refreshIfDue(now.plus(Duration.ofMinutes(60)))
        assertEquals(4, asked.size)
    }

    @Test fun withoutInternetNothingIsAskedAndTheStatusSaysSo() = runTest {
        online = false
        val repository = repository()
        repository.refreshIfDue(now)
        assertTrue(asked.isEmpty())
        assertEquals(ScheduleStatus.NOT_AVAILABLE, repository.status.value)
    }

    @Test fun withoutInternetAnEndedWaitIsNotCheckedEverySecond() = runTest {
        val repository = repository()
        repository.refreshIfDue(now) // fails, so the next try is due in a minute
        online = false
        val later = now.plus(Duration.ofMinutes(10))
        repository.refreshIfDue(later)
        assertEquals(later.plus(Duration.ofMinutes(1)), repository.nextCheck(later))
    }

    @Test fun listsOlderThanYesterdayAreDeleted() = runTest {
        folder.mkdirs()
        listOf("2026-12-22", "2026-12-23").forEach {
            File(folder, "$it.json").writeText(list(it, Triple("01:00 AM", "02:00 AM", "أ")))
        }
        threeProgrammes()
        repository().refreshIfDue(now)
        assertEquals(
            listOf("2026-12-23.json", "2026-12-24.json", "2026-12-25.json"),
            folder.list()!!.sorted(),
        )
    }

    private fun StoredScheduleRepository.titlesBetween(from: String, to: String): List<String> {
        val (start, end) = listOf(from, to).map { CairoTime.instantOf(LocalDateTime.parse(it)) }
        return between(start, end).map { it.title }
    }

    @Test fun theDialSeesTheListsOnBothSidesOfOneInTheMorning() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        assertEquals(listOf("ج", "د"), repository.titlesBetween("2026-12-25T00:40", "2026-12-25T02:20"))
        assertEquals("an end does not count", listOf("ب", "ج"), repository.titlesBetween("2026-12-24T12:11", "2026-12-24T12:31"))
        assertEquals("a gap", emptyList<String>(), repository.titlesBetween("2026-12-24T12:15", "2026-12-24T12:30"))
        now = Instant.parse("2026-12-24T23:05:00Z") // 01:05 in Cairo, so yesterday's list is still needed
        online = false
        val restarted = repository()
        restarted.refreshIfDue(now)
        assertEquals(listOf("ج", "د"), restarted.titlesBetween("2026-12-25T00:45", "2026-12-25T02:25"))
    }

    /** Main-thread work must not wait for the disk, so the answer cannot come from there. */
    @Test fun theNextCheckIsKnownWithoutTheDisk() = runTest {
        threeProgrammes()
        val repository = repository()
        repository.refreshIfDue(now)
        folder.deleteRecursively()
        assertEquals("01:00 in Cairo", Instant.parse("2026-12-24T23:00:00Z"), repository.nextCheck(now))
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.schedule.ScheduleApiTest" --tests "app.quranradio.schedule.ScheduleRepositoryTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'ScheduleApi'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/schedule/ScheduleApi.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Loads the raw answer for one day. */
fun interface ScheduleSource {
    @Throws(IOException::class)
    fun load(date: LocalDate): String
}

/** The broadcaster's own service. It sends a date and nothing else. Call it from a worker thread. */
class ScheduleApi(
    private val addBytes: (Long) -> Unit,
    private val address: String = "https://api.misrquran.gov.eg/api/RadioProgrammeSchedule/GetByDay",
) : ScheduleSource {
    override fun load(date: LocalDate): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            connection.outputStream.use { it.write("""{"Date":"$date"}""".toByteArray()) }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("status $status")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpURLConnection): String {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        connection.inputStream.use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                addBytes(count.toLong())
                body.write(buffer, 0, count)
                if (body.size() > MAX_BYTES) throw IOException("larger than 1 MB")
            }
        }
        return body.toString("UTF-8")
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_BYTES = 1_000_000
    }
}
```

Create `app/src/main/kotlin/app/quranradio/schedule/ScheduleRepository.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.schedule

import app.quranradio.log.EventLog
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** What the programme panel says when no list is there for now. */
enum class ScheduleStatus { LOADING, NOT_AVAILABLE, NOT_PUBLISHED }

interface ScheduleRepository {
    val today: StateFlow<ProgrammeDay?>
    val status: StateFlow<ScheduleStatus>
    fun at(now: Instant): NowAndNext

    /** Everything that is on between these two moments, sorted by start. */
    fun between(from: Instant, to: Instant): List<Programme>
    suspend fun refreshIfDue(now: Instant)

    /** When refreshIfDue may have something to do again. */
    fun nextCheck(now: Instant): Instant
}

/** Loads, checks, saves and answers questions about the schedule. Used from the main thread. */
class StoredScheduleRepository(
    private val folder: File,
    private val source: ScheduleSource,
    private val online: () -> Boolean,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ScheduleRepository {
    private class Wait(val failures: Int, val until: Instant)

    private val parser = ScheduleParser()
    private var days = emptyMap<LocalDate, ProgrammeDay>()

    /** The list day in which each list was loaded, so that asking for the time never reads the disk. */
    private var loadedIn = emptyMap<LocalDate, LocalDate>()
    private val waits = mutableMapOf<LocalDate, Wait>()
    private val todayFlow = MutableStateFlow<ProgrammeDay?>(null)
    private val statusFlow = MutableStateFlow(ScheduleStatus.LOADING)
    override val today: StateFlow<ProgrammeDay?> = todayFlow
    override val status: StateFlow<ScheduleStatus> = statusFlow

    override fun at(now: Instant): NowAndNext {
        val wall = CairoTime.wallTime(now)
        val listDate = CairoTime.listDate(now)
        val list = days[listDate]?.items.orEmpty()
        val tomorrow = days[listDate.plusDays(1)]?.items.orEmpty()
        return NowAndNext(
            // The list is sorted, so the last match is the one that started later.
            now = list.lastOrNull { it.startCairo <= wall && wall < it.endCairoExclusive },
            next = (list + tomorrow).firstOrNull { it.startCairo > wall },
        )
    }

    override fun between(from: Instant, to: Instant): List<Programme> {
        val start = CairoTime.wallTime(from)
        val end = CairoTime.wallTime(to)
        return listOf(CairoTime.listDate(from), CairoTime.listDate(to)).distinct()
            .flatMap { days[it]?.items.orEmpty() }
            .filter { it.startCairo < end && it.endCairoExclusive > start }
    }

    override suspend fun refreshIfDue(now: Instant) {
        val listDate = CairoTime.listDate(now)
        val wanted = listOf(listDate, listDate.plusDays(1))
        val (saved, loaded) = withContext(io) { savedDays(listDate) to loadDays(wanted) }
        days = saved
        loadedIn = loaded
        todayFlow.value = days[listDate]
        for (date in wanted) if (isDue(date, now)) load(date, now)
        todayFlow.value = days[listDate]
        if (days[listDate] == null && !online()) statusFlow.value = ScheduleStatus.NOT_AVAILABLE
    }

    override fun nextCheck(now: Instant): Instant {
        val listDate = CairoTime.listDate(now)
        val nextListDay = CairoTime.instantOf(listDate.plusDays(1).atTime(1, 0))
        val retries = listOf(listDate, listDate.plusDays(1)).filter { it in waits || loadedIn[it] != listDate }
            // A wait that is over can only mean that there is no internet.
            .map { date -> waits[date]?.until?.takeIf { it > now } ?: now.plus(OFFLINE_WAIT) }
        return (retries + nextListDay).min().coerceAtLeast(now.plusSeconds(1))
    }

    private fun isDue(date: LocalDate, now: Instant): Boolean {
        if (!online()) return false
        val wait = waits[date]
        if (wait != null) return now >= wait.until
        // Each list is loaded once in each list day, so tomorrow's list is loaded again when it becomes today's.
        return loadedIn[date] != CairoTime.listDate(now)
    }

    private fun loadDays(dates: List<LocalDate>): Map<LocalDate, LocalDate> = dates.map { it to file(it) }
        .filter { (_, file) -> file.exists() }
        .associate { (date, file) -> date to CairoTime.listDate(Instant.ofEpochMilli(file.lastModified())) }

    private suspend fun load(date: LocalDate, now: Instant) {
        val isToday = date == CairoTime.listDate(now)
        if (isToday && days[date] == null) statusFlow.value = ScheduleStatus.LOADING
        val result = withContext(io) {
            try {
                val body = source.load(date)
                parser.parse(body, date).also { if (it is ScheduleResult.Loaded) save(date, body, now) }
            } catch (e: IOException) {
                ScheduleResult.Failed(e.javaClass.simpleName)
            }
        }
        when (result) {
            is ScheduleResult.Loaded -> {
                days = days + (date to result.day)
                loadedIn = loadedIn + (date to CairoTime.listDate(now))
                waits -= date
                log.add("Schedule $date: ${result.day.items.size} programmes")
            }
            ScheduleResult.NotPublished -> {
                waits[date] = Wait(0, now + NOT_PUBLISHED_WAIT)
                if (isToday) statusFlow.value = ScheduleStatus.NOT_PUBLISHED
                log.add("Schedule $date: not published yet")
            }
            is ScheduleResult.Failed -> {
                val failures = (waits[date]?.failures ?: 0) + 1
                waits[date] = Wait(failures, now + FAILURE_WAITS[(failures - 1).coerceAtMost(FAILURE_WAITS.lastIndex)])
                if (isToday) statusFlow.value = ScheduleStatus.NOT_AVAILABLE
                log.add("Schedule $date failed: ${result.reason}")
            }
        }
    }

    /** Yesterday's list is kept for the part of the dial before one in the morning. */
    private fun savedDays(listDate: LocalDate): Map<LocalDate, ProgrammeDay> {
        folder.listFiles().orEmpty().forEach { file ->
            val date = runCatching { LocalDate.parse(file.nameWithoutExtension) }.getOrNull()
            if (date == null || date < listDate.minusDays(1)) file.delete()
        }
        return (-1L..1L).map(listDate::plusDays).mapNotNull { days[it] ?: readSaved(it) }.associateBy { it.listDate }
    }

    private fun readSaved(date: LocalDate): ProgrammeDay? {
        val file = file(date)
        if (!file.exists()) return null
        val result = parser.parse(file.readText(), date)
        if (result !is ScheduleResult.Loaded) file.delete() // the car lost power while it was written
        return (result as? ScheduleResult.Loaded)?.day
    }

    private fun save(date: LocalDate, body: String, now: Instant) {
        folder.mkdirs()
        val fresh = File(folder, "$date.tmp")
        fresh.writeText(body)
        fresh.setLastModified(now.toEpochMilli())
        fresh.renameTo(file(date)) // never a half-written list
    }

    private fun file(date: LocalDate) = File(folder, "$date.json")

    private companion object {
        val FAILURE_WAITS = listOf(1L, 5L, 15L, 60L).map(Duration::ofMinutes)
        val NOT_PUBLISHED_WAIT: Duration = Duration.ofMinutes(60)
        val OFFLINE_WAIT: Duration = Duration.ofMinutes(1)
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.schedule.ScheduleApiTest" --tests "app.quranradio.schedule.ScheduleRepositoryTest"
```

Expected: `BUILD SUCCESSFUL`, 15 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/schedule/ScheduleApiTest.kt \
  app/src/test/kotlin/app/quranradio/schedule/ScheduleRepositoryTest.kt \
  app/src/main/kotlin/app/quranradio/schedule/ScheduleApi.kt \
  app/src/main/kotlin/app/quranradio/schedule/ScheduleRepository.kt
git commit -m "Load and keep the schedule"
```

## Phase 4: a radio for the car

At the end a signed app plays in the background, starts with the car, and shows its event log on a plain screen.
This is enough to try every open question in the car before any interface is built.

### Task 14: Boot rules

The decision only.
It starts the radio.
Since version 0.2.0 it also opens the main screen, see [Changes after the first drive](#changes-after-the-first-drive).
The receiver follows in Task 15.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/boot/BootStart.kt`
- Test: `app/src/test/kotlin/app/quranradio/boot/BootStartTest.kt`

**Interfaces:**

- Consumes: `RadioStore` (Task 10), `EventLog` (4).
- Produces:

```kotlin
enum class BootTrigger { LOCKED_BOOT_COMPLETED, BOOT_COMPLETED, WIDGET_UPDATE }
class BootStart(store: RadioStore, startWithCar: () -> Boolean, elapsedMs: () -> Long, log: EventLog, withoutRadio: () -> Unit, startRadio: () -> Unit) {
    suspend fun onTrigger(trigger: BootTrigger)
}
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/boot/BootStartTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.app.Application
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.radio.RadioStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class BootStartTest {
    private var boot: Int? = 7
    private var on = true
    private var elapsed = 20_000L
    private var starts = 0
    private var without = 0
    private val values = MemoryValues()
    private val store = RadioStore(values) { boot }
    private val bootStart = BootStart(store, { on }, { elapsed }, FakeLog(), { without++ }) { starts++ }

    private fun send(trigger: BootTrigger) = onMain { bootStart.onTrigger(trigger) }

    @Test fun theFirstTriggerStartsAndTheOthersDoNot() {
        BootTrigger.entries.forEach(::send)
        assertEquals(1, starts)
    }

    @Test fun everyTriggerIsEnough() {
        BootTrigger.entries.forEachIndexed { i, trigger ->
            boot = 100 + i
            send(trigger)
            assertEquals(i + 1, starts)
        }
    }

    @Test fun switchedOffItStartsNothingAndSaysSo() {
        send(BootTrigger.BOOT_COMPLETED)
        assertEquals(0, without)
        on = false
        boot = 8
        send(BootTrigger.BOOT_COMPLETED)
        assertEquals(1, starts)
        assertEquals(1, without)
    }

    @Test fun aTapBeforeTheTriggerCountsAsHandled() {
        onMain { store.saveBootHandled() }
        send(BootTrigger.LOCKED_BOOT_COMPLETED)
        assertEquals(0, starts)
    }

    @Test fun aWidgetUpdateCountsOnlyInTheFirstThreeMinutes() {
        elapsed = 180_000
        send(BootTrigger.WIDGET_UPDATE)
        assertEquals(0, starts)
        elapsed = 179_999
        send(BootTrigger.WIDGET_UPDATE)
        assertEquals(1, starts)
    }

    @Test fun withoutABootCountOnlyTheFirstTriggerInThisProcessCounts() {
        boot = null
        BootTrigger.entries.forEach(::send)
        assertEquals(1, starts)
    }

    @Test fun theBootIsMarkedOnTheDiskBeforeTheRadioStarts() {
        values.writable = CompletableDeferred()
        val first = mainScope.launch { bootStart.onTrigger(BootTrigger.LOCKED_BOOT_COMPLETED) }
        assertEquals(0, starts)
        send(BootTrigger.BOOT_COMPLETED) // comes while the disk is busy
        assertEquals(0, starts)
        values.writable.complete(Unit)
        onMain { first.join() }
        assertEquals(1, starts)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.boot.BootStartTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'BootStart'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/boot/BootStart.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import app.quranradio.log.EventLog
import app.quranradio.radio.RadioStore

enum class BootTrigger { LOCKED_BOOT_COMPLETED, BOOT_COMPLETED, WIDGET_UPDATE }

/** Turns the first boot trigger into one automatic start. Used only after the user is unlocked. */
class BootStart(
    private val store: RadioStore,
    private val startWithCar: () -> Boolean,
    private val elapsedMs: () -> Long,
    private val log: EventLog,
    private val withoutRadio: () -> Unit,     // the driver does not want the radio to start with the car
    private val startRadio: () -> Unit,
) {
    /** The mark is on the disk before the radio starts. Otherwise a crash could start it again and again. */
    suspend fun onTrigger(trigger: BootTrigger) {
        // The same update also arrives when a widget is placed or the app is replaced.
        if (trigger == BootTrigger.WIDGET_UPDATE && elapsedMs() >= WIDGET_WINDOW_MS) return
        log.add("Boot trigger $trigger")
        if (!startWithCar()) return withoutRadio()
        if (store.bootHandled()) return
        store.saveBootHandled()
        startRadio()
    }

    private companion object {
        const val WIDGET_WINDOW_MS = 180_000L
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.boot.BootStartTest"
```

Expected: `BUILD SUCCESSFUL`, 7 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/boot/BootStartTest.kt \
  app/src/main/kotlin/app/quranradio/boot/BootStart.kt
git commit -m "Start at most once for each boot"
```

### Task 15: Service, boot receiver and plain screen

Everything is connected by hand in `AppGraph`.
`AppGraph` takes a test player and a test source for what reaches the internet.
`TestApp` gives them to it, and `robolectric.properties` makes it the app of every test.
The graph is created on first use, never before the user is unlocked, because it opens normal storage.
Its creation does not wait for the disk: whoever decides something waits for `load()` first.
A receiver holds its broadcast meanwhile, with `holdWhile`.
The plain `MainActivity` and the short `RadioTexts` are for the car check and are replaced later.
All strings of both languages are written now, so that no later task touches these files.
The colours are there for day and for night: `values-notnight` holds the light ones, so a car that says neither gets the dark ones.
In debug builds `StrictMode` writes a line to `logcat` for disk and network use on the main thread.

**Files:**

- Create: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/values-ar/strings.xml`
- Create: `app/src/main/res/values/colors.xml`
- Create: `app/src/main/res/values-notnight/colors.xml`
- Create: `app/src/main/res/values/themes.xml`
- Create: `app/src/main/res/values-notnight/themes.xml`
- Create: `app/src/main/res/xml/network_security.xml`
- Create: `app/src/main/res/drawable/ic_play.xml`
- Create: `app/src/main/res/drawable/ic_stop.xml`
- Create: `app/src/main/res/drawable/ic_radio.xml`
- Create: `app/src/main/res/drawable/ic_launcher.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/kotlin/app/quranradio/Clocks.kt`
- Create: `app/src/main/kotlin/app/quranradio/Broadcasts.kt`
- Create: `app/src/main/kotlin/app/quranradio/AppGraph.kt`
- Create: `app/src/main/kotlin/app/quranradio/QuranRadioApp.kt`
- Create: `app/src/main/kotlin/app/quranradio/text/RadioTexts.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/RadioService.kt`
- Create: `app/src/main/kotlin/app/quranradio/radio/StopReceiver.kt`
- Create: `app/src/main/kotlin/app/quranradio/boot/BootReceiver.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt`
- Test: `app/src/test/kotlin/app/quranradio/TestApp.kt`
- Test: `app/src/test/resources/robolectric.properties`
- Test: `app/src/test/kotlin/app/quranradio/radio/RadioServiceTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/boot/BootReceiverTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/AppGraphTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ManifestTest.kt`

**Interfaces:**

- Consumes: Everything from Tasks 2 to 14.
- Produces:

```kotlin
class Clocks(val elapsedMs: () -> Long, val now: () -> Instant, val zone: () -> ZoneId)
class AppGraph(context: Context, testPlayer: StreamPlayer? = null, testSchedule: ScheduleSource? = null) {
    val clocks: Clocks; val log: EventLog; val store: RadioStore; val schedule: ScheduleRepository
    val controller: RadioController; val bootStart: BootStart
    val screenOpen: MutableStateFlow<Boolean>; val clockChanges: MutableStateFlow<Int>
    fun texts(): RadioTexts; fun redrawWidgets(): Job
    fun start(); suspend fun load(); fun whenLoaded(work: suspend () -> Unit): Job
}
open class QuranRadioApp : Application() { protected open fun newGraph(): AppGraph }
// Test helpers: class SilentPlayer : StreamPlayer; open class TestApp : QuranRadioApp() { val player: SilentPlayer }
val Context.graph: AppGraph
fun BroadcastReceiver.holdWhile(graph: AppGraph, work: suspend AppGraph.() -> Unit)
class RadioService : Service() {
    companion object {
        fun play(context: Context, kind: StartKind)
        fun playIntent(context: Context): PendingIntent
        fun stopIntent(context: Context): PendingIntent
    }
}
class StopReceiver : BroadcastReceiver()
class BootReceiver : BroadcastReceiver()
class RadioTexts { val appName: String; val play: String; val stop: String; fun offersPlay(state: RadioState): Boolean; fun state(state: RadioState): String }
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/TestApp.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import app.quranradio.radio.StreamPlayer
import app.quranradio.radio.StreamSource
import java.io.IOException

class SilentPlayer : StreamPlayer {
    val calls = mutableListOf<String>()
    override fun connect(source: StreamSource) { calls += "connect" }
    override fun setMuted(muted: Boolean) { calls += "mute $muted" }
    override fun disconnect() { calls += "disconnect" }
}

/** The real app without the two parts that reach the internet. robolectric.properties gives it to every test. */
open class TestApp : QuranRadioApp() {
    val player = SilentPlayer()

    override fun newGraph() = AppGraph(this, player, { throw IOException("no internet") })
}
```

Create `app/src/test/resources/robolectric.properties`:

```properties
# SPDX-License-Identifier: GPL-3.0-only
application=app.quranradio.TestApp
```

Create `app/src/test/kotlin/app/quranradio/radio/RadioServiceTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Notification
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.testContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole app without a network, so nothing reaches the live streams. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class RadioServiceTest {
    private val context = testContext()
    private val service = Robolectric.buildService(RadioService::class.java)
    private val controller get() = context.graph.controller

    @Before fun goOffline() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        val connectivity = shadowOf(context.getSystemService(android.net.ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        service.create()
    }

    @After fun stopRadio() = controller.stop()

    private fun start(intent: Intent?) = service.get().onStartCommand(intent, 0, 1).also { settle() }

    /** The saved values are read and written on another thread. */
    private fun settle() = onMain {
        context.graph.load()
        context.graph.store.saveBootHandled() // waits in line behind every earlier write
    }

    private fun play() = start(shadowOf(RadioService.playIntent(context)).savedIntent)

    private fun notification(): Notification = shadowOf(service.get()).lastForegroundNotification

    @Test fun playGoesToTheForegroundAndWaitsForInternet() {
        assertEquals(android.app.Service.START_STICKY, play())
        assertEquals(Phase.WAITING_FOR_INTERNET, controller.state.value.phase)
        assertEquals("Waiting for internet", notification().extras.getString(Notification.EXTRA_TEXT))
        assertEquals(listOf("Stop"), notification().actions.map { it.title })
    }

    /** The music plays before the internet comes, so the player is never opened. */
    private fun yieldToCarPlay() {
        play()
        controller.dispatch(RadioEvent.SessionsChanged(FakeRadio.access(carPlayPlaying = true)))
        controller.dispatch(RadioEvent.NetworkAvailable)
        assertEquals(Phase.YIELDED, controller.state.value.phase)
    }

    @Test fun whileWaitingForCarPlayTheNotificationOffersPlayAndStop() {
        yieldToCarPlay()
        assertEquals(listOf("Play", "Stop"), notification().actions.map { it.title })
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun theRadiosOwnMediaSessionIsOffWhileItWaits() {
        play()
        assertFalse(service.get().session.isActive)
        controller.stop()
        yieldToCarPlay()
        assertFalse("a pause key must reach CarPlay", service.get().session.isActive)
    }

    @Test fun stopLeavesTheForegroundAndEnds() {
        play()
        context.sendBroadcast(shadowOf(RadioService.stopIntent(context)).savedIntent)
        shadowOf(Looper.getMainLooper()).idle()
        settle()
        assertEquals(Phase.STOPPED, controller.state.value.phase)
        assertTrue(shadowOf(service.get()).isForegroundStopped)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun aRestartInTheSameBootStartsAutomatically() {
        onMain {
            context.graph.load()
            context.graph.store.saveStart()
        }
        start(null)
        assertTrue(controller.state.value.wanted)
        assertEquals(StartKind.AUTOMATIC, controller.state.value.start)
    }

    @Test fun aRestartAfterAnEarlierBootEnds() {
        onMain {
            context.graph.load()
            context.graph.store.saveStart()
        }
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 8)
        start(null)
        assertFalse(controller.state.value.wanted)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun playAndStopAreDifferentIntents() {
        assertTrue(shadowOf(RadioService.playIntent(context)).isForegroundService)
        assertTrue(shadowOf(RadioService.stopIntent(context)).isBroadcast)
        assertNotNull(shadowOf(RadioService.stopIntent(context)).savedIntent.component)
    }

    /** The service must be in the foreground at once, but it knows nothing yet. */
    @Test fun nothingIsDecidedBeforeTheSavedValuesAreKnown() {
        onMain {
            context.graph.load()
            context.graph.store.saveStart()
        }
        service.get().onStartCommand(null, 0, 1)
        assertNotNull(notification())
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        settle()
        assertTrue(controller.state.value.wanted)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/boot/BootReceiverTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.os.UserManager
import android.provider.Settings
import app.quranradio.eventually
import app.quranradio.radio.RadioService
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class BootReceiverTest {
    private val context = testContext()
    private val users = shadowOf(context.getSystemService(UserManager::class.java))

    @Before fun setBootCount() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
    }

    private fun send(action: String) {
        context.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun startedService() = shadowOf(context as Application).nextStartedService?.component?.className

    /** The saved values are read on another thread first. */
    private fun assertTheRadioStarts() {
        var started: String? = null
        eventually { startedService().also { started = it } != null }
        assertEquals(RadioService::class.java.name, started)
    }

    @Test fun anUnlockedUserStartsAtOnceAndOnlyOnce() {
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTheRadioStarts()
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull(startedService())
    }

    /** The radio starts in the background. The car's own screen or CarPlay stays in front. */
    @Test fun noScreenEverOpensByItself() {
        listOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED).forEach {
            BootReceiver().onReceive(context, Intent(it))
        }
        assertTheRadioStarts()
        assertNull(shadowOf(context as Application).nextStartedActivity)
    }

    @Test fun aLockedUserStartsAfterTheUnlock() {
        users.setUserUnlocked(false)
        BootReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertNull(startedService())
        users.setUserUnlocked(true)
        send(Intent.ACTION_USER_UNLOCKED)
        assertTheRadioStarts()
    }

    @Test fun nothingTouchesNormalStorageBeforeTheUnlock() {
        users.setUserUnlocked(false)
        BootReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(emptyList<String>(), context.filesDir.walk().filter { it.isFile }.map { it.name }.toList())
    }

    @Test fun otherBroadcastsAreIgnored() {
        BootReceiver().onReceive(context, Intent(Intent.ACTION_TIME_TICK))
        assertNull(startedService())
    }
}
```

Create `app/src/test/kotlin/app/quranradio/AppGraphTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.app.AlarmManager
import android.app.job.JobScheduler
import android.content.Intent
import android.location.LocationManager
import android.net.ConnectivityManager
import android.os.Looper
import android.os.StrictMode
import app.quranradio.radio.Phase
import app.quranradio.radio.StartKind
import app.quranradio.schedule.CairoTime
import java.io.File
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AppGraphTest {
    private val context = testContext()

    @Test fun aClockThatIsSetLateIsNoticed() {
        val before = context.graph.clockChanges.value
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        context.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(before + 2, context.graph.clockChanges.value)
    }

    @Test fun savedProgrammesAreReadWhileTheRadioWaitsForInternet() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        val date = CairoTime.listDate(Instant.now())
        File(context.filesDir, "schedule").mkdirs()
        File(context.filesDir, "schedule/$date.json").writeText(
            """{"isSuccess":true,"data":[{"day":"$date","fromTime":"01:00 AM","toTime":"12:59 AM","title":"أ"}]}"""
        )
        onMain {
            context.graph.load()
            context.graph.controller.play(StartKind.AUTOMATIC)
        }
        assertEquals(Phase.WAITING_FOR_INTERNET, context.graph.controller.state.value.phase)
        val until = System.nanoTime() + 5_000_000_000 // the file is read on another thread
        while (context.graph.schedule.today.value == null && System.nanoTime() < until) {
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("أ", context.graph.schedule.today.value?.items?.single()?.title)
        context.graph.controller.stop()
    }

    /** Also not while the graph is made: the saved values are read on another thread. */
    @Test fun theAppDoesNoDiskWorkOnTheMainThread() {
        assertTrue("debug builds watch for it", StrictMode.getThreadPolicy().toString() != StrictMode.ThreadPolicy.LAX.toString())
        val found = mutableListOf<String>()
        val rules = StrictMode.getThreadPolicy()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork()
                .penaltyListener({ it.run() }) { found += it.stackTraceToString() }.build()
        )
        try {
            val graph = context.graph
            onMain { graph.load() }
            graph.log.add("a line")
            graph.schedule.nextCheck(Instant.now())
            onMain { graph.controller.play(StartKind.AUTOMATIC) }
            shadowOf(Looper.getMainLooper()).idle()
            graph.controller.stop()
        } finally {
            StrictMode.setThreadPolicy(rules)
        }
        assertEquals(emptyList<String>(), found.filter { "app.quranradio" in it })
    }

    /** The budget of a stopped radio: nothing of this app may go on working. */
    @Test fun aStoppedRadioLeavesNothingRunning() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        onMain {
            context.graph.load()
            context.graph.controller.play(StartKind.AUTOMATIC)
        }
        assertEquals("while it runs it listens to the network", 1, connectivity.networkCallbacks.size)
        context.graph.controller.stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(connectivity.networkCallbacks.isEmpty())
        assertTrue(shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.isEmpty())
        assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
        val sensors = shadowOf(context.getSystemService(LocationManager::class.java))
        assertTrue(sensors.getLocationUpdateListeners(LocationManager.GPS_PROVIDER).isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5)) // Media3 lets its locks go a second later
        eventually { shadowOf(Looper.getMainLooper()).nextScheduledTaskTime == Duration.ZERO } // a timer would stay
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ManifestTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.Manifest
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import app.quranradio.audio.SessionAccessService
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ManifestTest {
    private val context = testContext()

    @Test fun theAppAsksForTheseRightsAndNoOthers() {
        val asked = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            .filterNot { it.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") } // added by AndroidX for itself
        assertEquals(
            setOf(
                Manifest.permission.INTERNET, Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.WAKE_LOCK, Manifest.permission.FOREGROUND_SERVICE,
                "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                Manifest.permission.RECEIVE_BOOT_COMPLETED,
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
            ),
            asked.toSet(),
        )
    }

    @Test fun noBackupAndOnlyAndroidMayBindTheListener() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        val listener = context.packageManager.getServiceInfo(ComponentName(context, SessionAccessService::class.java), 0)
        assertEquals(Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE, listener.permission)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.RadioServiceTest" --tests "app.quranradio.boot.BootReceiverTest" --tests "app.quranradio.AppGraphTest" --tests "app.quranradio.ManifestTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'graph'` among the errors.

- [ ] **Step 3: Write the resources**

Create `app/src/main/res/values/strings.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <string name="app_name">Quran Radio</string>
    <string name="state_stopped">Stopped</string>
    <string name="state_gave_way_carplay">Stopped for CarPlay music</string>
    <string name="state_gave_way_other">Stopped for another app</string>
    <string name="state_yielded">Waiting for CarPlay music to end</string>
    <string name="state_pause_failed">Pause CarPlay music first</string>
    <string name="state_paused">Paused for a moment</string>
    <string name="state_waiting_internet">Waiting for internet</string>
    <string name="state_waiting_quiet">Waiting for other sound to end</string>
    <string name="state_pausing_carplay">Pausing CarPlay music</string>
    <string name="state_paused_call">Paused for a call or assistant</string>
    <string name="state_paused_directions">Paused for directions</string>
    <string name="state_retrying">No sound from the station. Trying again</string>
    <string name="state_connecting">Connecting</string>
    <string name="state_live">Live</string>
    <string name="short_gave_way_carplay">Stopped for CarPlay</string>
    <string name="short_gave_way_other">Stopped for another app</string>
    <string name="short_yielded">Waiting for CarPlay</string>
    <string name="short_pause_failed">Pause CarPlay first</string>
    <string name="short_waiting_quiet">Waiting for silence</string>
    <string name="short_pausing_carplay">Pausing CarPlay</string>
    <string name="short_paused_call">Paused for a call</string>
    <string name="short_paused_directions">Paused for directions</string>
    <string name="short_retrying">Trying again</string>
    <string name="comes_back">The radio comes back by itself</string>
    <string name="play">Play</string>
    <string name="stop">Stop</string>
    <string name="stay_stopped">Stay stopped</string>
    <string name="official_stream">Official stream</string>
    <string name="relay_stream">Relay stream</string>
    <string name="scheduled_now">Scheduled now</string>
    <string name="scheduled">Scheduled</string>
    <string name="time_left">%1$s left</string>
    <string name="next_programme">Next programme</string>
    <string name="next">Next</string>
    <string name="now">Now</string>
    <string name="today">Today</string>
    <string name="from_schedule">From the broadcaster\'s schedule</string>
    <string name="schedule_loading">Loading the schedule</string>
    <string name="schedule_not_available">Schedule not available</string>
    <string name="schedule_not_published">The broadcaster has not published this day yet</string>
    <string name="no_programme">No programme listed for this time</string>
    <string name="adhan_cairo">Adhan at Cairo\'s time, not yours</string>
    <string name="next_prayer">Next prayer</string>
    <string name="time_until">in %1$s</string>
    <string name="show_prayer_times">Show prayer times</string>
    <string name="prayer_times">Prayer times</string>
    <string name="open_for_prayer_times">Open the app to show prayer times</string>
    <string name="finding_position">Finding the car\'s position</string>
    <string name="position_not_available">Position not available</string>
    <string name="fajr">Fajr</string>
    <string name="sunrise">Sunrise</string>
    <string name="dhuhr">Dhuhr</string>
    <string name="asr">Asr</string>
    <string name="maghrib">Maghrib</string>
    <string name="isha">Isha</string>
    <string name="about_data">about %1$s</string>
    <string name="about_month">About %1$s this month</string>
    <string name="settings">Settings</string>
    <string name="start_with_car">Start with the car</string>
    <string name="resume_after_carplay">Resume after CarPlay music</string>
    <string name="steady_volume">Steady volume</string>
    <string name="language">Language</string>
    <string name="same_as_car">Same as the car</string>
    <string name="appearance">Appearance</string>
    <string name="looks_as_car">Same as the car</string>
    <string name="light">Light</string>
    <string name="dark">Dark</string>
    <string name="prayer_method">Prayer time method</string>
    <string name="automatic">Automatic</string>
    <string name="umm_al_qura">Umm al-Qura</string>
    <string name="egyptian">Egyptian</string>
    <string name="muslim_world_league">Muslim World League</string>
    <string name="notification_access">Notification access</string>
    <string name="on">On</string>
    <string name="off">Off</string>
    <string name="open_car_settings">Open the car\'s settings</string>
    <string name="access_why">Lets the radio see whether CarPlay is playing. It reads no notifications</string>
    <string name="access_without">Without it, the radio stops when CarPlay takes the sound, and one tap brings it back</string>
    <string name="event_log">Event log</string>
    <string name="show">Show</string>
    <string name="clear">Clear</string>
    <string name="about">About</string>
    <string name="about_value">Version, event log</string>
    <string name="hijri_note">The Hijri date is calculated and can differ by a day</string>
    <string name="widget_wide_name">On air</string>
    <string name="back">Back</string>
    <string name="version">Version %1$s</string>
    <string name="access_command">If the car has no such page, run this over ADB</string>
    <string name="sources">Sound and schedule: the Quran radio in Cairo, misrquran.gov.eg</string>
    <string name="unofficial">Unofficial app, not connected to the broadcaster</string>
    <string name="free_software">Free software under the GNU General Public License, version 3. It comes with no warranty</string>
    <string name="source_code">Source code: %1$s</string>
    <string name="licences">Also inside: AndroidX, Media3, Kotlin, coroutines, kotlinx-datetime, Okio, Guava and JSpecify (Apache 2.0), adhan2 (MIT), Protocol Buffers (BSD), IBM Plex Sans Arabic (OFL 1.1)</string>
    <string name="update_available">Update available</string>
    <string name="up_to_date">Up to date</string>
    <string name="never_checked">Not checked for updates yet</string>
    <string name="checking">Checking for updates</string>
    <string name="check_failed">Could not check for updates</string>
    <string name="check_internet">Check the internet connection</string>
    <string name="check_now">Check now</string>
    <string name="update_to">Update %1$s available</string>
    <string name="from_github">%1$s from GitHub</string>
    <string name="download">Download</string>
    <string name="downloading">Downloading %1$s</string>
    <string name="progress">%1$s of %2$s</string>
    <string name="cancel">Cancel</string>
    <string name="download_broke">The download did not finish</string>
    <string name="file_refused">Update %1$s was refused</string>
    <string name="file_deleted">The file was not right and was deleted</string>
    <string name="no_space">Not enough space in the car</string>
    <string name="update_ready">Version %1$s is ready</string>
    <string name="install_when_parked">Install when parked</string>
    <string name="install">Install</string>
    <string name="installing">Installing %1$s</string>
    <string name="confirm_on_screen">Confirm on the car\'s screen</string>
    <string name="not_installed">Version %1$s was not installed</string>
    <string name="car_blocks_installing">The car does not let this app install</string>
    <string name="car_refused">The car refused the file</string>
    <string name="allow_installing">Allow this app to install in the car\'s settings, then tap Install again</string>
    <string name="sources_and_licences">Sources and licences</string>
    <string name="last_position">Last position: %1$s</string>
    <string name="hours_minutes">%1$s %2$s</string>
    <string name="megabytes">%1$s MB</string>
    <string name="gigabytes">%1$s GB</string>
    <plurals name="minutes">
        <item quantity="one">%1$s min</item>
        <item quantity="other">%1$s min</item>
    </plurals>
    <plurals name="minutes_after">
        <item quantity="one">%1$s min</item>
        <item quantity="other">%1$s min</item>
    </plurals>
    <plurals name="hours">
        <item quantity="one">%1$s h</item>
        <item quantity="other">%1$s h</item>
    </plurals>
    <plurals name="hours_after">
        <item quantity="one">%1$s h</item>
        <item quantity="other">%1$s h</item>
    </plurals>
    <string-array name="hijri_months">
        <item>Muharram</item>
        <item>Safar</item>
        <item>Rabi al-Awwal</item>
        <item>Rabi al-Thani</item>
        <item>Jumada al-Ula</item>
        <item>Jumada al-Akhirah</item>
        <item>Rajab</item>
        <item>Shaban</item>
        <item>Ramadan</item>
        <item>Shawwal</item>
        <item>Dhu al-Qadah</item>
        <item>Dhu al-Hijjah</item>
    </string-array>
</resources>
```

Create `app/src/main/res/values-ar/strings.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <string name="app_name">إذاعة القرآن الكريم</string>
    <string name="state_stopped">متوقف</string>
    <string name="state_gave_way_carplay">توقّف لأن CarPlay يشغّل الصوت</string>
    <string name="state_gave_way_other">توقّف لأن تطبيقًا آخر يستخدم الصوت</string>
    <string name="state_yielded">في انتظار انتهاء موسيقى CarPlay</string>
    <string name="state_pause_failed">أوقف موسيقى CarPlay أولًا</string>
    <string name="state_paused">توقّف مؤقت</string>
    <string name="state_waiting_internet">في انتظار الإنترنت</string>
    <string name="state_waiting_quiet">في انتظار انتهاء صوت آخر</string>
    <string name="state_pausing_carplay">جارٍ إيقاف موسيقى CarPlay</string>
    <string name="state_paused_call">توقّف مؤقت لمكالمة أو مساعد صوتي</string>
    <string name="state_paused_directions">توقّف مؤقت لإرشادات الطريق</string>
    <string name="state_retrying">لا يصل البث. جارٍ المحاولة مرة أخرى</string>
    <string name="state_connecting">جارٍ الاتصال</string>
    <string name="state_live">مباشر</string>
    <string name="short_gave_way_carplay">توقّف لأجل CarPlay</string>
    <string name="short_gave_way_other">توقّف لتطبيق آخر</string>
    <string name="short_yielded">في انتظار CarPlay</string>
    <string name="short_pause_failed">أوقف CarPlay أولًا</string>
    <string name="short_waiting_quiet">في انتظار الهدوء</string>
    <string name="short_pausing_carplay">جارٍ إيقاف CarPlay</string>
    <string name="short_paused_call">توقّف لمكالمة</string>
    <string name="short_paused_directions">توقّف للإرشادات</string>
    <string name="short_retrying">محاولة أخرى</string>
    <string name="comes_back">يعود الراديو وحده بعد انتهائها</string>
    <string name="play">تشغيل</string>
    <string name="stop">إيقاف</string>
    <string name="stay_stopped">إبقاء الراديو متوقفًا</string>
    <string name="official_stream">البث الرسمي</string>
    <string name="relay_stream">البث البديل</string>
    <string name="scheduled_now">في جدول البرامج الآن</string>
    <string name="scheduled">في الجدول</string>
    <string name="time_left">باقي %1$s</string>
    <string name="next_programme">البرنامج التالي</string>
    <string name="next">التالي</string>
    <string name="now">الآن</string>
    <string name="today">برامج اليوم</string>
    <string name="from_schedule">من جدول برامج الإذاعة</string>
    <string name="schedule_loading">جارٍ تحميل جدول البرامج</string>
    <string name="schedule_not_available">جدول البرامج غير متاح</string>
    <string name="schedule_not_published">لم تنشر الإذاعة برامج هذا اليوم بعد</string>
    <string name="no_programme">لا يوجد برنامج مدرج في هذا الوقت</string>
    <string name="adhan_cairo">الأذان حسب توقيت القاهرة، وليس توقيتك</string>
    <string name="next_prayer">الصلاة التالية</string>
    <string name="time_until">بعد %1$s</string>
    <string name="show_prayer_times">عرض مواقيت الصلاة</string>
    <string name="prayer_times">مواقيت الصلاة</string>
    <string name="open_for_prayer_times">افتح التطبيق لعرض مواقيت الصلاة</string>
    <string name="finding_position">جارٍ تحديد موقع السيارة</string>
    <string name="position_not_available">الموقع غير متاح</string>
    <string name="fajr">الفجر</string>
    <string name="sunrise">الشروق</string>
    <string name="dhuhr">الظهر</string>
    <string name="asr">العصر</string>
    <string name="maghrib">المغرب</string>
    <string name="isha">العشاء</string>
    <string name="about_data">نحو %1$s</string>
    <string name="about_month">نحو %1$s هذا الشهر</string>
    <string name="settings">الإعدادات</string>
    <string name="start_with_car">التشغيل مع السيارة</string>
    <string name="resume_after_carplay">العودة بعد موسيقى CarPlay</string>
    <string name="steady_volume">تثبيت الصوت</string>
    <string name="language">اللغة</string>
    <string name="same_as_car">مثل لغة السيارة</string>
    <string name="appearance">المظهر</string>
    <string name="looks_as_car">مثل السيارة</string>
    <string name="light">فاتح</string>
    <string name="dark">داكن</string>
    <string name="prayer_method">طريقة حساب المواقيت</string>
    <string name="automatic">تلقائي</string>
    <string name="umm_al_qura">أم القرى</string>
    <string name="egyptian">الهيئة المصرية</string>
    <string name="muslim_world_league">رابطة العالم الإسلامي</string>
    <string name="notification_access">الوصول إلى الإشعارات</string>
    <string name="on">مفعّل</string>
    <string name="off">غير مفعّل</string>
    <string name="open_car_settings">فتح إعدادات السيارة</string>
    <string name="access_why">يتيح للراديو معرفة ما إذا كان CarPlay يشغّل الصوت. لا يقرأ أي إشعارات</string>
    <string name="access_without">بدونه يتوقف الراديو عندما يأخذ CarPlay الصوت، وتعيده لمسة واحدة</string>
    <string name="event_log">سجل الأحداث</string>
    <string name="show">عرض</string>
    <string name="clear">مسح</string>
    <string name="about">حول التطبيق</string>
    <string name="about_value">الإصدار وسجل الأحداث</string>
    <string name="hijri_note">التاريخ الهجري محسوب وقد يختلف يومًا</string>
    <string name="widget_wide_name">على الهواء</string>
    <string name="back">رجوع</string>
    <string name="version">الإصدار %1$s</string>
    <string name="access_command">إذا لم توجد هذه الصفحة في السيارة، فشغّل هذا الأمر عبر ADB</string>
    <string name="sources">الصوت وجدول البرامج: إذاعة القرآن الكريم من القاهرة، misrquran.gov.eg</string>
    <string name="unofficial">تطبيق غير رسمي ولا صلة له بالإذاعة</string>
    <string name="free_software">برنامج حر برخصة غنو العمومية العامة، الإصدار 3، ودون أي ضمان</string>
    <string name="source_code">الشيفرة المصدرية: %1$s</string>
    <string name="licences">يحتوي أيضًا على: AndroidX وMedia3 وKotlin وcoroutines وkotlinx-datetime وOkio وGuava وJSpecify (Apache 2.0)، وadhan2 (MIT)، وProtocol Buffers (BSD)، وIBM Plex Sans Arabic (OFL 1.1)</string>
    <string name="update_available">يتوفر تحديث</string>
    <string name="up_to_date">التطبيق محدّث</string>
    <string name="never_checked">لم يُجرَ التحقق من التحديثات بعد</string>
    <string name="checking">جارٍ التحقق من التحديثات</string>
    <string name="check_failed">تعذّر التحقق من التحديثات</string>
    <string name="check_internet">تأكد من الاتصال بالإنترنت</string>
    <string name="check_now">التحقق الآن</string>
    <string name="update_to">يتوفر تحديث %1$s</string>
    <string name="from_github">%1$s من GitHub</string>
    <string name="download">تنزيل</string>
    <string name="downloading">جارٍ تنزيل %1$s</string>
    <string name="progress">%1$s من %2$s</string>
    <string name="cancel">إلغاء</string>
    <string name="download_broke">لم يكتمل التنزيل</string>
    <string name="file_refused">رُفض التحديث %1$s</string>
    <string name="file_deleted">الملف غير صحيح وقد حُذف</string>
    <string name="no_space">لا توجد مساحة كافية في السيارة</string>
    <string name="update_ready">الإصدار %1$s جاهز</string>
    <string name="install_when_parked">ثبّت التحديث والسيارة متوقفة</string>
    <string name="install">تثبيت</string>
    <string name="installing">جارٍ تثبيت %1$s</string>
    <string name="confirm_on_screen">أكّد التثبيت على شاشة السيارة</string>
    <string name="not_installed">لم يُثبَّت الإصدار %1$s</string>
    <string name="car_blocks_installing">السيارة لا تسمح لهذا التطبيق بالتثبيت</string>
    <string name="car_refused">رفضت السيارة الملف</string>
    <string name="allow_installing">اسمح لهذا التطبيق بالتثبيت من إعدادات السيارة، ثم اضغط تثبيت مرة أخرى</string>
    <string name="sources_and_licences">المصادر والتراخيص</string>
    <string name="last_position">آخر تحديد للموقع: %1$s</string>
    <string name="hours_minutes">%1$s و%2$s</string>
    <string name="megabytes">%1$s م.ب</string>
    <string name="gigabytes">%1$s غ.ب</string>
    <plurals name="minutes">
        <item quantity="zero">%1$s دقيقة</item>
        <item quantity="one">دقيقة</item>
        <item quantity="two">دقيقتان</item>
        <item quantity="few">%1$s دقائق</item>
        <item quantity="many">%1$s دقيقة</item>
        <item quantity="other">%1$s دقيقة</item>
    </plurals>
    <!-- After "بعد" the word for two has another ending. -->
    <plurals name="minutes_after">
        <item quantity="zero">%1$s دقيقة</item>
        <item quantity="one">دقيقة</item>
        <item quantity="two">دقيقتين</item>
        <item quantity="few">%1$s دقائق</item>
        <item quantity="many">%1$s دقيقة</item>
        <item quantity="other">%1$s دقيقة</item>
    </plurals>
    <plurals name="hours">
        <item quantity="zero">%1$s ساعة</item>
        <item quantity="one">ساعة</item>
        <item quantity="two">ساعتان</item>
        <item quantity="few">%1$s ساعات</item>
        <item quantity="many">%1$s ساعة</item>
        <item quantity="other">%1$s ساعة</item>
    </plurals>
    <plurals name="hours_after">
        <item quantity="zero">%1$s ساعة</item>
        <item quantity="one">ساعة</item>
        <item quantity="two">ساعتين</item>
        <item quantity="few">%1$s ساعات</item>
        <item quantity="many">%1$s ساعة</item>
        <item quantity="other">%1$s ساعة</item>
    </plurals>
    <string-array name="hijri_months">
        <item>محرم</item>
        <item>صفر</item>
        <item>ربيع الأول</item>
        <item>ربيع الآخر</item>
        <item>جمادى الأولى</item>
        <item>جمادى الآخرة</item>
        <item>رجب</item>
        <item>شعبان</item>
        <item>رمضان</item>
        <item>شوال</item>
        <item>ذو القعدة</item>
        <item>ذو الحجة</item>
    </string-array>
</resources>
```

Create `app/src/main/res/values/colors.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <!-- Dark. -->
    <color name="night_ground">#0A1512</color>
    <color name="night_row">#12211B</color> <!-- rows, and programmes that are not on air -->
    <color name="night_small_button">#15261F</color>
    <color name="night_on_air">#24473A</color> <!-- the programme on air, and Stop on a widget -->
    <color name="night_stop">#1B3028</color>
    <color name="night_stop_line">#5C7A6D</color>
    <color name="night_text">#EAF2EC</color>
    <color name="night_second_text">#A3B8AD</color>
    <color name="night_source_text">#8FA69A</color> <!-- the line under the dial -->
    <color name="night_quiet_title">#B5C8BE</color> <!-- programmes that are not on air -->
    <color name="night_tick">#4A6257</color>
    <color name="night_sound">#66DDA8</color> <!-- live, Play, a switch that is on -->
    <color name="night_on_sound">#062016</color>
    <color name="night_time">#F0BE68</color> <!-- now, minutes left, next prayer -->
    <color name="night_on_time">#0A1512</color>
    <color name="night_switch_off">#2B4138</color>
    <color name="night_widget_ground">#0E1B16</color>

    <!-- Light. -->
    <color name="day_ground">#EDF3EF</color>
    <color name="day_row">#DFE9E3</color>
    <color name="day_small_button">#D3E1D9</color>
    <color name="day_on_air">#A3CDB8</color>
    <color name="day_stop">#FFFFFF</color>
    <color name="day_stop_line">#5F8072</color>
    <color name="day_text">#0D1F18</color>
    <color name="day_second_text">#3C5548</color>
    <color name="day_source_text">#3C5548</color>
    <color name="day_quiet_title">#2C4438</color>
    <color name="day_tick">#8FA69A</color>
    <color name="day_sound">#086B44</color>
    <color name="day_on_sound">#FFFFFF</color>
    <color name="day_time">#754400</color>
    <color name="day_on_time">#FFFFFF</color>
    <color name="day_switch_off">#B4C7BC</color>
    <color name="day_widget_ground">#F4F8F5</color>

    <!-- The ones the app uses. Dark unless the car says that it is day, see values-notnight. -->
    <color name="ground">@color/night_ground</color>
    <color name="row">@color/night_row</color>
    <color name="small_button">@color/night_small_button</color>
    <color name="on_air">@color/night_on_air</color>
    <color name="stop">@color/night_stop</color>
    <color name="stop_line">@color/night_stop_line</color>
    <color name="text">@color/night_text</color>
    <color name="second_text">@color/night_second_text</color>
    <color name="source_text">@color/night_source_text</color>
    <color name="quiet_title">@color/night_quiet_title</color>
    <color name="tick">@color/night_tick</color>
    <color name="sound">@color/night_sound</color>
    <color name="on_sound">@color/night_on_sound</color>
    <color name="time">@color/night_time</color>
    <color name="on_time">@color/night_on_time</color>
    <color name="switch_off">@color/night_switch_off</color>
    <color name="widget_ground">@color/night_widget_ground</color>
</resources>
```

Create `app/src/main/res/values-notnight/colors.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <color name="ground">@color/day_ground</color>
    <color name="row">@color/day_row</color>
    <color name="small_button">@color/day_small_button</color>
    <color name="on_air">@color/day_on_air</color>
    <color name="stop">@color/day_stop</color>
    <color name="stop_line">@color/day_stop_line</color>
    <color name="text">@color/day_text</color>
    <color name="second_text">@color/day_second_text</color>
    <color name="source_text">@color/day_source_text</color>
    <color name="quiet_title">@color/day_quiet_title</color>
    <color name="tick">@color/day_tick</color>
    <color name="sound">@color/day_sound</color>
    <color name="on_sound">@color/day_on_sound</color>
    <color name="time">@color/day_time</color>
    <color name="on_time">@color/day_on_time</color>
    <color name="switch_off">@color/day_switch_off</color>
    <color name="widget_ground">@color/day_widget_ground</color>
</resources>
```

Create `app/src/main/res/values/themes.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <!-- The window has the right colour before the first frame, so nothing flashes at night. -->
    <style name="Theme.QuranRadio" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@color/ground</item>
        <item name="android:statusBarColor">@color/ground</item>
        <item name="android:navigationBarColor">@color/ground</item>
    </style>
</resources>
```

Create `app/src/main/res/values-notnight/themes.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <style name="Theme.QuranRadio" parent="android:Theme.Material.Light.NoActionBar">
        <item name="android:windowBackground">@color/ground</item>
        <item name="android:statusBarColor">@color/ground</item>
        <item name="android:navigationBarColor">@color/ground</item>
        <item name="android:windowLightStatusBar">true</item>
        <item name="android:windowLightNavigationBar">true</item>
    </style>
</resources>
```

Create `app/src/main/res/xml/network_security.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<network-security-config>
    <base-config cleartextTrafficPermitted="false" />
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="true">radiojar.com</domain>
    </domain-config>
</network-security-config>
```

Create `app/src/main/res/drawable/ic_play.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M8,6v12l10,-6z"
        android:strokeColor="#FFFFFFFF"
        android:strokeLineJoin="round"
        android:strokeWidth="2" />
</vector>
```

Create `app/src/main/res/drawable/ic_stop.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M7,7h10v10H7z"
        android:strokeColor="#FFFFFFFF"
        android:strokeLineJoin="round"
        android:strokeWidth="2" />
</vector>
```

Create `app/src/main/res/drawable/ic_radio.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M4,9h16v11H4zM17,3l1,2l-9,4H5z" />
</vector>
```

Create `app/src/main/res/drawable/ic_launcher.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape>
            <solid android:color="@color/night_on_air" />
            <corners android:radius="20dp" />
        </shape>
    </item>
    <item
        android:width="60dp"
        android:height="60dp"
        android:drawable="@drawable/ic_radio"
        android:gravity="center" />
</layer-list>
```

- [ ] **Step 4: Replace the manifest**

Replace `app/src/main/AndroidManifest.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <!-- Asked for only when the driver wants prayer times. -->
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-feature
        android:name="android.hardware.location.gps"
        android:required="false" />

    <application
        android:name=".QuranRadioApp"
        android:allowBackup="false"
        android:icon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:networkSecurityConfig="@xml/network_security"
        android:supportsRtl="true"
        android:theme="@style/Theme.QuranRadio">

        <activity
            android:name=".ui.MainActivity"
            android:configChanges="uiMode"
            android:exported="true"
            android:launchMode="singleTask">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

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
        <receiver
            android:name=".radio.StopReceiver"
            android:exported="false" />
    </application>
</manifest>
```

- [ ] **Step 5: Write the graph and the application class**

Create `app/src/main/kotlin/app/quranradio/Clocks.kt`:

```kotlin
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
```

Create `app/src/main/kotlin/app/quranradio/Broadcasts.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.BroadcastReceiver

/**
 * Does this work after the saved values are loaded, and holds the broadcast until it is done.
 * Otherwise Android may end the process as soon as onReceive returns.
 */
fun BroadcastReceiver.holdWhile(graph: AppGraph, work: suspend AppGraph.() -> Unit) {
    val held: BroadcastReceiver.PendingResult? = goAsync() // null when a test calls the receiver itself
    graph.whenLoaded {
        try {
            graph.work()
        } finally {
            held?.finish()
        }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/AppGraph.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.quranradio.audio.AndroidCarSound
import app.quranradio.audio.AndroidFocusGate
import app.quranradio.audio.AndroidSessionWatch
import app.quranradio.audio.AndroidVoiceWatch
import app.quranradio.boot.BootStart
import app.quranradio.log.EventLog
import app.quranradio.log.FileEventLog
import app.quranradio.radio.AndroidNetworkWatch
import app.quranradio.radio.HandlerTimers
import app.quranradio.radio.Media3StreamPlayer
import app.quranradio.radio.RadioController
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.RadioService
import app.quranradio.radio.RadioStore
import app.quranradio.radio.StartKind
import app.quranradio.radio.StreamPlayer
import app.quranradio.schedule.ScheduleApi
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleSource
import app.quranradio.schedule.StoredScheduleRepository
import app.quranradio.storage.savedValues
import app.quranradio.text.RadioTexts
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Connects every part by hand. Created only after the user is unlocked. A test replaces what reaches the internet. */
class AppGraph(
    private val context: Context,
    testPlayer: StreamPlayer? = null,
    testSchedule: ScheduleSource? = null,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val buildDay = LocalDate.ofEpochDay(BuildConfig.BUILD_EPOCH_DAY)

    // The usual folder, by name: asking Android for it looks at the disk on this thread.
    private val files = File(context.dataDir, "files")

    val clocks = Clocks(SystemClock::elapsedRealtime, Instant::now, ZoneId::systemDefault)
    val log: EventLog = FileEventLog(File(files, "events.log"), LocalDateTime::now)
    val store = RadioStore(savedValues(context, "radio")) { RadioStore.bootCount(context.contentResolver) }
    val schedule: ScheduleRepository = StoredScheduleRepository(
        folder = File(files, "schedule"),
        source = testSchedule ?: ScheduleApi(addBytes = {}),
        online = { connectivity.activeNetwork != null },
        log = log,
    )
    val controller: RadioController = RadioController(
        player = testPlayer ?: Media3StreamPlayer(context, steadyVolume = { true }, addBytes = {}, ::emit),
        focus = AndroidFocusGate(audio, handler, ::emit),
        sessions = AndroidSessionWatch(context, handler, clocks.elapsedMs, ::emit),
        voices = AndroidVoiceWatch(audio, handler, ::emit),
        network = AndroidNetworkWatch(connectivity, handler, onWifi = {}, ::emit),
        timers = HandlerTimers(handler, ::emit),
        sound = AndroidCarSound(audio),
        store = store,
        log = log,
        elapsedMs = clocks.elapsedMs,
        resumeAfterCarPlay = { true },
        scope = scope,
    )
    val bootStart = BootStart(
        store = store,
        startWithCar = { true },
        elapsedMs = clocks.elapsedMs,
        log = log,
        withoutRadio = {},
        startRadio = { RadioService.play(context, StartKind.AUTOMATIC) },
    )

    private lateinit var loading: Job

    /** Set by the activity while it can be seen. */
    val screenOpen = MutableStateFlow(false)

    /** Counts how often the car's clock or zone was set. */
    val clockChanges = MutableStateFlow(0)

    private fun emit(event: RadioEvent) = controller.dispatch(event)

    fun texts(): RadioTexts = RadioTexts.of(context)

    /** Waits until everything that was saved is in memory. Nothing may be decided or drawn before. */
    suspend fun load() = loading.join()

    fun whenLoaded(work: suspend () -> Unit): Job = scope.launch {
        load()
        work()
    }

    /** There are no widgets yet. Task 25 draws them here. */
    fun redrawWidgets(): Job = whenLoaded {}

    /** Called once, right after the creation. The disk is read on other threads. */
    fun start() {
        loading = scope.launch {
            store.load()
        }
        watchClock()
        whenLoaded { keepSchedule() }
    }

    /**
     * Works only while the radio is wanted or the screen is open.
     * While the radio waits for internet it reads the saved lists once and then rests.
     */
    private suspend fun keepSchedule() {
        combine(controller.state, screenOpen, clockChanges) { radio, open, changes ->
            Triple(radio.wanted || open, radio.online || open, changes)
        }
            .distinctUntilChanged()
            .collectLatest { (needed, repeat, _) ->
                while (needed && clockIsSet()) {
                    schedule.refreshIfDue(clocks.now())
                    if (!repeat) break
                    delay(until(schedule.nextCheck(clocks.now())))
                }
            }
    }

    /** The car may set its clock long after the boot, so everything that waits for a time looks again. */
    private fun watchClock() {
        val changed = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                clockChanges.value++
            }
        }
        val actions = IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) }
        context.registerReceiver(changed, actions) // only Android can send these
    }

    /** A clock earlier than the day this app was built is not set yet. */
    private fun clockIsSet() = !clocks.now().atZone(clocks.zone()).toLocalDate().isBefore(buildDay)

    private fun until(at: Instant): Long = Duration.between(clocks.now(), at).toMillis().coerceAtLeast(1_000)
}
```

Create `app/src/main/kotlin/app/quranradio/QuranRadioApp.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.StrictMode
import android.os.UserManager

open class QuranRadioApp : Application() {
    /** A test puts a silent player into it. */
    protected open fun newGraph() = AppGraph(this)

    /** Not touched before the user is unlocked, because it needs normal storage. */
    val graph: AppGraph by lazy { newGraph().also(AppGraph::start) }

    private val unlocked get() = getSystemService(UserManager::class.java).isUserUnlocked

    /** The language, and day or night, that the widgets were drawn for. */
    private val shown = Configuration()

    override fun onCreate() {
        super.onCreate()
        shown.setTo(resources.configuration)
        if (BuildConfig.DEBUG) logSlowWork()
        // Corrects a state that a killed process left on the widgets.
        if (unlocked) graph.redrawWidgets()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val changed = shown.updateFrom(newConfig)
        val matters = changed and (ActivityInfo.CONFIG_UI_MODE or ActivityInfo.CONFIG_LOCALE) != 0
        if (matters && unlocked) graph.redrawWidgets()
    }

    /** Adds to Android's own rules: the log names all disk and network use on the main thread. */
    private fun logSlowWork() = StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder(StrictMode.getThreadPolicy())
            .detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build()
    )
}

val Context.graph: AppGraph get() = (applicationContext as QuranRadioApp).graph
```

Create `app/src/main/kotlin/app/quranradio/text/RadioTexts.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.text

import android.content.Context
import app.quranradio.R
import app.quranradio.radio.EndReason
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState

/** The texts of the notification. Task 23 adds the app's own language and all other texts. */
class RadioTexts private constructor(val context: Context) {
    operator fun get(id: Int): String = context.getString(id)

    val appName get() = this[R.string.app_name]
    val play get() = this[R.string.play]
    val stop get() = this[R.string.stop]

    /** The large button is Play when the radio is not wanted, and while it waits for CarPlay music. */
    fun offersPlay(state: RadioState) = !state.wanted || state.phase == Phase.YIELDED

    fun state(state: RadioState): String = this[
        when (state.phase) {
            Phase.STOPPED -> R.string.state_stopped
            Phase.GAVE_WAY ->
                if (state.end == EndReason.CARPLAY_MUSIC) R.string.state_gave_way_carplay
                else R.string.state_gave_way_other
            Phase.YIELDED -> if (state.pauseFailed) R.string.state_pause_failed else R.string.state_yielded
            Phase.CHECKING_SOUND -> R.string.state_paused
            Phase.WAITING_FOR_INTERNET -> R.string.state_waiting_internet
            Phase.WAITING_FOR_QUIET -> R.string.state_waiting_quiet
            Phase.PAUSING_CARPLAY -> R.string.state_pausing_carplay
            Phase.INTERRUPTED -> when {
                state.callMutes -> R.string.state_paused_call
                state.guidanceMutes -> R.string.state_paused_directions
                else -> R.string.state_paused
            }
            Phase.RETRYING -> R.string.state_retrying
            Phase.CONNECTING -> R.string.state_connecting
            Phase.PLAYING -> R.string.state_live
        }
    ]

    companion object {
        fun of(context: Context) = RadioTexts(context)
    }
}
```

- [ ] **Step 6: Write the service and the two receivers**

Create `app/src/main/kotlin/app/quranradio/radio/RadioService.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import androidx.core.app.ServiceCompat
import app.quranradio.R
import app.quranradio.graph
import app.quranradio.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps the app alive in the foreground while the radio is wanted. */
class RadioService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val radio get() = graph.controller
    internal lateinit var session: MediaSession
        private set
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "QuranRadio").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    scope.launch { radio.play(StartKind.DRIVER) }
                }
                override fun onStop() = radio.stop()
                override fun onPause() = radio.stop() // live radio has nothing to resume
            })
        }
        radio.endService = ::end
        scope.launch { radio.state.collect { if (it.wanted) show(it) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        goForeground(radio.state.value)
        scope.launch {
            graph.load() // nothing is decided before the saved values are known
            if (intent == null) { // restarted by Android
                if (graph.store.wantedInThisBoot()) radio.play(StartKind.AUTOMATIC) else end()
            } else {
                radio.play(intent.getStringExtra(KIND)?.let(StartKind::valueOf) ?: StartKind.DRIVER)
                graph.redrawWidgets()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        radio.endService = {}
        scope.cancel()
        session.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Does nothing if a newer start is on its way. */
    private fun end() {
        session.isActive = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelfResult(lastStartId)
    }

    private fun goForeground(state: RadioState) {
        // ServiceCompat leaves the type out before Android 10.
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(state), type)
    }

    private fun show(state: RadioState) {
        val sounding = state.phase == Phase.CONNECTING || state.phase == Phase.PLAYING
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_STOP or PlaybackState.ACTION_PAUSE)
                .setState(
                    if (state.phase == Phase.PLAYING) PlaybackState.STATE_PLAYING else PlaybackState.STATE_CONNECTING,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    1f,
                )
                .build()
        )
        // Otherwise a pause key meant for CarPlay would reach the radio.
        session.isActive = sounding
        goForeground(state) // also replaces the notification that is shown
    }

    private fun notification(state: RadioState): Notification {
        val texts = graph.texts()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, texts.appName, NotificationManager.IMPORTANCE_LOW)
        )
        val actions = buildList {
            if (texts.offersPlay(state)) add(action(R.drawable.ic_play, texts.play, playIntent(this@RadioService)))
            if (state.wanted) add(action(R.drawable.ic_stop, texts.stop, stopIntent(this@RadioService)))
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_radio)
            .setContentTitle(texts.appName)
            .setContentText(texts.state(state))
            .setContentIntent(open)
            .setOngoing(true)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(*actions.indices.toList().toIntArray())
            )
            .apply { actions.forEach(::addAction) }
            .build()
    }

    private fun action(icon: Int, title: String, intent: PendingIntent) =
        Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), title, intent).build()

    companion object {
        private const val CHANNEL = "radio"
        private const val NOTIFICATION_ID = 1
        private const val KIND = "kind"

        private fun intent(context: Context, kind: StartKind) =
            Intent(context, RadioService::class.java).putExtra(KIND, kind.name)

        /** Every way to play goes through the service, so that it is in the foreground before any sound. */
        fun play(context: Context, kind: StartKind) {
            context.startForegroundService(intent(context, kind))
        }

        fun playIntent(context: Context): PendingIntent = PendingIntent.getForegroundService(
            context, 1, intent(context, StartKind.DRIVER), PendingIntent.FLAG_IMMUTABLE,
        )

        fun stopIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 2, Intent(context, StopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
```

Create `app/src/main/kotlin/app/quranradio/radio/StopReceiver.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.quranradio.graph
import app.quranradio.holdWhile

/** Stop from a widget or the notification. It never starts the radio. */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = holdWhile(context.graph) {
        controller.stop()
        redrawWidgets().join()
    }
}
```

Create `app/src/main/kotlin/app/quranradio/boot/BootReceiver.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import app.quranradio.graph
import app.quranradio.holdWhile

/** Runs before the user is unlocked, so it touches no normal storage until then. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trigger = when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> BootTrigger.LOCKED_BOOT_COMPLETED
            Intent.ACTION_BOOT_COMPLETED -> BootTrigger.BOOT_COMPLETED
            else -> return
        }
        val app = context.applicationContext
        if (app.getSystemService(UserManager::class.java).isUserUnlocked) {
            holdWhile(app.graph) { bootStart.onTrigger(trigger) }
        } else {
            waitForUnlock(app, trigger, goAsync())
        }
    }

    /** Holding the broadcast for a moment keeps the process alive until the unlock, which follows at once. */
    private fun waitForUnlock(app: Context, trigger: BootTrigger, broadcast: PendingResult?) {
        var held = broadcast
        val handler = Handler(Looper.getMainLooper())
        fun letGo() {
            held?.finish()
            held = null
        }
        handler.postDelayed(::letGo, HOLD_MS)
        var done = false
        fun start() {
            if (done) return
            done = true
            app.graph.whenLoaded {
                app.graph.bootStart.onTrigger(trigger)
                letGo()
            }
        }
        val unlocked = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                app.unregisterReceiver(this)
                start()
            }
        }
        app.registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED)) // only Android can send it
        // The unlock may have come between the first look and the registration.
        if (app.getSystemService(UserManager::class.java).isUserUnlocked) start()
    }

    private companion object {
        const val HOLD_MS = 5_000L
    }
}
```

- [ ] **Step 7: Write the plain screen for the car check**

Create `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.quranradio.audio.SessionAccessService
import app.quranradio.graph
import app.quranradio.radio.Media3StreamPlayer
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.RadioService
import app.quranradio.radio.StartKind
import app.quranradio.radio.StreamSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A plain screen for the first car check. Task 31 replaces it. */
class MainActivity : ComponentActivity() {
    private lateinit var facts: TextView
    private var relayBytes = 0L
    private val relay by lazy {
        Media3StreamPlayer(this, { true }, { relayBytes += it }) {
            if (it is RadioEvent.PlayerReady || it is RadioEvent.PlayerFailed) graph.log.add("Relay test: $it")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        facts = TextView(this).apply { textSize = 14f }
        val buttons = LinearLayout(this).apply {
            addView(button("Play") { RadioService.play(this@MainActivity, StartKind.DRIVER) })
            addView(button("Stop") { graph.controller.stop() })
            addView(button("Access page", ::openAccessPage))
            addView(button("Relay on") { relay.connect(StreamSource.RELAY) })
            addView(button("Relay off") { relay.disconnect() })
            addView(button("Clear log") { graph.log.clear() })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(buttons)
            addView(ScrollView(context).apply { addView(facts) })
        })
        lifecycleScope.launch {
            while (true) {
                if (graph.screenOpen.value) facts.text = describe()
                delay(1_000)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        graph.screenOpen.value = true
    }

    override fun onStop() {
        graph.screenOpen.value = false
        super.onStop()
    }

    override fun onDestroy() {
        relay.disconnect()
        super.onDestroy()
    }

    private fun button(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, (76 * resources.displayMetrics.density).toInt())
        setOnClickListener { action() }
    }

    private fun openAccessPage() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            graph.log.add("This car has no page for notification access")
        }
    }

    private suspend fun describe(): String {
        val screen = resources.configuration
        val light = when (screen.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
            Configuration.UI_MODE_NIGHT_YES -> "night"
            Configuration.UI_MODE_NIGHT_NO -> "day"
            else -> "not said"
        }
        val log = graph.log.read()
        return buildString {
            appendLine("${graph.texts().state(graph.controller.state.value)}, ${graph.controller.state.value.source}")
            appendLine("Notification access: ${SessionAccessService.granted(this@MainActivity)}")
            appendLine("Screen: ${screen.screenWidthDp} x ${screen.screenHeightDp} dp, ${screen.densityDpi} dpi")
            appendLine("Car mode: $light")
            appendLine("Schedule: ${graph.schedule.today.value?.items?.size ?: graph.schedule.status.value}")
            appendLine("Relay bytes: $relayBytes")
            append(log.lines().takeLast(200).asReversed().joinToString("\n"))
        }
    }
}
```

- [ ] **Step 8: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.radio.RadioServiceTest" --tests "app.quranradio.boot.BootReceiverTest" --tests "app.quranradio.AppGraphTest" --tests "app.quranradio.ManifestTest"
```

Expected: `BUILD SUCCESSFUL`, 19 tests passed.

- [ ] **Step 9: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/TestApp.kt \
  app/src/test/resources/robolectric.properties \
  app/src/test/kotlin/app/quranradio/radio/RadioServiceTest.kt \
  app/src/test/kotlin/app/quranradio/boot/BootReceiverTest.kt \
  app/src/test/kotlin/app/quranradio/AppGraphTest.kt \
  app/src/test/kotlin/app/quranradio/ManifestTest.kt \
  app/src/main/res/values/strings.xml \
  app/src/main/res/values-ar/strings.xml \
  app/src/main/res/values/colors.xml \
  app/src/main/res/values-notnight/colors.xml \
  app/src/main/res/values/themes.xml \
  app/src/main/res/values-notnight/themes.xml \
  app/src/main/res/xml/network_security.xml \
  app/src/main/res/drawable/ic_play.xml \
  app/src/main/res/drawable/ic_stop.xml \
  app/src/main/res/drawable/ic_radio.xml \
  app/src/main/res/drawable/ic_launcher.xml \
  app/src/main/AndroidManifest.xml \
  app/src/main/kotlin/app/quranradio/Clocks.kt \
  app/src/main/kotlin/app/quranradio/Broadcasts.kt \
  app/src/main/kotlin/app/quranradio/AppGraph.kt \
  app/src/main/kotlin/app/quranradio/QuranRadioApp.kt \
  app/src/main/kotlin/app/quranradio/text/RadioTexts.kt \
  app/src/main/kotlin/app/quranradio/radio/RadioService.kt \
  app/src/main/kotlin/app/quranradio/radio/StopReceiver.kt \
  app/src/main/kotlin/app/quranradio/boot/BootReceiver.kt \
  app/src/main/kotlin/app/quranradio/ui/MainActivity.kt
git commit -m "Run the radio in the background and at boot"
```

### Task 16: Release signing

The car refuses an update that is signed with another key, so the first car install already uses the final key.
The key and its passwords stay in `~/.quran-radio`, outside every repository.
The key is also what makes updates possible: without it no update can ever be installed over the app.
The build file from Task 1 already reads them from there.
The user types the passwords.
Never put one into a command, a file of the repository, a commit or a chat.

**Files:**

- Create, outside every repository: `~/.quran-radio/release.p12`
- Create, outside every repository: `~/.quran-radio/signing.properties`
- Create: `tools/signer.sha256`

**Interfaces:**

- Consumes: The `signingConfigs` block of `app/build.gradle.kts` (Task 1).
- Produces:

```text
// A signed file: app/build/outputs/apk/release/app-release.apk
// tools/signer.sha256: the fingerprint of the certificate, which the release script compares
```

- [ ] **Step 1: The user creates the folder and the key**

`keytool` asks for a password and does not show it.
Keep a backup of this folder in a second safe place, never on GitHub.
A lost key means that no update fits the installed app any more: it must be removed and installed again, and its settings and rights are gone.

```shell
mkdir -p ~/.quran-radio && chmod 700 ~/.quran-radio
"$JAVA_HOME/bin/keytool" -genkeypair \
  -keystore ~/.quran-radio/release.p12 -storetype PKCS12 \
  -alias quran-radio -keyalg RSA -keysize 4096 -validity 20000 \
  -dname "CN=Quran Radio"
```

Expected: `keytool` asks twice for a password of at least 6 characters, and the file `release.p12` exists.

- [ ] **Step 2: The user creates `~/.quran-radio/signing.properties` in a text editor with these four names**

```properties
storeFile=FULL PATH OF release.p12, without ~
keyAlias=quran-radio
# Add two more lines by hand: storePassword and keyPassword, both with the password typed above.
```

Then run `chmod 600 ~/.quran-radio/signing.properties`.

- [ ] **Step 3: Build the signed app**

```shell
./gradlew :app:assembleRelease
```

Expected: `BUILD SUCCESSFUL`, the size of the file in bytes, and `app/build/outputs/apk/release/app-release.apk` exists.
Above 8,000,000 bytes the build fails.
Without the properties file the name would end in `-unsigned.apk`.

- [ ] **Step 4: Check the signature**

```shell
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

Expected: `Verifies`, and `Signer #1 certificate DN: CN=Quran Radio`.

- [ ] **Step 5: Keep the fingerprint of the key**

It is no secret: every APK carries it.
The release script of Task 39 refuses an APK with another one, because no car would take it.

```shell
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk |
  sed -n 's/^.*Signer.* certificate SHA-256 digest: //p' | sort -u > tools/signer.sha256
cat tools/signer.sha256
```

Expected: One line with 64 digits and letters.

- [ ] **Step 6: Check that no secret is in the repository**

```shell
git status --short && git ls-files | grep -Ei '\.(p12|jks|keystore)$|signing\.properties$' || echo 'no key files'
```

Expected: `?? tools/signer.sha256`, and then `no key files`.

- [ ] **Step 7: Commit**

```shell
git add \
  tools/signer.sha256
git commit -m "Add the fingerprint of the release key"
```

### Task 17: First car check

**Needs the user's go-ahead.**
**Another session owns the car.**
Ask the user first, and agree with that session who runs ADB.
Do nothing in the car without both.
Tasks 18 to 36 do not depend on the result and can go on meanwhile.
The car needs internet.
Do the checks while parked.

**Files:**

- Create: `docs/car-checks.md`

**Interfaces:**

- Consumes: The signed app from Task 16.
- Produces:

```text
docs/car-checks.md   // date, check number, result, log lines
```

- [ ] **Step 1: Make sure DiPlay's own radio is gone or switched off in DiPlay's settings**

Two radios at once would spoil every check.

Then read two more of DiPlay's settings, and change nothing there:

| Setting in DiPlay | Must be | Why |
|---|---|---|
| Calls through the media output (experimental) | Off | A call would look like music, and the radio could come back during it |
| The navigation audio channel | 0 | With another channel the prompts no longer show themselves as directions |

If one of them is different, write it into the results and tell the user.
The checks of calls and prompts then say nothing about the app.

- [ ] **Step 2: Install the app**

```shell
adb install -r app/build/outputs/apk/release/app-release.apk
```

Expected: `Success`

- [ ] **Step 3: Check 1, notification access**

Open the app and tap "Access page".
If the car has no such page, grant it with this command.

```shell
adb shell cmd notification allow_listener app.quranradio/app.quranradio.audio.SessionAccessService
```

Expected: The app's screen says `Notification access: true`.
Turn the car off and on: it still says `true`.

- [ ] **Step 4: Check 15, first part: the car's day and night**

Read the line `Car mode` by day, and again at night or in a tunnel.
Expected: `day` and `night`.
If it always says the same or `not said`, note it: then "Same as the car" cannot follow, and the driver can choose "Light" or "Dark".

- [ ] **Step 5: Check 2, DiPlay's session at connect**

Pause all music on the iPhone and end CarPlay.
Tap Play, wait for the sound, then connect CarPlay.
The log on the screen, newest line first, should show these lines within about 4 seconds.
Lines that begin with `Sound:` or `Voices:` may stand between them.

```text
CHECKING_SOUND -> PLAYING, OFFICIAL
Focus request GRANTED
Taking focus back, 1 of 3
Sessions: CarPlay present, not playing, other app playing false
PLAYING -> CHECKING_SOUND, OFFICIAL
Focus LOSS
```

If it shows `Sessions: CarPlay playing` instead, DiPlay reports a silent stream as playing.
Note it: the radio then waits at each connection, as the spec accepts.

- [ ] **Step 6: Check 3, taking focus back**

Right after check 2, use the CarPlay map, ask Siri something, and start and stop a song.
All of them must sound as before.

- [ ] **Step 7: Check 8, boot trigger**

First read the boot count with the command of Step 8, and read it again at the end.
Leave the radio playing, turn the car off, wait 10 minutes, turn it on and open the app.
Note which `Boot trigger` lines appear.
No such line means that the car only slept.
In both cases the radio plays, and the app's screen did not open by itself.
Do it once more after a night.

- [ ] **Step 8: Compare the boot count before and after, to tell a boot from a sleep**

```shell
adb shell settings get global boot_count
```

Expected: A number.
It grows by 1 for each real boot.
`null` means the car does not count, and then only the first trigger in the process counts.

- [ ] **Step 9: Check 9, relay**

Tap Stop, then "Relay on".
Expected: `Relay test: PlayerReady` in the log, sound, and a growing number after `Relay bytes`.
Wait one minute at most, then tap "Relay off".

- [ ] **Step 10: Check 10, schedule**

The screen shows a number after `Schedule:` and the log shows a line such as `Schedule 2026-12-24: 127 programmes`.

- [ ] **Step 11: If time allows, also do checks 4 to 7, which are described in [Task 37](#task-37-second-car-check)**

This version can already do them.

- [ ] **Step 12: Write the results into `docs/car-checks.md`, with the log lines**

The file will be public: no address, no position, no number of the car or of its network.
The log itself holds none of these.

- [ ] **Step 13: Act on a failed check only as this table says**

| Failed check | What to change |
|---|---|
| 1, access cannot be granted | Nothing. The rules without access are already built and tested. |
| 2, session missing, late or "playing" | Nothing. The radio waits or gives way, and one tap brings it back. |
| 3, CarPlay is disturbed | In `RadioMachine.kt` set `MAX_RECLAIMS = 0`, and change the tests that expect a reclaim to expect `GAVE_WAY` with `OTHER_APP`. |
| 8, no trigger arrives | Nothing now. The widget update is a third trigger and comes with Task 25. |
| 9, the relay is silent | Nothing. It stays the last resort, and gets only 8 s each time. |
| 10, the schedule does not load | Note the reason in the log line. The app shows "Schedule not available". |

- [ ] **Step 14: Commit**

```shell
git add \
  docs/car-checks.md
git commit -m "Record the first car check"
```

## Phase 5: details and settings

At the end every detail and every choice exists and is tested, without a screen.

### Task 18: Prayer times

Calculated on the device with adhan2 0.0.7.
The library returns `kotlin.time.Instant` and refuses places where the sun does not set.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/prayer/PrayerCalculator.kt`
- Test: `app/src/test/kotlin/app/quranradio/prayer/PrayerCalculatorTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
enum class PrayerMethod { AUTOMATIC, UMM_AL_QURA, EGYPTIAN, MUSLIM_WORLD_LEAGUE; fun resolve(zone: ZoneId): PrayerMethod }
data class PrayerDay(val date: LocalDate, val fajr: Instant, val sunrise: Instant, val dhuhr: Instant, val asr: Instant, val maghrib: Instant, val isha: Instant)
class PrayerCalculator { fun day(date: LocalDate, lat: Double, lng: Double, method: PrayerMethod, zone: ZoneId): PrayerDay }
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/prayer/PrayerCalculatorTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalculatorTest {
    private val calculator = PrayerCalculator()
    private val cairo = ZoneId.of("Africa/Cairo")
    private val riyadh = ZoneId.of("Asia/Riyadh")

    @Test fun cairoOn24December2026() {
        val day = calculator.day(LocalDate.parse("2026-12-24"), 30.0444, 31.2357, PrayerMethod.EGYPTIAN, cairo)
        val expected = listOf("03:15", "04:48", "09:55", "12:42", "15:01", "16:24")
        val times = listOf(day.fajr, day.sunrise, day.dhuhr, day.asr, day.maghrib, day.isha)
        expected.zip(times).forEach { (utc, at) ->
            val off = Duration.between(Instant.parse("2026-12-24T$utc:00Z"), at).abs()
            assertTrue("$utc was $at", off <= Duration.ofMinutes(2))
        }
    }

    @Test fun theAutomaticMethodFollowsTheZone() {
        assertEquals(PrayerMethod.UMM_AL_QURA, PrayerMethod.AUTOMATIC.resolve(riyadh))
        assertEquals(PrayerMethod.EGYPTIAN, PrayerMethod.AUTOMATIC.resolve(cairo))
        assertEquals(PrayerMethod.MUSLIM_WORLD_LEAGUE, PrayerMethod.AUTOMATIC.resolve(ZoneId.of("Asia/Dubai")))
        assertEquals(PrayerMethod.EGYPTIAN, PrayerMethod.EGYPTIAN.resolve(riyadh))
    }

    private fun ishaAfterMaghrib(date: String, method: PrayerMethod): Long {
        val day = calculator.day(LocalDate.parse(date), 21.42, 39.83, method, riyadh)
        return Duration.between(day.maghrib, day.isha).toMinutes()
    }

    @Test fun ummAlQuraIshaIsThirtyMinutesLaterInRamadanOnly() {
        assertEquals(90, ishaAfterMaghrib("2027-02-07", PrayerMethod.UMM_AL_QURA))
        assertEquals(120, ishaAfterMaghrib("2027-02-08", PrayerMethod.UMM_AL_QURA)) // 1 Ramadan 1448
        assertTrue(ishaAfterMaghrib("2027-02-08", PrayerMethod.EGYPTIAN) < 90)
    }

    @Test fun aPlaceWithoutSunsetIsRefused() {
        assertThrows(IllegalStateException::class.java) {
            calculator.day(LocalDate.parse("2026-06-21"), 80.0, 20.0, PrayerMethod.MUSLIM_WORLD_LEAGUE, riyadh)
        }
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.prayer.PrayerCalculatorTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'PrayerCalculator'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/prayer/PrayerCalculator.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

enum class PrayerMethod {
    AUTOMATIC, UMM_AL_QURA, EGYPTIAN, MUSLIM_WORLD_LEAGUE;

    /** The method that is really used in this zone. */
    fun resolve(zone: ZoneId): PrayerMethod = when {
        this != AUTOMATIC -> this
        zone.id == "Asia/Riyadh" -> UMM_AL_QURA
        zone.id == "Africa/Cairo" -> EGYPTIAN
        else -> MUSLIM_WORLD_LEAGUE
    }
}

data class PrayerDay(
    val date: LocalDate,
    val fajr: Instant, val sunrise: Instant, val dhuhr: Instant,
    val asr: Instant, val maghrib: Instant, val isha: Instant,
)

/** Calculates prayer times on the device. */
class PrayerCalculator {
    /** @throws IllegalStateException where the sun does not rise or set on this day */
    fun day(date: LocalDate, lat: Double, lng: Double, method: PrayerMethod, zone: ZoneId): PrayerDay {
        val used = method.resolve(zone)
        val parameters = when (used) {
            PrayerMethod.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA
            PrayerMethod.EGYPTIAN -> CalculationMethod.EGYPTIAN
            else -> CalculationMethod.MUSLIM_WORLD_LEAGUE
        }.parameters.copy(madhab = Madhab.SHAFI)
        val times = PrayerTimes(
            Coordinates(lat, lng),
            DateComponents(date.year, date.monthValue, date.dayOfMonth),
            parameters,
        )
        val ramadan = HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9
        val laterIsha = if (used == PrayerMethod.UMM_AL_QURA && ramadan) Duration.ofMinutes(30) else Duration.ZERO
        return PrayerDay(
            date = date,
            fajr = times.fajr.toJava(),
            sunrise = times.sunrise.toJava(),
            dhuhr = times.dhuhr.toJava(),
            asr = times.asr.toJava(),
            maghrib = times.maghrib.toJava(),
            isha = times.isha.toJava() + laterIsha,
        )
    }

    private fun kotlin.time.Instant.toJava(): Instant = Instant.ofEpochMilli(toEpochMilliseconds())
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.prayer.PrayerCalculatorTest"
```

Expected: `BUILD SUCCESSFUL`, 4 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/prayer/PrayerCalculatorTest.kt \
  app/src/main/kotlin/app/quranradio/prayer/PrayerCalculator.kt
git commit -m "Calculate prayer times on the device"
```

### Task 19: Position

Android 9 calls four methods of `LocationListener`, so all four must exist, even if a newer SDK gives them a default.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/prayer/CarPosition.kt`
- Test: `app/src/test/kotlin/app/quranradio/prayer/CarPositionTest.kt`

**Interfaces:**

- Consumes: Test helpers from Task 4.
- Produces:

```kotlin
data class Position(val lat: Double, val lng: Double, val at: Instant)
class CarPosition(context: Context, file: DataStore<Preferences>, scope: CoroutineScope, handler: Handler, now: () -> Instant) {
    suspend fun load()
    val position: StateFlow<Position?>; val searching: StateFlow<Boolean>
    fun allowed(): Boolean; fun readLast(); fun refreshIfOld(); fun stopSearch()
}
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/prayer/CarPositionTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.testContext
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CarPositionTest {
    private val context = testContext()
    private val manager = context.getSystemService(LocationManager::class.java)
    private var now = Instant.parse("2026-12-24T10:00:00Z")

    private val values = MemoryValues()
    private fun position() = CarPosition(context, values, mainScope, Handler(Looper.getMainLooper())) { now }
        .also { onMain { it.load() } }

    private fun allow() = shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun location(at: Instant) = Location(LocationManager.GPS_PROVIDER).apply {
        latitude = 30.04449
        longitude = 31.2357
        time = at.toEpochMilli()
        elapsedRealtimeNanos = 1
        accuracy = 5f
    }

    @Suppress("DEPRECATION") // setting it this way delivers nothing to listeners
    private fun last(at: Instant) =
        shadowOf(manager).setLastKnownLocation(LocationManager.GPS_PROVIDER, location(at))

    private fun gpsOn() = shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun withoutPermissionNothingIsRead() {
        gpsOn()
        last(now)
        val car = position()
        car.refreshIfOld()
        assertNull(car.position.value)
        assertFalse(car.searching.value)
    }

    @Test fun theLastPositionIsRoundedAndKept() {
        allow()
        gpsOn()
        last(now)
        val car = position()
        car.refreshIfOld()
        assertEquals(Position(30.04, 31.24, now), car.position.value)
        assertFalse("a fresh position needs no search", car.searching.value)
        assertEquals(car.position.value, position().position.value)
    }

    @Test fun anOldPositionAsksTheGpsOnce() {
        allow()
        gpsOn()
        last(now.minus(Duration.ofHours(25)))
        val car = position()
        car.refreshIfOld()
        assertTrue(car.searching.value)
        shadowOf(manager).simulateLocation(location(now))
        idle()
        assertFalse(car.searching.value)
        assertEquals(now, car.position.value?.at)
    }

    @Test fun theSearchEndsAfterSixtySeconds() {
        allow()
        gpsOn()
        val car = position()
        car.refreshIfOld()
        idle(59_999)
        assertTrue(car.searching.value)
        idle(1)
        assertFalse(car.searching.value)
        assertTrue(shadowOf(manager).getLocationRequests(LocationManager.GPS_PROVIDER).isEmpty())
    }

    @Test fun aSwitchedOffGpsIsNotAsked() {
        allow()
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        val car = position()
        car.refreshIfOld()
        assertFalse(car.searching.value)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.prayer.CarPositionTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'CarPosition'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/prayer/CarPosition.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class Position(val lat: Double, val lng: Double, val at: Instant)

/** Gets and keeps the last position, rounded to about 1 km. It never leaves the device. */
@SuppressLint("MissingPermission") // allowed() is asked first, and gps() handles a refusal
class CarPosition(
    private val context: Context,
    private val file: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val handler: Handler,
    private val now: () -> Instant,
) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val kept = MutableStateFlow<Position?>(null)
    private val looking = MutableStateFlow(false)
    val position: StateFlow<Position?> = kept
    val searching: StateFlow<Boolean> = looking

    // Android 9 calls every method of this interface, so all of them must exist.
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            stopSearch()
            keep(location)
        }
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = stopSearch()
        @Deprecated("Still called by Android 9")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
    private val giveUp = Runnable { stopSearch() }

    fun allowed(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Reads the last known GPS position. This does not switch the GPS on. */
    fun readLast() {
        if (!allowed()) return
        val last = gps { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) } ?: return
        if (last.time > (kept.value?.at?.toEpochMilli() ?: 0)) keep(last)
    }

    /** Asks the GPS for one new position when the kept one is older than a day. Only while the screen is open. */
    fun refreshIfOld() {
        readLast()
        val at = kept.value?.at
        if (at != null && Duration.between(at, now()) < MAX_AGE) return
        if (!allowed() || looking.value) return
        gps {
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return@gps
            looking.value = true
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0f, listener, handler.looper)
            handler.postDelayed(giveUp, SEARCH_MS)
        }
    }

    fun stopSearch() {
        if (!looking.value) return
        handler.removeCallbacks(giveUp)
        manager.removeUpdates(listener)
        looking.value = false
    }

    /** The permission can be taken away, and a car may have no GPS provider at all. */
    private fun <T> gps(block: () -> T): T? = try {
        block()
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun keep(location: Location) {
        val at = if (location.time > 0) Instant.ofEpochMilli(location.time) else now()
        val position = Position(rounded(location.latitude), rounded(location.longitude), at)
        scope.launch {
            file.save {
                it[LAT] = position.lat
                it[LNG] = position.lng
                it[AT] = at.toEpochMilli()
            }
        }
        kept.value = position
    }

    private fun rounded(degrees: Double) = (degrees * 100).roundToInt() / 100.0

    suspend fun load() {
        val saved = file.load()
        val lat = saved[LAT] ?: return
        val lng = saved[LNG] ?: return
        kept.value = Position(lat, lng, Instant.ofEpochMilli(saved[AT] ?: 0))
    }

    private companion object {
        val MAX_AGE: Duration = Duration.ofHours(24)
        const val SEARCH_MS = 60_000L
        val LAT = doublePreferencesKey("lat")
        val LNG = doublePreferencesKey("lng")
        val AT = longPreferencesKey("at")
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.prayer.CarPositionTest"
```

Expected: `BUILD SUCCESSFUL`, 5 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/prayer/CarPositionTest.kt \
  app/src/main/kotlin/app/quranradio/prayer/CarPosition.kt
git commit -m "Keep the last position on the device"
```

### Task 20: Settings

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/settings/Settings.kt`
- Test: `app/src/test/kotlin/app/quranradio/settings/SettingsTest.kt`

**Interfaces:**

- Consumes: `PrayerMethod` (Task 18).
- Produces:

```kotlin
enum class AppLanguage { SAME_AS_CAR, ARABIC, ENGLISH }
enum class Appearance { SAME_AS_CAR, LIGHT, DARK }
data class SettingsValues(
    val startWithCar: Boolean = true,
    val resumeAfterCarPlay: Boolean = true,
    val steadyVolume: Boolean = true,
    val language: AppLanguage = AppLanguage.SAME_AS_CAR,
    val appearance: Appearance = Appearance.SAME_AS_CAR,
    val prayerMethod: PrayerMethod = PrayerMethod.AUTOMATIC,
)
class Settings(file: DataStore<Preferences>, scope: CoroutineScope) {
    val values: StateFlow<SettingsValues>
    suspend fun load(); fun update(change: (SettingsValues) -> SettingsValues)
}
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/settings/SettingsTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.settings

import android.app.Application
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.prayer.PrayerMethod
import app.quranradio.storage.save
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SettingsTest {
    private val values = MemoryValues()
    private fun settings() = Settings(values, mainScope).also { onMain { it.load() } }

    @Test fun defaults() = assertEquals(
        SettingsValues(true, true, true, AppLanguage.SAME_AS_CAR, Appearance.SAME_AS_CAR, PrayerMethod.AUTOMATIC),
        settings().values.value,
    )

    @Test fun choicesAreKept() {
        val chosen = SettingsValues(false, false, false, AppLanguage.ARABIC, Appearance.LIGHT, PrayerMethod.UMM_AL_QURA)
        settings().update { chosen }
        assertEquals(chosen, settings().values.value)
    }

    @Test fun anUnknownSavedValueFallsBackToTheDefault() {
        onMain {
            values.save {
                it[stringPreferencesKey("language")] = "KLINGON"
                it[stringPreferencesKey("appearance")] = "PINK"
            }
        }
        assertEquals(AppLanguage.SAME_AS_CAR, settings().values.value.language)
        assertEquals(Appearance.SAME_AS_CAR, settings().values.value.appearance)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.settings.SettingsTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'SettingsValues'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/settings/Settings.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.prayer.PrayerMethod
import app.quranradio.storage.load
import app.quranradio.storage.save
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class AppLanguage { SAME_AS_CAR, ARABIC, ENGLISH }

/** Light and dark, fixed or by day and night like the car. */
enum class Appearance { SAME_AS_CAR, LIGHT, DARK }

data class SettingsValues(
    val startWithCar: Boolean = true,
    val resumeAfterCarPlay: Boolean = true,
    val steadyVolume: Boolean = true,
    val language: AppLanguage = AppLanguage.SAME_AS_CAR,
    val appearance: Appearance = Appearance.SAME_AS_CAR,
    val prayerMethod: PrayerMethod = PrayerMethod.AUTOMATIC,
)

/** The user's choices, in the file "settings". A change counts at once and is saved a moment later. */
class Settings(private val file: DataStore<Preferences>, private val scope: CoroutineScope) {
    private val state = MutableStateFlow(SettingsValues())
    val values: StateFlow<SettingsValues> = state

    suspend fun load() {
        val saved = file.load()
        val default = SettingsValues()
        state.value = SettingsValues(
            startWithCar = saved[START] ?: default.startWithCar,
            resumeAfterCarPlay = saved[RESUME] ?: default.resumeAfterCarPlay,
            steadyVolume = saved[STEADY] ?: default.steadyVolume,
            // An unknown name, perhaps from another version, falls back to the default.
            language = AppLanguage.entries.find { it.name == saved[LANGUAGE] } ?: default.language,
            appearance = Appearance.entries.find { it.name == saved[APPEARANCE] } ?: default.appearance,
            prayerMethod = PrayerMethod.entries.find { it.name == saved[METHOD] } ?: default.prayerMethod,
        )
    }

    fun update(change: (SettingsValues) -> SettingsValues) {
        val new = change(state.value)
        state.value = new
        scope.launch {
            file.save {
                it[START] = new.startWithCar
                it[RESUME] = new.resumeAfterCarPlay
                it[STEADY] = new.steadyVolume
                it[LANGUAGE] = new.language.name
                it[APPEARANCE] = new.appearance.name
                it[METHOD] = new.prayerMethod.name
            }
        }
    }

    private companion object {
        val START = booleanPreferencesKey("startWithCar")
        val RESUME = booleanPreferencesKey("resumeAfterCarPlay")
        val STEADY = booleanPreferencesKey("steadyVolume")
        val LANGUAGE = stringPreferencesKey("language")
        val APPEARANCE = stringPreferencesKey("appearance")
        val METHOD = stringPreferencesKey("prayerMethod")
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.settings.SettingsTest"
```

Expected: `BUILD SUCCESSFUL`, 3 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/settings/SettingsTest.kt \
  app/src/main/kotlin/app/quranradio/settings/Settings.kt
git commit -m "Keep the driver's choices"
```

### Task 21: Listening time and data

The month is `null` while the car's clock is not set, so that a late clock never wipes the month's total.
Once a minute while the radio plays, the totals are saved and one short line goes into the event log.
A later screen freeze can then be matched to a time.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/usage/UsageMeter.kt`
- Create: `app/src/main/kotlin/app/quranradio/usage/PlayingMinutes.kt`
- Test: `app/src/test/kotlin/app/quranradio/usage/UsageMeterTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/usage/PlayingMinutesTest.kt`

**Interfaces:**

- Consumes: `RadioState`, `Phase` (Task 2).
- Produces:

```kotlin
data class Usage(val sessionSeconds: Long = 0, val sessionBytes: Long = 0, val monthBytes: Long = 0)
interface UsageMeter { val usage: StateFlow<Usage>; fun addBytes(count: Long) }
class StoredUsageMeter(file: DataStore<Preferences>, scope: CoroutineScope, elapsedMs: () -> Long, month: () -> YearMonth?) : UsageMeter {
    suspend fun load(); fun onState(radio: RadioState); fun update()
}
suspend fun eachMinuteWhile(playing: Flow<Boolean>, act: () -> Unit)
fun heartbeat(usage: Usage): String   // "Still playing, 42 min, 111 MB"
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/usage/UsageMeterTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import android.app.Application
import app.quranradio.MemoryValues
import app.quranradio.mainScope
import app.quranradio.onMain
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class UsageMeterTest {
    private var now = 0L
    private var month: YearMonth? = YearMonth.of(2026, 12)
    private val values = MemoryValues()
    private fun meter() = StoredUsageMeter(values, mainScope, { now }, { month }).also { onMain { it.load() } }

    private val stopped = RadioState()
    private val playing =
        RadioState(wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING)
    private val yielded = RadioState(wanted = true, online = true, gate = Gate.CARPLAY_MUSIC)

    @Test fun onlyPlayingCountsAndWaitingForCarPlayDoesNotEndTheSession() {
        val meter = meter()
        meter.onState(playing)
        now += 60_000
        meter.onState(yielded)
        now += 600_000
        meter.onState(playing)
        now += 30_000
        meter.update()
        assertEquals(90, meter.usage.value.sessionSeconds)
        meter.onState(stopped)
        now += 60_000
        meter.onState(playing)
        assertEquals("a new session", 0, meter.usage.value.sessionSeconds)
    }

    @Test fun bytesCountForTheSessionAndTheMonth() {
        val meter = meter()
        meter.addBytes(85_000) // a schedule loaded before the start
        meter.onState(playing)
        meter.addBytes(1_000_000)
        meter.update()
        assertEquals(1_000_000, meter.usage.value.sessionBytes)
        assertEquals(1_085_000, meter.usage.value.monthBytes)
    }

    @Test fun totalsAreSavedAtEachStop() {
        val meter = meter()
        meter.onState(playing)
        meter.addBytes(5_000)
        meter.onState(stopped)
        assertEquals(5_000, meter().usage.value.monthBytes)
    }

    @Test fun aClockThatIsNotSetYetDoesNotLoseTheMonth() {
        meter().run {
            addBytes(5_000)
            update()
        }
        month = null // the car has just started
        val meter = meter()
        meter.addBytes(300)
        meter.update()
        assertEquals(5_300, meter.usage.value.monthBytes)
        month = YearMonth.of(2026, 12)
        meter.addBytes(40)
        meter.update()
        assertEquals(5_340, meter().usage.value.monthBytes)
    }

    @Test fun aNewMonthStartsAtZero() {
        val meter = meter()
        meter.addBytes(5_000)
        meter.update()
        month = YearMonth.of(2027, 1)
        assertEquals(0, meter().usage.value.monthBytes)
        meter.addBytes(100)
        meter.update()
        assertEquals(100, meter.usage.value.monthBytes)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/usage/PlayingMinutesTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayingMinutesTest {
    @Test fun itWorksOnceAMinuteWhilePlayingOnly() = runTest {
        val playing = MutableStateFlow(false)
        var minutes = 0
        backgroundScope.launch { eachMinuteWhile(playing) { minutes++ } }
        advanceTimeBy(600_000)
        assertEquals(0, minutes)
        playing.value = true
        runCurrent()
        advanceTimeBy(180_001)
        assertEquals(3, minutes)
        playing.value = false
        runCurrent()
        advanceTimeBy(600_000)
        assertEquals(3, minutes)
    }

    @Test fun theLineIsShort() =
        assertEquals("Still playing, 42 min, 111 MB", heartbeat(Usage(2_520, 111_900_000, 2_000_000_000)))
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.usage.UsageMeterTest" --tests "app.quranradio.usage.PlayingMinutesTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'StoredUsageMeter'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/usage/UsageMeter.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class Usage(val sessionSeconds: Long = 0, val sessionBytes: Long = 0, val monthBytes: Long = 0)

interface UsageMeter {
    val usage: StateFlow<Usage>
    fun addBytes(count: Long)
}

/** Counts listening time and data. `month` is the calendar month in the car's time, or null while its clock is not set. */
class StoredUsageMeter(
    private val file: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val elapsedMs: () -> Long,
    private val month: () -> YearMonth?,
) : UsageMeter {
    private val newBytes = AtomicLong() // added by the loading threads, taken in update()
    private var wanted = false
    private var playingSinceMs: Long? = null
    private var sessionMs = 0L
    private var unsavedBytes = 0L       // waits for a month to belong to
    private var savedMonth: String? = null
    private var savedBytes = 0L
    private val state = MutableStateFlow(Usage())
    override val usage: StateFlow<Usage> = state

    /** Call it before anything else. Bytes that were added earlier are kept. */
    suspend fun load() {
        val saved = file.load()
        savedMonth = saved[MONTH]
        savedBytes = saved[BYTES] ?: 0
        state.value = Usage(monthBytes = savedMonthBytes())
    }

    override fun addBytes(count: Long) {
        newBytes.addAndGet(count)
    }

    /** Called on the main thread with every state of the radio. */
    fun onState(radio: RadioState) {
        val startsNow = radio.wanted && !wanted
        val endsNow = !radio.wanted && wanted
        val playing = radio.phase == Phase.PLAYING
        if (startsNow) {
            update()
            sessionMs = 0
            state.value = state.value.copy(sessionSeconds = 0, sessionBytes = 0)
        }
        if (playing != (playingSinceMs != null)) {
            countTime()
            playingSinceMs = if (playing) elapsedMs() else null
        }
        wanted = radio.wanted
        if (endsNow) update()
    }

    /** Called once a minute while playing, and at each stop. Saves the totals. */
    fun update() {
        countTime()
        val added = newBytes.getAndSet(0)
        val old = state.value
        val new = Usage(
            sessionSeconds = sessionMs / 1000,
            sessionBytes = old.sessionBytes + added,
            monthBytes = savedMonthBytes() + unsavedBytes + added,
        )
        unsavedBytes += added
        val month = month()
        if (month != null && unsavedBytes > 0) {
            savedMonth = month.toString()
            savedBytes = new.monthBytes
            scope.launch {
                file.save {
                    it[MONTH] = month.toString()
                    it[BYTES] = new.monthBytes
                }
            }
            unsavedBytes = 0
        }
        state.value = new
    }

    private fun countTime() {
        val since = playingSinceMs ?: return
        val now = elapsedMs()
        sessionMs += now - since
        playingSinceMs = now
    }

    private fun savedMonthBytes(): Long {
        val month = month()
        return if (month == null || savedMonth == month.toString()) savedBytes else 0
    }

    private companion object {
        val MONTH = stringPreferencesKey("month")
        val BYTES = longPreferencesKey("bytes")
    }
}
```

Create `app/src/main/kotlin/app/quranradio/usage/PlayingMinutes.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.usage

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

private const val MINUTE_MS = 60_000L

/** Once a minute, and only while the radio plays. */
suspend fun eachMinuteWhile(playing: Flow<Boolean>, act: () -> Unit) =
    playing.distinctUntilChanged().collectLatest { on ->
        while (on) {
            delay(MINUTE_MS)
            act()
        }
    }

/** A line of the event log. A minute without it shows when the app, or the whole car, stood still. */
fun heartbeat(usage: Usage) = "Still playing, ${usage.sessionSeconds / 60} min, ${usage.sessionBytes / 1_000_000} MB"
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.usage.UsageMeterTest" --tests "app.quranradio.usage.PlayingMinutesTest"
```

Expected: `BUILD SUCCESSFUL`, 7 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/usage/UsageMeterTest.kt \
  app/src/test/kotlin/app/quranradio/usage/PlayingMinutesTest.kt \
  app/src/main/kotlin/app/quranradio/usage/UsageMeter.kt \
  app/src/main/kotlin/app/quranradio/usage/PlayingMinutes.kt
git commit -m "Count listening time and data"
```

### Task 22: Details of the moment

One place that says what is true now, for the screen and the widgets.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/details/DetailsReader.kt`
- Test: `app/src/test/kotlin/app/quranradio/FakeClocks.kt`
- Test: `app/src/test/kotlin/app/quranradio/details/FakeSchedule.kt`
- Test: `app/src/test/kotlin/app/quranradio/details/DetailsReaderTest.kt`

**Interfaces:**

- Consumes: `Clocks` (Task 15), `ScheduleRepository`, `CairoTime` (11, 13), `PrayerCalculator`, `Position` (18, 19).
- Produces:

```kotlin
enum class Prayer { FAJR, DHUHR, ASR, MAGHRIB, ISHA }
data class NextPrayer(val prayer: Prayer, val at: Instant)
data class Details(
    val now: Instant,
    val zone: ZoneId,
    val date: LocalDate?,              // the car's local day, null while the clock is not set
    val programme: NowAndNext,
    val nearby: List<Programme>,       // from 20 minutes ago to 80 minutes ahead, for the dial
    val list: ProgrammeDay?,
    val scheduleStatus: ScheduleStatus,
    val prayers: PrayerDay?,
    val nextPrayer: NextPrayer?,
    val prayerMethod: PrayerMethod,    // never AUTOMATIC
) { val nextPrayerChange: Instant }    // the next prayer or local midnight
val PrayerDay.five: List<NextPrayer>   // without sunrise
const val MINUTES_BEFORE = 20L
const val MINUTES_AHEAD = 80L
class DetailsReader(clocks: Clocks, schedule: ScheduleRepository, position: () -> Position?, method: () -> PrayerMethod, buildDay: LocalDate) {
    fun read(): Details
    fun nextChange(details: Details): Instant
    fun watch(changes: Flow<*>): Flow<Details>   // at each change, and at least every 30 s
}
// Test helpers: FakeClocks, FakeSchedule
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/FakeClocks.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import java.time.Instant
import java.time.ZoneId

class FakeClocks(var now: String = "2026-12-24T10:00:00Z", var zone: String = "Asia/Riyadh", var elapsed: Long = 0) {
    val clocks = Clocks({ elapsed }, { Instant.parse(now) }, { ZoneId.of(zone) })
}
```

Create `app/src/test/kotlin/app/quranradio/details/FakeSchedule.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.Programme
import app.quranradio.schedule.ProgrammeDay
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleStatus
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

/** One programme from 11:30 to 12:10 and one from 12:30 to 13:00, Cairo time. */
class FakeSchedule : ScheduleRepository {
    private val day = LocalDate.parse("2026-12-24")
    val first = Programme("أ", "وصف", day.atTime(11, 30), day.atTime(12, 10))
    val second = Programme("ب", null, day.atTime(12, 30), day.atTime(13, 0))
    override val today = MutableStateFlow<ProgrammeDay?>(ProgrammeDay(day, listOf(first, second)))
    override val status = MutableStateFlow(ScheduleStatus.LOADING)
    var answer = NowAndNext(first, second)
    override fun at(now: Instant) = answer
    var nearby = listOf(first, second)
    override fun between(from: Instant, to: Instant) = nearby
    override suspend fun refreshIfDue(now: Instant) = Unit
    override fun nextCheck(now: Instant): Instant = now
}
```

Create `app/src/test/kotlin/app/quranradio/details/DetailsReaderTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.FakeClocks
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.schedule.NowAndNext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsReaderTest {
    private val clocks = FakeClocks()
    private val schedule = FakeSchedule()
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private val reader = DetailsReader(
        clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )

    @Test fun nextPrayerSkipsSunriseAndGoesOnToTomorrowsFajr() {
        val day = reader.read().prayers!!
        fun nextAt(at: Instant): Prayer {
            clocks.now = at.toString()
            return reader.read().nextPrayer!!.prayer
        }
        assertEquals(Prayer.FAJR, nextAt(day.fajr.minusSeconds(1)))
        assertEquals(Prayer.DHUHR, nextAt(day.fajr))
        assertEquals(Prayer.DHUHR, nextAt(day.sunrise.plusSeconds(1)))
        assertEquals(Prayer.ISHA, nextAt(day.maghrib))
        assertEquals(Prayer.FAJR, nextAt(day.isha))
        assertEquals(LocalDate.parse("2026-12-25"), reader.read().nextPrayer!!.at.atZone(clocks.clocks.zone()).toLocalDate())
    }

    @Test fun withoutAPositionThereAreNoTimes() {
        position = null
        assertNull(reader.read().prayers)
        assertNull(reader.read().nextPrayer)
    }

    @Test fun aPlaceWithoutSunsetHasNoTimesAndDoesNotCrash() {
        position = Position(89.0, 0.0, Instant.EPOCH)
        assertNull(reader.read().prayers)
    }

    @Test fun aClockThatIsNotSetHidesEverythingThatNeedsIt() {
        clocks.now = "2020-01-01T00:00:00Z"
        val details = reader.read()
        assertNull(details.date)
        assertNull(details.prayers)
        assertNull(details.list)
        assertTrue(details.nearby.isEmpty())
        assertEquals(NowAndNext(null, null), details.programme)
    }

    @Test fun theNextChangeIsTheEarliestOne() {
        val end = LocalDateTime.parse("2026-12-24T12:10")
        assertEquals(Instant.parse("${end.minusHours(2)}:00Z"), reader.nextChange(reader.read()))
        schedule.answer = NowAndNext(null, null)
        assertEquals(reader.read().nextPrayer!!.at, reader.nextChange(reader.read()))
        position = null
        assertEquals("midnight", Instant.parse("2026-12-24T21:00:00Z"), reader.nextChange(reader.read()))
    }

    @Test fun thePrayerWidgetChangesAtTheNextPrayerOrAtMidnight() {
        val day = reader.read()
        assertEquals(day.nextPrayer!!.at, day.nextPrayerChange)
        clocks.now = day.prayers!!.isha.toString()
        assertEquals("midnight", Instant.parse("2026-12-24T21:00:00Z"), reader.read().nextPrayerChange)
    }

    @Test fun aScreenIsToldAtLeastEvery30SecondsAndAtEachChange() = runTest {
        val changes = MutableStateFlow(0)
        var told = 0
        val watching = backgroundScope.launch { reader.watch(changes).collect { told++ } }
        runCurrent()
        assertEquals(1, told)
        advanceTimeBy(60_001)
        assertEquals(3, told)
        changes.value++
        runCurrent()
        assertEquals(4, told)
        clocks.now = "2026-12-24T10:09:50Z" // the programme ends in 10 seconds
        changes.value++
        runCurrent()
        advanceTimeBy(10_001)
        assertEquals(6, told)
        watching.cancel()
        advanceTimeBy(600_000)
        assertEquals("nobody looks any more", 6, told)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.details.DetailsReaderTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'DetailsReader'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/details/DetailsReader.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.details

import app.quranradio.Clocks
import app.quranradio.prayer.PrayerCalculator
import app.quranradio.prayer.PrayerDay
import app.quranradio.prayer.PrayerMethod
import app.quranradio.prayer.Position
import app.quranradio.schedule.CairoTime
import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.Programme
import app.quranradio.schedule.ProgrammeDay
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/** How much of the schedule the dial shows around now. */
const val MINUTES_BEFORE = 20L
const val MINUTES_AHEAD = 80L

enum class Prayer { FAJR, DHUHR, ASR, MAGHRIB, ISHA }

data class NextPrayer(val prayer: Prayer, val at: Instant)

/** Everything true at one moment. All of it is empty while the car's clock is not set. */
data class Details(
    val now: Instant,
    val zone: ZoneId,
    val date: LocalDate?,              // the car's local day, null while the clock is not set
    val programme: NowAndNext,
    val nearby: List<Programme>,       // for the dial
    val list: ProgrammeDay?,
    val scheduleStatus: ScheduleStatus,
    val prayers: PrayerDay?,
    val nextPrayer: NextPrayer?,
    val prayerMethod: PrayerMethod,    // never AUTOMATIC
) {
    /** The next prayer or local midnight, whichever is first. */
    val nextPrayerChange: Instant
        get() {
            val midnight = now.atZone(zone).toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT).atZone(zone).toInstant()
            return listOfNotNull(nextPrayer?.at, midnight).min()
        }
}

/** The five prayers of the day in order, without sunrise. */
val PrayerDay.five: List<NextPrayer>
    get() = listOf(
        NextPrayer(Prayer.FAJR, fajr),
        NextPrayer(Prayer.DHUHR, dhuhr),
        NextPrayer(Prayer.ASR, asr),
        NextPrayer(Prayer.MAGHRIB, maghrib),
        NextPrayer(Prayer.ISHA, isha),
    )

/** Collects the schedule and the prayer times for the screen and the widgets. */
class DetailsReader(
    private val clocks: Clocks,
    private val schedule: ScheduleRepository,
    private val position: () -> Position?,
    private val method: () -> PrayerMethod,
    private val buildDay: LocalDate,
) {
    private val calculator = PrayerCalculator()

    fun read(): Details {
        val now = clocks.now()
        val zone = clocks.zone()
        val date = now.atZone(zone).toLocalDate()
        val clockSet = date >= buildDay
        val prayers = if (clockSet) prayerDay(date, zone) else null
        return Details(
            now = now,
            zone = zone,
            date = date.takeIf { clockSet },
            programme = if (clockSet) schedule.at(now) else NowAndNext(null, null),
            nearby = if (!clockSet) emptyList() else schedule.between(
                now.minus(Duration.ofMinutes(MINUTES_BEFORE)), now.plus(Duration.ofMinutes(MINUTES_AHEAD)),
            ),
            list = schedule.today.value?.takeIf { clockSet && it.listDate == CairoTime.listDate(now) },
            scheduleStatus = schedule.status.value,
            prayers = prayers,
            nextPrayer = prayers?.let { nextPrayer(it, now, zone) },
            prayerMethod = method().resolve(zone),
        )
    }

    /** The next moment at which something in the details changes. */
    fun nextChange(details: Details): Instant = listOfNotNull(
        details.programme.now?.let { CairoTime.instantOf(it.endCairoExclusive) },
        details.programme.next?.let { CairoTime.instantOf(it.startCairo) },
        details.nextPrayerChange,
    ).filter { it > details.now }.min()

    /** What is true now, again after each of these changes, at each next change, and at least every 30 s. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun watch(changes: Flow<*>): Flow<Details> = changes.transformLatest {
        while (true) {
            val details = read()
            emit(details)
            delay(Duration.between(details.now, nextChange(details)).toMillis().coerceIn(1_000, 30_000))
        }
    }

    private fun nextPrayer(day: PrayerDay, now: Instant, zone: ZoneId): NextPrayer? =
        day.five.firstOrNull { it.at > now }
            ?: prayerDay(day.date.plusDays(1), zone)?.let { NextPrayer(Prayer.FAJR, it.fajr) }

    private fun prayerDay(date: LocalDate, zone: ZoneId): PrayerDay? {
        val here = position() ?: return null
        return try {
            calculator.day(date, here.lat, here.lng, method(), zone)
        } catch (_: IllegalStateException) { // near the poles, where the sun does not set
            null
        }
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.details.DetailsReaderTest"
```

Expected: `BUILD SUCCESSFUL`, 7 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/FakeClocks.kt \
  app/src/test/kotlin/app/quranradio/details/FakeSchedule.kt \
  app/src/test/kotlin/app/quranradio/details/DetailsReaderTest.kt \
  app/src/main/kotlin/app/quranradio/details/DetailsReader.kt
git commit -m "Collect the details of the moment"
```

### Task 23: All texts in both languages

The app has its own language, which can differ from the car's.
Digits are Latin in both, and a time range is wrapped in the Unicode signs U+2066 and U+2069 so that it never swaps.
Arabic has six word forms for a counted thing, and another ending for two after "بعد", so minutes and hours are `plurals`.

**Files:**

- Modify: `app/src/main/kotlin/app/quranradio/text/RadioTexts.kt`
- Modify: `app/src/main/kotlin/app/quranradio/AppGraph.kt`
- Test: `app/src/test/kotlin/app/quranradio/text/RadioTextsTest.kt`

**Interfaces:**

- Consumes: `Prayer` (Task 22), `PrayerMethod` (18), `AppLanguage` (20), `Usage` (21), and the strings from Task 15.
- Produces:

```kotlin
class RadioTexts {
    val context: Context; val rightToLeft: Boolean; val appName: String; val play: String; val stop: String
    operator fun get(id: Int): String
    fun format(id: Int, vararg values: String): String
    fun offersPlay(state: RadioState): Boolean
    fun state(state: RadioState): String
    fun stream(source: StreamSource): String
    fun prayer(prayer: Prayer): String
    fun method(method: PrayerMethod): String
    fun time(at: Instant): String
    fun shortTime(at: Instant): String                  // without AM or PM
    fun startOf(programme: Programme): String
    fun shortState(state: RadioState): String           // for a small widget
    fun range(programme: Programme): String
    fun shortRange(programme: Programme): String        // without AM and PM
    fun timeLeft(from: Instant, to: Instant): String    // "17 min left"
    fun timeUntil(from: Instant, to: Instant): String   // "in 1 h 42 min"
    fun progress(bytes: Long, all: Long): String        // "3.7 of 6 MB"
    fun shortDate(date: LocalDate): String              // "Thu 24 December"
    fun hijri(date: LocalDate): String
    fun listening(usage: Usage): String
    fun data(bytes: Long): String
    companion object { fun of(context: Context, language: AppLanguage, zone: ZoneId): RadioTexts }
}
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/text/RadioTextsTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.text

import android.app.Application
import app.quranradio.R
import app.quranradio.radio.EndReason
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import app.quranradio.radio.StreamSource
import app.quranradio.radio.VoiceSnapshot
import app.quranradio.schedule.Programme
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.usage.Usage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RadioTextsTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val english = RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh)
    private val arabic = RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh)

    private val wanted = RadioState(wanted = true, online = true)
    private val held = wanted.copy(focus = Focus.HELD)
    private val call = VoiceSnapshot(callOrAssistant = true, guidance = true)

    /** Every row of the table "States": state, English, Arabic, and whether the button is Play. */
    @Test fun everyStateHasItsWords() {
        listOf(
            Row(RadioState(), "Stopped", "متوقف", true),
            Row(RadioState(end = EndReason.CARPLAY_MUSIC), "Stopped for CarPlay music", "توقّف لأن CarPlay يشغّل الصوت", true),
            Row(RadioState(end = EndReason.OTHER_APP), "Stopped for another app", "توقّف لأن تطبيقًا آخر يستخدم الصوت", true),
            Row(wanted.copy(gate = Gate.CARPLAY_MUSIC), "Waiting for CarPlay music to end", "في انتظار انتهاء موسيقى CarPlay", true),
            Row(wanted.copy(gate = Gate.CARPLAY_MUSIC, pauseFailed = true), "Pause CarPlay music first", "أوقف موسيقى CarPlay أولًا", true),
            Row(wanted.copy(focus = Focus.CHECKING), "Paused for a moment", "توقّف مؤقت", false),
            Row(wanted.copy(online = false), "Waiting for internet", "في انتظار الإنترنت", false),
            Row(wanted.copy(gate = Gate.OTHER_SOUND), "Waiting for other sound to end", "في انتظار انتهاء صوت آخر", false),
            Row(wanted.copy(gate = Gate.CARPLAY_PAUSE), "Pausing CarPlay music", "جارٍ إيقاف موسيقى CarPlay", false),
            Row(held.copy(voice = call), "Paused for a call or assistant", "توقّف مؤقت لمكالمة أو مساعد صوتي", false),
            Row(held.copy(voice = VoiceSnapshot(guidance = true)), "Paused for directions", "توقّف مؤقت لإرشادات الطريق", false),
            Row(wanted.copy(focus = Focus.LOST_FOR_NOW), "Paused for a moment", "توقّف مؤقت", false),
            Row(held.copy(player = PlayerPhase.RETRY_WAIT), "No sound from the station. Trying again", "لا يصل البث. جارٍ المحاولة مرة أخرى", false),
            Row(held.copy(player = PlayerPhase.CONNECTING), "Connecting", "جارٍ الاتصال", false),
            Row(held.copy(player = PlayerPhase.PLAYING), "Live", "مباشر", false),
        ).forEach { (state, inEnglish, inArabic, play) ->
            assertEquals(inEnglish, english.state(state))
            assertEquals(inArabic, arabic.state(state))
            assertEquals(inEnglish, play, english.offersPlay(state))
        }
    }

    private data class Row(val state: RadioState, val english: String, val arabic: String, val play: Boolean)

    @Test fun noTextIsMissingInArabic() {
        val sameInBoth = setOf("app_name") // checked below by its value
        R.string::class.java.fields.filter { it.name in ownStrings() }.forEach { field ->
            val id = field.getInt(null)
            val same = english.context.getString(id) == arabic.context.getString(id)
            assertFalse("${field.name} is not translated", same && field.name !in sameInBoth)
        }
        assertEquals("إذاعة القرآن الكريم", arabic.appName)
        assertEquals("Quran Radio", english.appName)
    }

    /** The app's own string names, read from its source, so that library strings are left out. */
    private fun ownStrings(): Set<String> = Regex("<string name=\"(\\w+)\"")
        .findAll(java.io.File("src/main/res/values/strings.xml").readText())
        .map { it.groupValues[1] }.toSet().also { assertTrue(it.size > 70) }

    @Test fun datesInBothLanguagesWithLatinDigits() {
        val day = LocalDate.parse("2026-12-24")
        assertEquals("Thu 24 December", english.shortDate(day))
        assertEquals("الخميس 24 ديسمبر", arabic.shortDate(day))
        assertEquals("15 Rajab 1448", english.hijri(day))
        assertEquals("15 رجب 1448", arabic.hijri(day))
        assertEquals("1 Ramadan 1448", english.hijri(LocalDate.parse("2027-02-08")))
    }

    private val evening = Programme(
        "أ", null, LocalDateTime.parse("2026-12-24T17:00"), LocalDateTime.parse("2026-12-24T17:27"),
    )

    @Test fun timesAreInTheCarsZoneAndStayInOnePiece() {
        ShadowSettings.set24HourTimeFormat(true)
        val car = RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh)
        assertEquals("\u206618:00 – 18:27\u2069", car.range(evening))
    }

    @Test fun timesFollowTheTwelveHourSetting() {
        ShadowSettings.set24HourTimeFormat(false)
        assertEquals("6:00 PM", RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh).startOf(evening))
        assertTrue(RadioTexts.of(testContext(), AppLanguage.ARABIC, riyadh).startOf(evening).startsWith("6:00 "))
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh)
        assertEquals("\u20666:00 – 6:27 PM\u2069", texts.range(evening))
        val overNoon = evening.copy(startCairo = LocalDateTime.parse("2026-12-24T10:30"))
        assertEquals("\u206611:30 AM – 6:27 PM\u2069", texts.range(overNoon))
        val sixInTheEvening = Instant.parse("2026-12-24T15:00:00Z")
        assertEquals("6:00", RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh).shortTime(sixInTheEvening))
    }

    @Test fun usage() {
        assertEquals("42 min", english.listening(Usage(sessionSeconds = 42 * 60 + 59)))
        assertEquals("1 h 5 min", english.listening(Usage(sessionSeconds = 65 * 60)))
        assertEquals("111 MB", english.data(111_900_000))
        assertEquals("1.2 GB", english.data(1_234_000_000))
    }

    @Test fun wholeNumbersHaveNoPointZero() {
        assertEquals("1 h", english.listening(Usage(sessionSeconds = 60 * 60)))
        assertEquals("1 GB", english.data(1_000_000_000))
        assertEquals("1 غ.ب", arabic.data(1_000_000_000))
    }

    /** Minutes, then how much is left and how long until, in both languages. */
    @Test fun minutesAndHoursHaveTheirOwnWords() = listOf(
        Triple(1L, "1 min", "دقيقة" to "دقيقة"),
        Triple(2L, "2 min", "دقيقتان" to "دقيقتين"),
        Triple(3L, "3 min", "3 دقائق" to "3 دقائق"),
        Triple(17L, "17 min", "17 دقيقة" to "17 دقيقة"),
        Triple(60L, "1 h", "ساعة" to "ساعة"),
        Triple(102L, "1 h 42 min", "ساعة و42 دقيقة" to "ساعة و42 دقيقة"),
        Triple(122L, "2 h 2 min", "ساعتان ودقيقتان" to "ساعتين ودقيقتين"),
        Triple(185L, "3 h 5 min", "3 ساعات و5 دقائق" to "3 ساعات و5 دقائق"),
        Triple(671L, "11 h 11 min", "11 ساعة و11 دقيقة" to "11 ساعة و11 دقيقة"),
    ).forEach { (minutes, inEnglish, inArabic) ->
        val now = Instant.EPOCH
        val then = now.plusSeconds(minutes * 60)
        assertEquals("$inEnglish left", english.timeLeft(now, then))
        assertEquals("in $inEnglish", english.timeUntil(now, then))
        assertEquals("باقي ${inArabic.first}", arabic.timeLeft(now, then))
        assertEquals("بعد ${inArabic.second}", arabic.timeUntil(now, then))
    }

    @Test fun startedMinutesCountAsWhole() {
        val now = Instant.EPOCH
        assertEquals("2 min left", english.timeLeft(now, now.plusSeconds(61)))
        assertEquals("1 min left", english.timeLeft(now, now.plusMillis(300)))
    }

    @Test fun streams() {
        assertEquals("Official stream", english.stream(StreamSource.OFFICIAL))
        assertEquals("البث البديل", arabic.stream(StreamSource.RELAY))
    }

    @Test @Config(qualifiers = "ar") fun theLanguageFollowsAnArabicCar() {
        assertTrue(RadioTexts.of(testContext(), AppLanguage.SAME_AS_CAR, riyadh).rightToLeft)
        assertFalse(RadioTexts.of(testContext(), AppLanguage.ENGLISH, riyadh).rightToLeft)
    }

    @Test @Config(qualifiers = "fr") fun anyOtherCarLanguageMeansEnglish() {
        val texts = RadioTexts.of(testContext(), AppLanguage.SAME_AS_CAR, riyadh)
        assertFalse(texts.rightToLeft)
        assertEquals("Stop", texts.stop)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.text.RadioTextsTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Too many arguments for 'fun of(context: Context): RadioTexts'` among the errors.

- [ ] **Step 3: Write the implementation**

Replace `app/src/main/kotlin/app/quranradio/text/RadioTexts.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.text

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.text.format.DateFormat
import app.quranradio.R
import app.quranradio.details.Prayer
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.EndReason
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.radio.StreamSource
import app.quranradio.schedule.CairoTime
import app.quranradio.schedule.Programme
import app.quranradio.settings.AppLanguage
import app.quranradio.usage.Usage
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale

/** Every text the app shows, in the app's own language, which can differ from the car's. */
class RadioTexts private constructor(
    /** For stringResource() and drawing in the app's language. */
    val context: Context,
    val rightToLeft: Boolean,
    private val zone: ZoneId,
) {
    // Digits are Latin (0-9) in both languages.
    private val locale = if (rightToLeft) Locale.forLanguageTag("ar-u-nu-latn") else Locale.ENGLISH
    private val clock = DateTimeFormatter.ofPattern(
        if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", locale,
    )

    private val shortClock = DateTimeFormatter.ofPattern(
        if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", locale,
    )

    operator fun get(id: Int): String = context.getString(id)
    fun format(id: Int, vararg values: String): String = context.getString(id, *values)

    val appName get() = this[R.string.app_name]
    val play get() = this[R.string.play]
    val stop get() = this[R.string.stop]

    /** The large button is Play when the radio is not wanted, and while it waits for CarPlay music. */
    fun offersPlay(state: RadioState) = !state.wanted || state.phase == Phase.YIELDED

    fun state(state: RadioState): String = this[
        when (state.phase) {
            Phase.STOPPED -> R.string.state_stopped
            Phase.GAVE_WAY ->
                if (state.end == EndReason.CARPLAY_MUSIC) R.string.state_gave_way_carplay
                else R.string.state_gave_way_other
            Phase.YIELDED -> if (state.pauseFailed) R.string.state_pause_failed else R.string.state_yielded
            Phase.CHECKING_SOUND -> R.string.state_paused
            Phase.WAITING_FOR_INTERNET -> R.string.state_waiting_internet
            Phase.WAITING_FOR_QUIET -> R.string.state_waiting_quiet
            Phase.PAUSING_CARPLAY -> R.string.state_pausing_carplay
            Phase.INTERRUPTED -> when {
                state.callMutes -> R.string.state_paused_call
                state.guidanceMutes -> R.string.state_paused_directions
                else -> R.string.state_paused
            }
            Phase.RETRYING -> R.string.state_retrying
            Phase.CONNECTING -> R.string.state_connecting
            Phase.PLAYING -> R.string.state_live
        }
    ]

    /** For a small widget. A state without its own short text already is short. */
    fun shortState(state: RadioState): String = when (state.phase) {
        Phase.GAVE_WAY ->
            if (state.end == EndReason.CARPLAY_MUSIC) R.string.short_gave_way_carplay else R.string.short_gave_way_other
        Phase.YIELDED -> if (state.pauseFailed) R.string.short_pause_failed else R.string.short_yielded
        Phase.WAITING_FOR_QUIET -> R.string.short_waiting_quiet
        Phase.PAUSING_CARPLAY -> R.string.short_pausing_carplay
        Phase.INTERRUPTED -> when {
            state.callMutes -> R.string.short_paused_call
            state.guidanceMutes -> R.string.short_paused_directions
            else -> null
        }
        Phase.RETRYING -> R.string.short_retrying
        else -> null
    }?.let(::get) ?: state(state)

    fun stream(source: StreamSource) =
        this[if (source == StreamSource.OFFICIAL) R.string.official_stream else R.string.relay_stream]

    fun prayer(prayer: Prayer) = this[
        when (prayer) {
            Prayer.FAJR -> R.string.fajr
            Prayer.DHUHR -> R.string.dhuhr
            Prayer.ASR -> R.string.asr
            Prayer.MAGHRIB -> R.string.maghrib
            Prayer.ISHA -> R.string.isha
        }
    ]

    fun method(method: PrayerMethod) = this[
        when (method) {
            PrayerMethod.AUTOMATIC -> R.string.automatic
            PrayerMethod.UMM_AL_QURA -> R.string.umm_al_qura
            PrayerMethod.EGYPTIAN -> R.string.egyptian
            PrayerMethod.MUSLIM_WORLD_LEAGUE -> R.string.muslim_world_league
        }
    ]

    /** In the car's local time and its 12-hour or 24-hour setting. */
    fun time(at: Instant): String = clock.format(at.atZone(zone))

    /** Without AM or PM, where there is little room and no doubt. */
    fun shortTime(at: Instant): String = shortClock.format(at.atZone(zone))

    fun startOf(programme: Programme) = time(CairoTime.instantOf(programme.startCairo))

    /** One piece that is always read from left to right, so its start and end never swap. AM or PM is said once. */
    fun range(programme: Programme): String {
        val start = CairoTime.instantOf(programme.startCairo)
        val end = CairoTime.instantOf(programme.endCairoExclusive)
        val sameHalf = start.atZone(zone).hour / 12 == end.atZone(zone).hour / 12
        return "\u2066${if (sameHalf) shortTime(start) else time(start)} – ${time(end)}\u2069"
    }

    fun shortRange(programme: Programme) = "\u2066" + shortTime(CairoTime.instantOf(programme.startCairo)) +
        " – " + shortTime(CairoTime.instantOf(programme.endCairoExclusive)) + "\u2069"

    /** The Arabic names of the days have no short form. */
    fun shortDate(date: LocalDate): String =
        DateTimeFormatter.ofPattern(if (rightToLeft) "EEEE d MMMM" else "EEE d MMMM", locale).format(date)

    fun hijri(date: LocalDate): String {
        val hijri = HijrahDate.from(date)
        val month = context.resources.getStringArray(R.array.hijri_months)[hijri.get(ChronoField.MONTH_OF_YEAR) - 1]
        return "${hijri.get(ChronoField.DAY_OF_MONTH)} $month ${hijri.get(ChronoField.YEAR)}"
    }

    /** "17 min left". Minutes are rounded up, so it never says 0 while something is still on. */
    fun timeLeft(from: Instant, to: Instant) = format(R.string.time_left, duration(minutes(from, to)))

    /** "in 1 h 42 min" */
    fun timeUntil(from: Instant, to: Instant) =
        format(R.string.time_until, duration(minutes(from, to), R.plurals.minutes_after, R.plurals.hours_after))

    fun listening(usage: Usage): String = duration(usage.sessionSeconds / 60)

    private fun minutes(from: Instant, to: Instant) =
        ((Duration.between(from, to).seconds + 59) / 60).coerceAtLeast(1)

    /** Arabic has its own word forms after "in", so there are two sets of them. */
    private fun duration(all: Long, minutes: Int = R.plurals.minutes, hours: Int = R.plurals.hours): String {
        fun count(id: Int, number: Long) = context.resources.getQuantityString(id, number.toInt(), "$number")
        val inHours = count(hours, all / 60)
        val inMinutes = count(minutes, all % 60)
        return when {
            all < 60 -> inMinutes
            all % 60 == 0L -> inHours
            else -> format(R.string.hours_minutes, inHours, inMinutes)
        }
    }

    /** "3.7 of 6 MB" */
    fun progress(bytes: Long, all: Long): String =
        format(R.string.progress, String.format(Locale.ENGLISH, "%.1f", bytes / 1e6), data(all))

    fun data(bytes: Long): String =
        if (bytes < 1_000_000_000) format(R.string.megabytes, "${bytes / 1_000_000}")
        else format(R.string.gigabytes, String.format(Locale.ENGLISH, "%.1f", bytes / 1e9).removeSuffix(".0"))

    companion object {
        fun of(context: Context, language: AppLanguage, zone: ZoneId): RadioTexts {
            val car = Resources.getSystem().configuration.locales[0].language
            val arabic = language == AppLanguage.ARABIC || (language == AppLanguage.SAME_AS_CAR && car == "ar")
            val config = Configuration(context.resources.configuration)
            config.setLocale(Locale.forLanguageTag(if (arabic) "ar" else "en"))
            config.setLayoutDirection(config.locales[0])
            return RadioTexts(context.createConfigurationContext(config), arabic, zone)
        }
    }
}
```

- [ ] **Step 4: Pass the language and the zone in the graph**

The setting itself is connected in Task 25.

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
import app.quranradio.schedule.StoredScheduleRepository
```

with

```kotlin
import app.quranradio.schedule.StoredScheduleRepository
import app.quranradio.settings.AppLanguage
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
    fun texts(): RadioTexts = RadioTexts.of(context)
```

with

```kotlin
    fun texts(): RadioTexts = RadioTexts.of(context, AppLanguage.SAME_AS_CAR, clocks.zone())
```

- [ ] **Step 5: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.text.RadioTextsTest" --tests "app.quranradio.radio.RadioServiceTest"
```

Expected: `BUILD SUCCESSFUL`, 20 tests passed.

- [ ] **Step 6: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/text/RadioTextsTest.kt \
  app/src/main/kotlin/app/quranradio/text/RadioTexts.kt \
  app/src/main/kotlin/app/quranradio/AppGraph.kt
git commit -m "Say everything in Arabic and English"
```

### Task 24: Programme picture

The schedule names a picture for each programme.
Only the main screen will show it, and only while it can be seen, so nothing here starts by itself.
Whatever goes wrong, there is simply no picture, and nothing else waits for it.

| Rule | Value |
|---|---|
| Address | HTTPS only, no redirect is followed, never logged |
| Body | At most 1.5 MB |
| Size | Decoded down to the shown size |
| On the disk | At most 8 MB in the cache folder, the oldest goes first, the file name is a SHA-256 of the address |
| Data | Every byte counts in the data totals |

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/picture/PictureApi.kt`
- Create: `app/src/main/kotlin/app/quranradio/picture/PictureStore.kt`
- Test: `app/src/test/kotlin/app/quranradio/picture/PictureApiTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/picture/PictureStoreTest.kt`

**Interfaces:**

- Consumes: `EventLog` (Task 4). `usage::addBytes` (21) is given to it in Task 25.
- Produces:

```kotlin
fun interface PictureSource { fun load(address: URL): ByteArray }   // throws IOException
class PictureApi(addBytes: (Long) -> Unit) : PictureSource
class PictureStore(folder: File, source: PictureSource, log: EventLog, io: CoroutineDispatcher = Dispatchers.IO, maxBytes: Long = 8_000_000) {
    suspend fun load(address: String, width: Int, height: Int): Bitmap?   // pixels, null for any failure
}
// Test helper: jpeg(width: Int, height: Int): ByteArray
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/picture/PictureApiTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CompletableFuture
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Talks to a small server on this Mac, never to the broadcaster. */
class PictureApiTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val request = CompletableFuture<List<String>>()
    private var bytes = 0L
    private val api = PictureApi { bytes += it }
    private val address = URL("http://127.0.0.1:${server.localPort}/picture.jpeg")

    private fun answer(head: String, body: ByteArray) {
        Thread {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                request.complete(generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList())
                try {
                    socket.getOutputStream().write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray() + body)
                } catch (_: IOException) { // the app stops reading an answer that is too large
                }
            }
        }.start()
    }

    @After fun close() = server.close()

    @Test fun sendsTheFixedNameAndCountsTheBytes() {
        val body = ByteArray(40_000) { it.toByte() }
        answer("200 OK\r\nContent-Length: 40000", body)
        assertArrayEquals(body, api.load(address))
        assertEquals("GET /picture.jpeg HTTP/1.1", request.get().first())
        assertTrue("User-Agent: QuranRadio/1.0" in request.get())
        assertEquals(40_000, bytes)
    }

    @Test fun anotherStatusFailsAndNoRedirectIsFollowed() {
        answer("302 Found\r\nLocation: http://127.0.0.1:1/other\r\nContent-Length: 0", ByteArray(0))
        assertEquals("status 302", assertThrows(IOException::class.java) { api.load(address) }.message)
    }

    @Test fun aLargePictureIsRefusedBeforeItIsLoaded() {
        answer("200 OK\r\nContent-Length: 1500001", ByteArray(10))
        assertThrows(IOException::class.java) { api.load(address) }
        assertEquals(0, bytes)
    }

    @Test fun aLargePictureWithoutALengthIsCutOff() {
        answer("200 OK", ByteArray(3_000_000))
        assertThrows(IOException::class.java) { api.load(address) }
        assertTrue("$bytes", bytes in 1_500_001L..1_520_000L)
    }

    @Test fun leavingTheScreenStopsTheDownload() {
        answer("200 OK", ByteArray(100))
        Thread.currentThread().interrupt()
        assertThrows(InterruptedIOException::class.java) { api.load(address) }
        assertEquals(0, bytes)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/picture/PictureStoreTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import android.app.Application
import android.graphics.Bitmap
import app.quranradio.FakeLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A real JPEG of this size. */
internal fun jpeg(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it)
}.toByteArray()

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real pictures
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PictureStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "pictures") }
    private val asked = mutableListOf<URL>()
    private var body: ByteArray? = null
    private val log = FakeLog()
    private val address = "https://example.invalid/%D8%A3.jpeg"

    private fun store(maxBytes: Long = 8_000_000) = PictureStore(
        folder, { asked += it; body ?: throw IOException("no answer") }, log, Dispatchers.Unconfined, maxBytes,
    )

    private fun size(bitmap: Bitmap?) = bitmap?.let { it.width to it.height }

    @Test fun thePictureIsDecodedDownToTheShownSize() = runTest {
        body = jpeg(1138, 640)
        assertEquals(480 to 270, size(store().load(address, 480, 270)))
        body = jpeg(254, 254)
        assertEquals("covers the width", 200 to 200, size(store().load("$address?square", 200, 100)))
        assertEquals("never enlarged", 254 to 254, size(store().load("$address?square", 480, 270)))
    }

    @Test fun aSavedPictureNeedsNoInternet() = runTest {
        body = jpeg(1138, 640)
        store().load(address, 480, 270)
        body = null
        assertNotNull(store().load(address, 480, 270))
        assertEquals(1, asked.size)
    }

    @Test fun onlyHttpsIsAsked() = runTest {
        listOf("http://example.invalid/a.jpeg", "ftp://example.invalid/a.jpeg", "picture.jpeg", "").forEach {
            assertNull(it, store().load(it, 480, 270))
        }
        assertTrue(asked.isEmpty())
    }

    @Test fun aFailedDownloadGivesNoPicture() = runTest {
        assertNull(store().load(address, 480, 270))
        assertEquals(1, asked.size)
    }

    @Test fun whatIsNoPictureIsNotSaved() = runTest {
        body = "<html>busy</html>".toByteArray()
        assertNull(store().load(address, 480, 270))
        assertTrue(folder.list().orEmpty().isEmpty())
    }

    @Test fun aBrokenSavedPictureIsLoadedAgain() = runTest {
        body = jpeg(1138, 640)
        store().load(address, 480, 270)
        folder.listFiles()!!.single().writeBytes(byteArrayOf(1, 2, 3))
        assertNotNull(store().load(address, 480, 270))
        assertEquals(2, asked.size)
    }

    @Test fun theOldestPictureGoesFirst() = runTest {
        body = jpeg(1138, 640)
        val limit = body!!.size * 2L
        listOf(1, 2).forEach {
            store(limit).load("$address?$it", 480, 270)
            File(folder, PictureStore.name("$address?$it")).setLastModified(it * 1_000L)
        }
        store(limit).load("$address?3", 480, 270)
        assertEquals(
            setOf(PictureStore.name("$address?2"), PictureStore.name("$address?3")), folder.list()!!.toSet(),
        )
    }

    @Test fun neitherTheFileNameNorTheLogHoldsTheAddress() = runTest {
        body = jpeg(1138, 640)
        store().load(address, 480, 270)
        body = null
        store().load("$address?other", 480, 270)
        assertTrue(folder.list()!!.single().matches(Regex("[0-9a-f]{64}")))
        assertEquals(listOf("No picture: IOException"), log.lines)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.picture.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'PictureApi'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/picture/PictureApi.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

/** Loads one picture as it was published. */
fun interface PictureSource {
    @Throws(IOException::class)
    fun load(address: URL): ByteArray
}

/** An ordinary request with the app's fixed name. Call it from a worker thread. */
class PictureApi(private val addBytes: (Long) -> Unit) : PictureSource {
    override fun load(address: URL): ByteArray {
        val connection = address.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("status $status")
            if (connection.contentLengthLong > MAX_BYTES) throw IOException(TOO_LARGE)
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpURLConnection): ByteArray {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        connection.inputStream.use { input ->
            while (true) {
                // The driver left the screen, so the rest is not worth its data.
                if (Thread.interrupted()) throw InterruptedIOException()
                val count = input.read(buffer)
                if (count < 0) break
                addBytes(count.toLong())
                body.write(buffer, 0, count)
                if (body.size() > MAX_BYTES) throw IOException(TOO_LARGE)
            }
        }
        return body.toByteArray()
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_BYTES = 1_500_000
        const val TOO_LARGE = "larger than 1.5 MB"
    }
}
```

Create `app/src/main/kotlin/app/quranradio/picture/PictureStore.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.picture

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import app.quranradio.log.EventLog
import java.io.File
import java.io.IOException
import java.net.URL
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Programme pictures for the main screen. Whatever goes wrong, there is simply no picture. */
class PictureStore(
    private val folder: File,
    private val source: PictureSource,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = 8_000_000,
) {
    /** The picture, just large enough to cover this size in pixels. The address is never logged. */
    suspend fun load(address: String, width: Int, height: Int): Bitmap? = runInterruptible(io) {
        try {
            val url = URL(address)
            if (url.protocol != "https") throw IOException("not HTTPS")
            val file = File(folder, name(address))
            saved(file, width, height) ?: fresh(url, file, width, height)
        } catch (e: IOException) {
            log.add("No picture: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun saved(file: File, width: Int, height: Int): Bitmap? {
        if (!file.exists()) return null
        return try {
            decode(file.readBytes(), width, height)
        } catch (_: IOException) { // the car lost power while it was written
            file.delete()
            null
        }
    }

    /** Decodes first, so that only a real picture is saved. */
    private fun fresh(url: URL, file: File, width: Int, height: Int): Bitmap {
        val bytes = source.load(url)
        return decode(bytes, width, height).also { save(file, bytes) }
    }

    private fun decode(bytes: ByteArray, width: Int, height: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            val full = info.size
            val scale = maxOf(width.toFloat() / full.width, height.toFloat() / full.height).coerceAtMost(1f)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(
                (full.width * scale).roundToInt().coerceAtLeast(1),
                (full.height * scale).roundToInt().coerceAtLeast(1),
            )
        }

    private fun save(file: File, bytes: ByteArray) {
        folder.mkdirs()
        val fresh = File(folder, "new.tmp")
        fresh.writeBytes(bytes)
        fresh.renameTo(file) // never a half-written picture
        dropOldest()
    }

    private fun dropOldest() {
        val files = folder.listFiles().orEmpty().sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) return
            total -= file.length()
            file.delete()
        }
    }

    companion object {
        /** A hash, because an address is no file name and does not belong on the disk. */
        internal fun name(address: String): String =
            MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.picture.*"
```

Expected: `BUILD SUCCESSFUL`, 13 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/picture/PictureApiTest.kt \
  app/src/test/kotlin/app/quranradio/picture/PictureStoreTest.kt \
  app/src/main/kotlin/app/quranradio/picture/PictureApi.kt \
  app/src/main/kotlin/app/quranradio/picture/PictureStore.kt
git commit -m "Load programme pictures"
```

## Phase 6: widgets

At the end the radio and the prayer times can be used from the home screen, with all settings taking effect.

### Task 25: Two widgets and the full graph

Plain `RemoteViews`, without Glance.
Play and Stop are two different intents, so an old widget can never do the opposite of its label.
The graph now also connects the settings, the usage meter, the pictures, the position and the widgets, so it is replaced as a whole.
A change between day and night redraws the widgets and touches nothing else.
A widget that would look the same is not sent again.

Each widget has six outer files around one body.
They set the direction, because the home screen may use another language, and the colours.
The colours are never set from code: a widget names them, and the home screen looks them up for day or night, also when this app is not running.
The files without an ending follow the car, and `_light` and `_dark` are for a fixed choice.
`widget_frame.xml` is an empty outer frame.
The home screen keeps the colours of a layout that it already shows, so each update puts a new child into the frame.

A widget cannot measure itself, and a line of Arabic is half as high again as one of Latin letters.
So `TextSize` measures each text with the same fonts, and the publisher sets only what fits whole.
`WidgetFitTest` lays every widget out in each size and language and with every state, and finds each letter that is cut.

| Widget | Size | What is there |
|---|---|---|
| "Play" | Below 250 dp in width or 90 dp in height | Only the button, over the whole widget |
| "Play" | From there on | The state in at most two short lines, the button, and the name if it fits |
| "On air" | Below 170 dp in height or 400 dp in width | The short words for the state |
| "On air" | Below 130 dp in height | No time of the programme |
| "On air" | Below 195 dp in height | No next programme |

A title of the station can be longer than any widget.
Only such a title may lose words at its end, always whole ones, and then ends with "…".

**Files:**

- Create: `app/src/main/res/values/widget_styles.xml`
- Create: `app/src/main/res/drawable/widget_background.xml`
- Create: `app/src/main/res/drawable/widget_play.xml`
- Create: `app/src/main/res/drawable/widget_stop.xml`
- Create: `app/src/main/res/layout/widget_frame.xml`
- Create: `app/src/main/res/layout/widget_compact_body.xml`
- Create: `app/src/main/res/layout/widget_compact_ltr.xml`
- Create: `app/src/main/res/layout/widget_compact_rtl.xml`
- Create: `app/src/main/res/layout/widget_compact_ltr_light.xml`
- Create: `app/src/main/res/layout/widget_compact_rtl_light.xml`
- Create: `app/src/main/res/layout/widget_compact_ltr_dark.xml`
- Create: `app/src/main/res/layout/widget_compact_rtl_dark.xml`
- Create: `app/src/main/res/layout/widget_wide_body.xml`
- Create: `app/src/main/res/layout/widget_wide_ltr.xml`
- Create: `app/src/main/res/layout/widget_wide_rtl.xml`
- Create: `app/src/main/res/layout/widget_wide_ltr_light.xml`
- Create: `app/src/main/res/layout/widget_wide_rtl_light.xml`
- Create: `app/src/main/res/layout/widget_wide_ltr_dark.xml`
- Create: `app/src/main/res/layout/widget_wide_rtl_dark.xml`
- Create: `app/src/main/res/xml/widget_compact.xml`
- Create: `app/src/main/res/xml/widget_wide.xml`
- Create: `app/src/main/kotlin/app/quranradio/widget/WidgetModel.kt`
- Create: `app/src/main/kotlin/app/quranradio/widget/TextSize.kt`
- Create: `app/src/main/kotlin/app/quranradio/widget/WidgetPublisher.kt`
- Create: `app/src/main/kotlin/app/quranradio/widget/WidgetProviders.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/kotlin/app/quranradio/AppGraph.kt`
- Test: `app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/TestApp.kt`
- Test: `app/src/test/kotlin/app/quranradio/AppGraphTest.kt`

**Interfaces:**

- Consumes: Everything from Tasks 15 to 24.
- Produces:

```kotlin
data class WidgetLook(val rightToLeft: Boolean, val appearance: Appearance)
data class WidgetModel(
    val name: String,
    val live: String?,             // "Live", in green
    val state: String?,            // any other state
    val shortState: String?,       // the same in at most two short lines
    val programmeLabel: String,
    val programmeTime: String?,
    val programmeShortTime: String?, // without AM and PM
    val programme: String?,
    val next: String?,
    val offersPlay: Boolean,
    val button: String,
    val look: WidgetLook,
)
fun widgetModel(radio: RadioState, details: Details, texts: RadioTexts, appearance: Appearance): WidgetModel
class TextSize(metrics: DisplayMetrics) {   // in dp
    fun width(text: String, sp: Float, medium: Boolean = false): Float
    fun height(text: String, sp: Float, medium: Boolean = false, widthDp: Float = Float.MAX_VALUE): Float
    fun shorten(text: String, sp: Float, medium: Boolean, widthDp: Float): String
}
class WidgetPublisher(context: Context, radio: () -> WidgetModel) { fun redraw(); fun redrawIfChanged() }
class CompactWidget : RadioWidget()
class WideWidget : RadioWidget()
class AppGraph(context: Context, testPlayer: StreamPlayer? = null, testSchedule: ScheduleSource? = null, testPictures: PictureSource? = null)
// Added to AppGraph: settings: Settings; usage: StoredUsageMeter; position: CarPosition; pictures: PictureStore; details: DetailsReader
// detailsNow: Flow<Details>; playForTheDriver(); accessGranted(): Boolean; openLicence(file: String): InputStream
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import app.quranradio.FakeClocks
import app.quranradio.R
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.eventually
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioService
import app.quranradio.radio.RadioState
import app.quranradio.radio.StopReceiver
import app.quranradio.radio.StreamSource
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WidgetTest {
    private val context = testContext()
    private val app = shadowOf(context as Application)
    private val clocks = FakeClocks()
    private val details = DetailsReader(
        clocks.clocks, FakeSchedule(), { Position(21.42, 39.83, Instant.EPOCH) }, { PrayerMethod.AUTOMATIC },
        LocalDate.parse("2026-12-24"),
    )
    private val playing = RadioState(
        wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING, source = StreamSource.RELAY,
    )
    private val yielded = playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_MUSIC, player = PlayerPhase.IDLE)

    @Before fun prepare() {
        ShadowSettings.set24HourTimeFormat(true)
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
    }

    private fun model(
        state: RadioState,
        language: AppLanguage = AppLanguage.ENGLISH,
        appearance: Appearance = Appearance.SAME_AS_CAR,
    ) = widgetModel(state, details.read(), RadioTexts.of(context, language, clocks.clocks.zone()), appearance)

    private fun publisher(model: WidgetModel) = WidgetPublisher(context) { model }

    private fun wide(state: RadioState, heightDp: Int = 0, language: AppLanguage = AppLanguage.ENGLISH): View {
        val model = model(state, language)
        return publisher(model).wide(model, heightDp).apply(context, FrameLayout(context))
    }

    private fun compact(state: RadioState, widthDp: Int = 0, heightDp: Int = 0, language: AppLanguage = AppLanguage.ENGLISH): View {
        val model = model(state, language)
        return publisher(model).compact(model, widthDp, heightDp).apply(context, FrameLayout(context))
    }

    /** The text of a line, or null when the line is left out. */
    private fun View.line(id: Int): String? =
        findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    /** The word on the one button that is shown. */
    private fun View.button(): String = listOf(
        R.id.widget_play to R.id.widget_play_text, R.id.widget_stop to R.id.widget_stop_text,
    ).single { (button, _) -> findViewById<View>(button).visibility == View.VISIBLE }.let { (_, text) -> line(text)!! }

    private fun View.click(id: Int): Intent? {
        findViewById<View>(id).performClick()
        return app.nextStartedService ?: app.nextStartedActivity ?: app.broadcastIntents.lastOrNull()
    }

    @Test fun wideWhilePlaying() {
        val view = wide(playing)
        assertNull(view.line(R.id.widget_name))
        assertEquals("Live", view.line(R.id.widget_live))
        assertNull(view.line(R.id.widget_state))
        assertEquals("Scheduled  \u206612:30 – 13:10\u2069", view.line(R.id.widget_programme_time))
        assertEquals("أ", view.line(R.id.widget_programme))
        assertEquals("13:30  \u2067ب\u2069", view.line(R.id.widget_next))
        assertEquals("Stop", view.button())
    }

    @Test fun silentWidgetsShowOnlyNameStateAndPlay() {
        listOf(RadioState() to "Stopped", yielded to "Waiting for CarPlay music to end").forEach { (state, words) ->
            val view = wide(state)
            assertEquals("Quran Radio", view.line(R.id.widget_name))
            assertEquals(words, view.line(R.id.widget_state))
            assertEquals("Play", view.button())
            listOf(
                R.id.widget_live, R.id.widget_programme_time, R.id.widget_programme, R.id.widget_next,
            ).forEach { assertNull(view.line(it)) }
        }
    }

    @Test fun aLowWidgetDropsTheNextProgramme() {
        val low = wide(playing, 194)
        assertNull(low.line(R.id.widget_next))
        assertEquals("أ", low.line(R.id.widget_programme))
        assertEquals("Stop", low.button())
        assertEquals("13:30  \u2067ب\u2069", wide(playing, 195).line(R.id.widget_next))
        assertNull(wide(playing, WidgetPublisher.TIME_FROM_DP - 1).line(R.id.widget_programme_time))
    }

    @Test fun compactShowsNameStateAndButton() {
        val view = compact(playing, 253, 120)
        assertEquals("Quran Radio", view.line(R.id.widget_name))
        assertEquals("Live", view.line(R.id.widget_live))
        assertEquals("Stop", view.button())
        assertNull("no room for the name", compact(yielded, 253, 100, AppLanguage.ARABIC).line(R.id.widget_name))
        assertEquals("Live", compact(playing, 253, 100).line(R.id.widget_live))
        assertEquals("Waiting for CarPlay", compact(yielded, 253, 100).line(R.id.widget_state))
    }

    @Test fun oneCellIsOnlyTheButton() {
        listOf(150 to 50, 253 to 50, 150 to 100).forEach { (width, height) ->
            val stop = compact(playing, width, height)
            assertEquals("Stop", stop.line(R.id.widget_only_stop_text))
            listOf(R.id.widget_words, R.id.widget_play, R.id.widget_stop, R.id.widget_only_play)
                .forEach { assertEquals(View.GONE, stop.findViewById<View>(it).visibility) }
            assertEquals("Play", compact(yielded, width, height).line(R.id.widget_only_play_text))
        }
        assertEquals(StopReceiver::class.java.name, compact(playing, 150, 50).click(R.id.widget_root)!!.component!!.className)
    }

    /** Android works the direction out when it measures. */
    private fun View.resolvedDirection(): Int {
        measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        return findViewById<View>(R.id.widget_root).layoutDirection
    }

    @Test fun arabicUsesTheRightToLeftLayout() {
        listOf(wide(playing, language = AppLanguage.ARABIC), compact(playing, language = AppLanguage.ARABIC)).forEach {
            assertEquals(View.LAYOUT_DIRECTION_RTL, it.resolvedDirection())
            assertEquals("إيقاف", it.button())
        }
        assertEquals(View.LAYOUT_DIRECTION_LTR, wide(playing).resolvedDirection())
    }

    @Test fun playAndStopDoWhatTheySay() {
        assertEquals(RadioService::class.java.name, wide(RadioState()).click(R.id.widget_play)!!.component!!.className)
        assertEquals(RadioService::class.java.name, wide(yielded).click(R.id.widget_play)!!.component!!.className)
        assertEquals(StopReceiver::class.java.name, wide(playing).click(R.id.widget_stop)!!.component!!.className)
        assertEquals(StopReceiver::class.java.name, compact(playing).click(R.id.widget_root)!!.component!!.className)
        assertEquals(MainActivity::class.java.name, wide(playing).click(R.id.widget_root)!!.component!!.className)
    }

    @Test fun placedWidgetsAreRedrawnAndAnOldStopStartsNothing() {
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WideWidget::class.java, R.layout.widget_wide_ltr)
        eventually { app.nextStartedService != null } // placing it so soon after the boot counts as a boot trigger
        StopReceiver().onReceive(context, Intent())
        onMain { context.graph.redrawWidgets().join() }
        assertEquals("Stopped", shadowOf(manager).getViewFor(id).line(R.id.widget_state))
        assertNull(app.nextStartedService)
    }

    @Test fun aWidgetUpdateSoonAfterTheBootStartsTheRadio() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        WideWidget().onUpdate(context, AppWidgetManager.getInstance(context), intArrayOf(1))
        eventually { app.peekNextStartedService() != null }
        assertEquals(RadioService::class.java.name, app.nextStartedService.component!!.className)
        WideWidget().onAppWidgetOptionsChanged(context, AppWidgetManager.getInstance(context), 1, Bundle())
        onMain { context.graph.redrawWidgets().join() }
        assertNull(app.nextStartedService)
    }

    @Test fun onlyChangesAreDrawn() {
        var model = model(playing)
        var reads = 0
        val publisher = WidgetPublisher(context) { reads++; model }
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(CompactWidget::class.java, R.layout.widget_compact_ltr)
        publisher.redrawIfChanged()
        val first = shadowOf(manager).getViewFor(id)
        assertEquals("Live", first.line(R.id.widget_live))
        val afterFirst = reads
        publisher.redrawIfChanged()
        assertEquals("one look, no drawing", afterFirst + 1, reads)
        model = model(yielded)
        publisher.redrawIfChanged()
        assertEquals("Play", shadowOf(manager).getViewFor(id).button())
    }

    private val dayText = 0xFF0D1F18.toInt()
    private val nightText = 0xFFEAF2EC.toInt()

    private fun View.textColour() = findViewById<TextView>(R.id.widget_programme).currentTextColor

    private fun drawn(appearance: Appearance) = model(playing, appearance = appearance).let {
        publisher(it).wide(it, 0).apply(context, FrameLayout(context)).textColour()
    }

    /** The colours come from the layout, so the home screen finds them without this app. */
    @Test fun theCarDecidesTheColoursUnlessTheDriverDid() {
        RuntimeEnvironment.setQualifiers("+notnight")
        assertEquals(listOf(dayText, dayText, nightText), Appearance.entries.map(::drawn))
        RuntimeEnvironment.setQualifiers("+night")
        assertEquals(listOf(nightText, dayText, nightText), Appearance.entries.map(::drawn))
    }

    @Test fun aPlacedWidgetTakesTheNewColoursWithTheNextUpdate() {
        RuntimeEnvironment.setQualifiers("+notnight")
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WideWidget::class.java, R.layout.widget_wide_ltr)
        val publisher = publisher(model(playing))
        publisher.redraw()
        assertEquals(dayText, shadowOf(manager).getViewFor(id).textColour())
        RuntimeEnvironment.setQualifiers("+night")
        publisher.redraw()
        assertEquals(nightText, shadowOf(manager).getViewFor(id).textColour())
    }
}
```

Create `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.Application
import android.view.View
import android.view.View.MeasureSpec.makeMeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import app.quranradio.FakeClocks
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.EndReason
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.Phase
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import app.quranradio.radio.VoiceSnapshot
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lays every widget out as the home screen does, in each size and language and with each text. */
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WidgetFitTest {
    private val context = testContext()
    private val clocks = FakeClocks(now = "2026-12-24T12:30:00Z")
    private val reader = DetailsReader(
        clocks.clocks, FakeSchedule(), { Position(21.42, 39.83, Instant.EPOCH) }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )
    private val publisher = WidgetPublisher(context) { error("") }
    private val faults = mutableListOf<String>()

    private val playing = RadioState(wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING)
    private val states = listOf(
        playing,
        RadioState(),
        RadioState(end = EndReason.CARPLAY_MUSIC),
        RadioState(end = EndReason.OTHER_APP),
        playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_MUSIC),
        playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_MUSIC, pauseFailed = true),
        playing.copy(focus = Focus.CHECKING),
        playing.copy(online = false),
        playing.copy(focus = Focus.NONE, gate = Gate.OTHER_SOUND),
        playing.copy(focus = Focus.NONE, gate = Gate.CARPLAY_PAUSE),
        playing.copy(voice = VoiceSnapshot(callOrAssistant = true)),
        playing.copy(voice = VoiceSnapshot(guidance = true)),
        playing.copy(focus = Focus.LOST_FOR_NOW),
        playing.copy(player = PlayerPhase.RETRY_WAIT),
        playing.copy(player = PlayerPhase.CONNECTING),
    )

    private val languages = listOf(AppLanguage.ENGLISH, AppLanguage.ARABIC)
    private fun texts(language: AppLanguage) = RadioTexts.of(context, language, clocks.clocks.zone())

    /** Not isShown: it is false for every view that is in no window. */
    private fun View.visible(): List<View> = when {
        visibility != View.VISIBLE -> emptyList()
        this is ViewGroup -> listOf(this) + (0..<childCount).flatMap { getChildAt(it).visible() }
        else -> listOf(this)
    }

    private fun check(widget: RemoteViews, width: Int, height: Int, what: String): View {
        val density = context.resources.displayMetrics.density
        val exactly = { dp: Int -> makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY) }
        val view = widget.apply(context, FrameLayout(context))
        view.measure(exactly(width), exactly(height))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val shown = view.visible().filterIsInstance<TextView>()
        assertTrue(what, shown.isNotEmpty())
        shown.forEach { text ->
            val say = "$what in $width x $height: \"${text.text}\""
            val lines = text.layout
            if (lines == null || text.height < lines.height) faults += "$say has ${text.height} of ${lines?.height} px"
            if (lines != null) {
                if ((0..<lines.lineCount).any { lines.getEllipsisCount(it) > 0 }) faults += "$say is shortened"
                if (lines.getLineEnd(lines.lineCount - 1) < text.text.length) faults += "$say loses its end"
                // A long word that does not fit is broken in its middle.
                val breaks = (0..<lines.lineCount - 1).map { lines.getLineEnd(it) }
                if (breaks.any { text.text[it - 1] != ' ' }) faults += "$say breaks a word"
            }
            var parent = text.parent as? View
            var top = text.top
            while (parent != null) {
                if (top < 0 || top + text.height > parent.height) {
                    faults += "$say leaves its place"
                    break
                }
                top += parent.top
                parent = parent.parent as? View
            }
        }
        return view
    }

    private fun assertNoFaults() = assertEquals("", faults.distinct().joinToString("\n"))

    @Test fun everyStateIsHere() = assertEquals(Phase.entries.toSet(), states.map { it.phase }.toSet())

    private fun radioWidgets(work: (WidgetModel, String) -> Unit) = languages.forEach { language ->
        states.forEach { work(widgetModel(it, reader.read(), texts(language), Appearance.SAME_AS_CAR), "$language ${it.phase}") }
    }

    @Test fun theSmallRadioWidget() {
        radioWidgets { model, what ->
            for (width in listOf(110, 150, 249, 250, 253, 300, 440)) for (height in listOf(40, 41, 42, 50, 89, 90, 100, 120, 193)) {
                check(publisher.compact(model, width, height), width, height, what)
            }
        }
        assertNoFaults()
    }

    @Test fun theOnAirWidget() {
        radioWidgets { short, what ->
            // A title of the station can be longer than any widget. Whole words are left out then.
            val model = short.copy(
                programme = short.programme?.let { "حديث المساء عن الكتب والمكتبات القديمة في مصر" },
                next = short.next?.let { "1:30 PM  \u2067جولة طويلة في كتاب من كتب التراث العربي\u2069" },
            )
            for (width in listOf(250, 300, 399, 400, 440, 600)) for (height in listOf(110, 129, 130, 169, 170, 193, 194, 195, 250)) {
                check(publisher.wide(model, height, width), width, height, what)
            }
        }
        assertNoFaults()
    }
}
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.widget.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'WidgetPublisher'` among the errors.

- [ ] **Step 3: Write the widget resources**

Create `app/src/main/res/values/widget_styles.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<resources>
    <!-- The home screen looks these up itself, so a widget follows the car even when the app is not running. -->
    <attr name="widgetGround" format="color" />
    <attr name="widgetText" format="color" />
    <attr name="widgetSecondText" format="color" />
    <attr name="widgetSound" format="color" />
    <attr name="widgetOnSound" format="color" />
    <attr name="widgetTime" format="color" />
    <attr name="widgetOnAir" format="color" />

    <style name="WidgetAsCar">
        <item name="widgetGround">@color/widget_ground</item>
        <item name="widgetText">@color/text</item>
        <item name="widgetSecondText">@color/second_text</item>
        <item name="widgetSound">@color/sound</item>
        <item name="widgetOnSound">@color/on_sound</item>
        <item name="widgetTime">@color/time</item>
        <item name="widgetOnAir">@color/on_air</item>
    </style>

    <style name="WidgetDark">
        <item name="widgetGround">@color/night_widget_ground</item>
        <item name="widgetText">@color/night_text</item>
        <item name="widgetSecondText">@color/night_second_text</item>
        <item name="widgetSound">@color/night_sound</item>
        <item name="widgetOnSound">@color/night_on_sound</item>
        <item name="widgetTime">@color/night_time</item>
        <item name="widgetOnAir">@color/night_on_air</item>
    </style>

    <style name="WidgetLight">
        <item name="widgetGround">@color/day_widget_ground</item>
        <item name="widgetText">@color/day_text</item>
        <item name="widgetSecondText">@color/day_second_text</item>
        <item name="widgetSound">@color/day_sound</item>
        <item name="widgetOnSound">@color/day_on_sound</item>
        <item name="widgetTime">@color/day_time</item>
        <item name="widgetOnAir">@color/day_on_air</item>
    </style>

    <style name="WidgetLine">
        <item name="android:layout_width">match_parent</item>
        <item name="android:layout_height">wrap_content</item>
        <item name="android:breakStrategy">simple</item> <!-- as TextSize measures -->
        <item name="android:ellipsize">end</item>
        <item name="android:gravity">start</item>
        <item name="android:includeFontPadding">false</item>
        <item name="android:maxLines">1</item>
        <item name="android:textColor">?attr/widgetText</item>
        <item name="android:textSize">24sp</item>
    </style>

    <style name="WidgetSecondLine" parent="WidgetLine">
        <item name="android:textColor">?attr/widgetSecondText</item>
    </style>

    <!-- Medium, the heavier of the two weights that can be read at a glance. -->
    <style name="WidgetTitle" parent="WidgetLine">
        <item name="android:fontFamily">sans-serif-medium</item>
        <item name="android:textSize">32sp</item>
    </style>

    <style name="WidgetButton">
        <item name="android:layout_height">match_parent</item>
        <item name="android:gravity">center</item>
        <item name="android:orientation">vertical</item>
    </style>

    <style name="WidgetButtonText" parent="WidgetLine">
        <item name="android:layout_width">wrap_content</item>
        <item name="android:fontFamily">sans-serif-medium</item>
    </style>
</resources>
```

Create `app/src/main/res/drawable/widget_background.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="?attr/widgetGround" />
    <corners android:radius="18dp" />
</shape>
```

Create `app/src/main/res/drawable/widget_play.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="?attr/widgetSound" />
    <corners android:radius="13dp" />
</shape>
```

Create `app/src/main/res/drawable/widget_stop.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="?attr/widgetOnAir" />
    <corners android:radius="13dp" />
</shape>
```

Create `app/src/main/res/layout/widget_frame.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_frame"
    android:layout_width="match_parent"
    android:layout_height="match_parent" />
```

Create `app/src/main/res/layout/widget_compact_body.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/widget_background"
    android:baselineAligned="false"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingStart="16dp"
    android:paddingTop="4dp"
    android:paddingEnd="8dp"
    android:paddingBottom="4dp">

    <LinearLayout
        android:id="@+id/widget_words"
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginEnd="8dp"
        android:layout_weight="1"
        android:orientation="vertical">

        <TextView
            android:id="@+id/widget_name"
            style="@style/WidgetLine"
            android:textSize="20sp" />

        <TextView
            android:id="@+id/widget_live"
            style="@style/WidgetLine"
            android:fontFamily="sans-serif-medium"
            android:textColor="?attr/widgetSound" />

        <TextView
            android:id="@+id/widget_state"
            style="@style/WidgetSecondLine"
            android:fontFamily="sans-serif-medium"
            android:maxLines="2" />
    </LinearLayout>

    <LinearLayout
        android:id="@+id/widget_play"
        style="@style/WidgetButton"
        android:layout_width="80dp"
        android:background="@drawable/widget_play">

        <ImageView
            android:id="@+id/widget_play_icon"
            android:layout_width="35dp"
            android:layout_height="35dp"
            android:contentDescription="@null"
            android:src="@drawable/ic_play"
            android:tint="?attr/widgetOnSound" />

        <TextView
            android:id="@+id/widget_play_text"
            style="@style/WidgetButtonText"
            android:textColor="?attr/widgetOnSound" />
    </LinearLayout>

    <LinearLayout
        android:id="@+id/widget_stop"
        style="@style/WidgetButton"
        android:layout_width="80dp"
        android:background="@drawable/widget_stop">

        <ImageView
            android:id="@+id/widget_stop_icon"
            android:layout_width="35dp"
            android:layout_height="35dp"
            android:contentDescription="@null"
            android:src="@drawable/ic_stop"
            android:tint="?attr/widgetText" />

        <TextView
            android:id="@+id/widget_stop_text"
            style="@style/WidgetButtonText"
            android:textColor="?attr/widgetText" />
    </LinearLayout>

    <!-- The whole widget, when there is no room for words. -->
    <LinearLayout
        android:id="@+id/widget_only_play"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:background="@drawable/widget_play"
        android:gravity="center"
        android:orientation="horizontal">

        <ImageView
            android:layout_width="35dp"
            android:layout_height="35dp"
            android:contentDescription="@null"
            android:src="@drawable/ic_play"
            android:tint="?attr/widgetOnSound" />

        <TextView
            android:id="@+id/widget_only_play_text"
            style="@style/WidgetButtonText"
            android:layout_marginStart="8dp"
            android:textColor="?attr/widgetOnSound" />
    </LinearLayout>

    <!-- The whole widget, when there is no room for words. -->
    <LinearLayout
        android:id="@+id/widget_only_stop"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:background="@drawable/widget_stop"
        android:gravity="center"
        android:orientation="horizontal">

        <ImageView
            android:layout_width="35dp"
            android:layout_height="35dp"
            android:contentDescription="@null"
            android:src="@drawable/ic_stop"
            android:tint="?attr/widgetText" />

        <TextView
            android:id="@+id/widget_only_stop_text"
            style="@style/WidgetButtonText"
            android:layout_marginStart="8dp"
            android:textColor="?attr/widgetText" />
    </LinearLayout>
</LinearLayout>
```

Create `app/src/main/res/layout/widget_compact_ltr.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetAsCar">

    <include layout="@layout/widget_compact_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_compact_rtl.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetAsCar">

    <include layout="@layout/widget_compact_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_compact_ltr_light.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetLight">

    <include layout="@layout/widget_compact_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_compact_rtl_light.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetLight">

    <include layout="@layout/widget_compact_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_compact_ltr_dark.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetDark">

    <include layout="@layout/widget_compact_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_compact_rtl_dark.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetDark">

    <include layout="@layout/widget_compact_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_wide_body.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/widget_background"
    android:baselineAligned="false"
    android:orientation="horizontal"
    android:paddingStart="20dp"
    android:paddingTop="8dp"
    android:paddingEnd="12dp"
    android:paddingBottom="8dp">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_marginEnd="12dp"
        android:layout_weight="1"
        android:gravity="center_vertical"
        android:orientation="vertical">

        <TextView
            android:id="@+id/widget_name"
            style="@style/WidgetTitle" />

        <TextView
            android:id="@+id/widget_live"
            style="@style/WidgetLine"
            android:fontFamily="sans-serif-medium"
            android:textColor="?attr/widgetSound" />

        <TextView
            android:id="@+id/widget_state"
            style="@style/WidgetSecondLine"
            android:maxLines="2" />

        <TextView
            android:id="@+id/widget_programme"
            style="@style/WidgetTitle"
            android:textAlignment="viewStart"
            android:textDirection="rtl" />

        <TextView
            android:id="@+id/widget_programme_time"
            style="@style/WidgetLine" />

        <TextView
            android:id="@+id/widget_next"
            style="@style/WidgetSecondLine" />
    </LinearLayout>

    <LinearLayout
        android:id="@+id/widget_play"
        style="@style/WidgetButton"
        android:layout_width="wrap_content"
        android:minWidth="76dp"
        android:background="@drawable/widget_play">

        <ImageView
            android:id="@+id/widget_play_icon"
            android:layout_width="35dp"
            android:layout_height="35dp"
            android:contentDescription="@null"
            android:src="@drawable/ic_play"
            android:tint="?attr/widgetOnSound" />

        <TextView
            android:id="@+id/widget_play_text"
            style="@style/WidgetButtonText"
            android:textColor="?attr/widgetOnSound" />
    </LinearLayout>

    <LinearLayout
        android:id="@+id/widget_stop"
        style="@style/WidgetButton"
        android:layout_width="wrap_content"
        android:minWidth="76dp"
        android:background="@drawable/widget_stop">

        <ImageView
            android:id="@+id/widget_stop_icon"
            android:layout_width="35dp"
            android:layout_height="35dp"
            android:contentDescription="@null"
            android:src="@drawable/ic_stop"
            android:tint="?attr/widgetText" />

        <TextView
            android:id="@+id/widget_stop_text"
            style="@style/WidgetButtonText"
            android:textColor="?attr/widgetText" />
    </LinearLayout>
</LinearLayout>
```

Create `app/src/main/res/layout/widget_wide_ltr.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetAsCar">

    <include layout="@layout/widget_wide_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_wide_rtl.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetAsCar">

    <include layout="@layout/widget_wide_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_wide_ltr_light.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetLight">

    <include layout="@layout/widget_wide_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_wide_rtl_light.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetLight">

    <include layout="@layout/widget_wide_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_wide_ltr_dark.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetDark">

    <include layout="@layout/widget_wide_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_wide_rtl_dark.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetDark">

    <include layout="@layout/widget_wide_body" />
</FrameLayout>
```

Create `app/src/main/res/xml/widget_compact.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="110dp"
    android:minHeight="40dp"
    android:targetCellWidth="2"
    android:targetCellHeight="1"
    android:resizeMode="horizontal|vertical"
    android:updatePeriodMillis="0"
    android:widgetCategory="home_screen"
    android:initialLayout="@layout/widget_compact_ltr" />
```

Create `app/src/main/res/xml/widget_wide.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="250dp"
    android:minHeight="110dp"
    android:targetCellWidth="4"
    android:targetCellHeight="2"
    android:resizeMode="horizontal|vertical"
    android:updatePeriodMillis="0"
    android:widgetCategory="home_screen"
    android:initialLayout="@layout/widget_wide_ltr" />
```

- [ ] **Step 4: Write the model, the measuring, the publisher and the two providers**

Create `app/src/main/kotlin/app/quranradio/widget/WidgetModel.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.settings.Appearance
import app.quranradio.text.RadioTexts

/** Which layout file a widget needs. */
data class WidgetLook(val rightToLeft: Boolean, val appearance: Appearance)

/** What the two radio widgets show. A missing line is left out. */
data class WidgetModel(
    val name: String,
    val live: String?,             // "Live", in green
    val state: String?,            // any other state
    val shortState: String?,       // the same in at most two short lines
    val programmeLabel: String,
    val programmeTime: String?,
    val programmeShortTime: String?, // without AM and PM
    val programme: String?,
    val next: String?,
    val offersPlay: Boolean,
    val button: String,
    val look: WidgetLook,
)

fun widgetModel(radio: RadioState, details: Details, texts: RadioTexts, appearance: Appearance): WidgetModel {
    val offersPlay = texts.offersPlay(radio)
    val shown = details.takeUnless { offersPlay } // old programme data never stays on a silent widget
    val now = shown?.programme?.now
    val playing = radio.phase == Phase.PLAYING
    return WidgetModel(
        name = texts.appName,
        live = texts.state(radio).takeIf { playing },
        state = texts.state(radio).takeUnless { playing },
        shortState = texts.shortState(radio).takeUnless { playing },
        programmeLabel = texts[R.string.scheduled],
        programmeTime = now?.let(texts::range),
        programmeShortTime = now?.let(texts::shortRange),
        programme = now?.title,
        next = shown?.programme?.next?.let {
            // The signs U+2067 and U+2069 keep the Arabic title in one piece in both languages.
            "${texts.startOf(it)}  \u2067${it.title}\u2069"
        },
        offersPlay = offersPlay,
        button = if (offersPlay) texts.play else texts.stop,
        look = WidgetLook(texts.rightToLeft, appearance),
    )
}
```

Create `app/src/main/kotlin/app/quranradio/widget/TextSize.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import kotlin.math.ceil

/**
 * How much room a line of a widget needs, in dp. A widget cannot measure itself, and Arabic lines are half as high
 * again as Latin ones. The home screen draws with the same fonts, so what is measured here is true there.
 */
class TextSize(private val metrics: DisplayMetrics) {
    private val paint = TextPaint()

    fun width(text: String, sp: Float, medium: Boolean = false): Float =
        ceil(paint(sp, medium).measureText(text)) / metrics.density

    fun height(text: String, sp: Float, medium: Boolean = false, widthDp: Float = Float.MAX_VALUE): Float {
        val width = (widthDp * metrics.density).toInt().coerceIn(1, 100_000)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint(sp, medium), width)
            .setIncludePad(false)
            .setUseLineSpacingFromFallbacks(true)
            .build()
        return layout.height / metrics.density
    }

    /**
     * Leaves out whole words at the end until the text fits. Android would cut within an Arabic word, and the
     * letter there takes another shape that no longer fits.
     */
    fun shorten(text: String, sp: Float, medium: Boolean, widthDp: Float): String {
        if (width(text, sp, medium) <= widthDp) return text
        val end = if (text.endsWith(ISOLATE_END)) ISOLATE_END else ""
        return generateSequence(text.trimEnd()) { it.substringBeforeLast(' ', "").trimEnd().ifEmpty { null } }
            .drop(1).map { "$it…$end" }.firstOrNull { width(it, sp, medium) <= widthDp } ?: text
    }

    private fun paint(sp: Float, medium: Boolean) = paint.apply {
        typeface = if (medium) MEDIUM else Typeface.DEFAULT
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
    }

    private companion object {
        const val ISOLATE_END = "\u2069"
        val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
```

Create `app/src/main/kotlin/app/quranradio/widget/WidgetPublisher.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import app.quranradio.R
import app.quranradio.radio.RadioService
import app.quranradio.ui.MainActivity

/**
 * Draws the widgets. Play and Stop are two different actions, so an old widget never does the opposite.
 * No colour is set here: the layouts name them, and the home screen looks them up for day or night.
 */
class WidgetPublisher(private val context: Context, private val radio: () -> WidgetModel) {
    private val manager = AppWidgetManager.getInstance(context)

    private val size = TextSize(context.resources.displayMetrics)

    private var drawnRadio: WidgetModel? = null

    fun redrawIfChanged() {
        if (radio() != drawnRadio) redraw()
    }

    fun redraw() {
        val compact = ids(CompactWidget::class.java)
        val wide = ids(WideWidget::class.java)
        if (compact.isEmpty() && wide.isEmpty()) return
        val model = radio().also { drawnRadio = it }
        compact.forEach { manager.updateAppWidget(it, framed(compact(model, widthOf(it), heightOf(it)))) }
        wide.forEach { manager.updateAppWidget(it, framed(wide(model, heightOf(it), widthOf(it)))) }
    }

    /** The home screen keeps the colours of a layout that it knows. A new child makes it look them up again. */
    private fun framed(widget: RemoteViews) = RemoteViews(context.packageName, R.layout.widget_frame).apply {
        removeAllViews(R.id.widget_frame)
        addView(R.id.widget_frame, widget)
    }

    private fun ids(provider: Class<*>) = manager.getAppWidgetIds(ComponentName(context, provider))

    /** In dp, or 0 when the home screen does not say. */
    private fun heightOf(id: Int) =
        manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

    private fun widthOf(id: Int) =
        manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)

    /** One cell is too small for words beside the button, and half a word helps nobody. Then it is only the button. */
    internal fun compact(model: WidgetModel, widthDp: Int, heightDp: Int): RemoteViews = views(COMPACT, model.look).apply {
        val small = widthDp in 1..<WORDS_FROM_WIDTH_DP || heightDp in 1..<WORDS_FROM_DP
        val room = Room(widthDp, 112f, heightDp, 8)
        show(R.id.widget_words, !small)
        setLine(R.id.widget_live, model.live)
        setLine(R.id.widget_state, model.shortState)
        room.take(model.live ?: model.shortState, 24f, medium = true, lines = 2)
        setLine(R.id.widget_name, room.take(model.name, 20f))
        setButton(model.takeUnless { small })
        if (small) setViewPadding(R.id.widget_root, 0, 0, 0, 0)
        show(R.id.widget_only_play, small && model.offersPlay)
        show(R.id.widget_only_stop, small && !model.offersPlay)
        val word = if (model.offersPlay) R.id.widget_only_play_text else R.id.widget_only_stop_text
        setTextViewText(word, model.button)
        setTextSize(word, if (heightDp in 1..<LINE_FROM_DP) 20f else 24f)
        // One cell may be too low for a large button, so the whole widget is the button.
        setOnClickPendingIntent(R.id.widget_root, buttonIntent(model))
    }

    /** The state comes first, then the programme, its time and the next one, as far as the height goes. */
    internal fun wide(model: WidgetModel, heightDp: Int, widthDp: Int = 0): RemoteViews = views(WIDE, model.look).apply {
        val low = heightDp in 1..<LARGE_FROM_DP
        val narrow = widthDp in 1..<LARGE_FROM_WIDTH_DP
        val side = if (narrow) 12 else 32
        val large = if (low) 24f else 32f
        val room = Room(widthDp, 44 + maxOf(76f, 2 * side + size.width(model.button, 24f, medium = true)), heightDp, 16)
        val state = if (low || narrow) model.shortState else model.state
        setLine(R.id.widget_live, model.live)
        setLine(R.id.widget_state, state)
        room.take(model.live ?: state, 24f, lines = 2)

        val name = model.name.takeIf { model.offersPlay }
        val largeName = room.take(name, large, medium = true)
        setLine(R.id.widget_name, largeName ?: room.take(name, 20f, medium = true))
        setTextSize(R.id.widget_name, if (largeName != null) large else 20f)

        // The station's titles can be longer than any widget, so only they may lose words.
        setLine(R.id.widget_programme, room.take(model.programme, large, medium = true, mayBeCut = true))
        setTextSize(R.id.widget_programme, large)
        val time = model.programmeTime.takeUnless { heightDp in 1..<TIME_FROM_DP }
        val largeTime = time?.let { room.take("${model.programmeLabel}  $it", 24f) ?: room.take(it, 24f) }
        setLine(R.id.widget_programme_time, largeTime ?: time?.let { room.take(model.programmeShortTime, 20f) })
        setTextSize(R.id.widget_programme_time, if (largeTime != null) 24f else 20f)
        val next = model.next.takeUnless { heightDp in 1..<NEXT_FROM_DP }
        setLine(R.id.widget_next, room.take(next, 24f, mayBeCut = true))

        setButton(model)
        listOf(R.id.widget_play, R.id.widget_stop).forEach { setViewPadding(it, dp(side), 0, dp(side), 0) }
        setOnClickPendingIntent(if (model.offersPlay) R.id.widget_play else R.id.widget_stop, buttonIntent(model))
        setOnClickPendingIntent(R.id.widget_root, openApp())
    }

    /** What is left of a widget while it is filled line by line. A size of 0 is one that the home screen did not say. */
    private inner class Room(widthDp: Int, besideDp: Float, heightDp: Int, aroundDp: Int) {
        private val width = if (widthDp == 0) Float.MAX_VALUE else widthDp - besideDp
        private var height = if (heightDp == 0) Float.MAX_VALUE else (heightDp - aroundDp).toFloat()

        /** The text if it fits. Then its room is gone. */
        fun take(text: String?, sp: Float, medium: Boolean = false, lines: Int = 1, mayBeCut: Boolean = false): String? {
            if (text == null) return null
            if (mayBeCut) return take(size.shorten(text, sp, medium, width), sp, medium)
            if (lines == 1 && size.width(text, sp, medium) > width) return null
            val needs = size.height(text, sp, medium, if (lines == 1) Float.MAX_VALUE else width)
            if (needs > height) return null
            leave(needs)
            return text
        }

        fun leave(dp: Float) {
            height -= dp
        }
    }

    private fun views(layouts: List<Int>, look: WidgetLook) =
        RemoteViews(context.packageName, layouts[look.appearance.ordinal * 2 + if (look.rightToLeft) 1 else 0])

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun RemoteViews.show(id: Int, shown: Boolean) =
        setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    private fun RemoteViews.setLine(id: Int, text: String?) {
        setTextViewText(id, text.orEmpty())
        show(id, text != null)
    }

    private fun RemoteViews.setTextSize(id: Int, sp: Float) = setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)

    /** Two buttons with their own colours, of which one is shown, or none. */
    private fun RemoteViews.setButton(model: WidgetModel?) {
        show(R.id.widget_play, model?.offersPlay == true)
        show(R.id.widget_stop, model?.offersPlay == false)
        if (model != null) setTextViewText(if (model.offersPlay) R.id.widget_play_text else R.id.widget_stop_text, model.button)
    }

    private fun buttonIntent(model: WidgetModel): PendingIntent =
        if (model.offersPlay) RadioService.playIntent(context) else RadioService.stopIntent(context)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val WORDS_FROM_WIDTH_DP = 250
        const val WORDS_FROM_DP = 90
        const val LINE_FROM_DP = 42
        const val TIME_FROM_DP = 130
        const val LARGE_FROM_DP = 170
        const val NEXT_FROM_DP = 195
        const val LARGE_FROM_WIDTH_DP = 400

        // In the order of Appearance, each left to right and then right to left.
        private val COMPACT = listOf(
            R.layout.widget_compact_ltr, R.layout.widget_compact_rtl,
            R.layout.widget_compact_ltr_light, R.layout.widget_compact_rtl_light,
            R.layout.widget_compact_ltr_dark, R.layout.widget_compact_rtl_dark,
        )
        private val WIDE = listOf(
            R.layout.widget_wide_ltr, R.layout.widget_wide_rtl,
            R.layout.widget_wide_ltr_light, R.layout.widget_wide_rtl_light,
            R.layout.widget_wide_ltr_dark, R.layout.widget_wide_rtl_dark,
        )
    }
}
```

Create `app/src/main/kotlin/app/quranradio/widget/WidgetProviders.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import app.quranradio.boot.BootTrigger
import app.quranradio.graph
import app.quranradio.holdWhile

/** "Play", 2x1. */
class CompactWidget : RadioWidget()

/** "On air", 4x2. */
class WideWidget : RadioWidget()

abstract class RadioWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = holdWhile(context.graph) {
        redrawWidgets().join()
        bootStart.onTrigger(BootTrigger.WIDGET_UPDATE)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        holdWhile(context.graph) { redrawWidgets().join() }
}
```

- [ ] **Step 5: Add the two widget receivers at the end of the `application` element**

In `app/src/main/AndroidManifest.xml` replace

```xml
            android:exported="false" />
```

with

```xml
            android:exported="false" />

        <receiver
            android:name=".widget.CompactWidget"
            android:exported="false"
            android:label="@string/play">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_compact" />
        </receiver>

        <receiver
            android:name=".widget.WideWidget"
            android:exported="false"
            android:label="@string/widget_wide_name">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_wide" />
        </receiver>
```

- [ ] **Step 6: Replace the graph**

Replace `app/src/main/kotlin/app/quranradio/AppGraph.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.quranradio.audio.AndroidCarSound
import app.quranradio.audio.AndroidFocusGate
import app.quranradio.audio.AndroidSessionWatch
import app.quranradio.audio.AndroidVoiceWatch
import app.quranradio.audio.SessionAccessService
import app.quranradio.boot.BootStart
import app.quranradio.details.Details
import app.quranradio.details.DetailsReader
import app.quranradio.log.EventLog
import app.quranradio.log.FileEventLog
import app.quranradio.picture.PictureApi
import app.quranradio.picture.PictureSource
import app.quranradio.picture.PictureStore
import app.quranradio.prayer.CarPosition
import app.quranradio.radio.AndroidNetworkWatch
import app.quranradio.radio.HandlerTimers
import app.quranradio.radio.Media3StreamPlayer
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioController
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.RadioService
import app.quranradio.radio.RadioStore
import app.quranradio.radio.StartKind
import app.quranradio.radio.StreamPlayer
import app.quranradio.schedule.ScheduleApi
import app.quranradio.schedule.ScheduleRepository
import app.quranradio.schedule.ScheduleSource
import app.quranradio.schedule.StoredScheduleRepository
import app.quranradio.settings.Settings
import app.quranradio.storage.savedValues
import app.quranradio.text.RadioTexts
import app.quranradio.usage.StoredUsageMeter
import app.quranradio.usage.eachMinuteWhile
import app.quranradio.usage.heartbeat
import app.quranradio.widget.WidgetPublisher
import app.quranradio.widget.widgetModel
import java.io.File
import java.io.InputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Connects every part by hand. Created only after the user is unlocked. A test replaces what reaches the internet. */
class AppGraph(
    private val context: Context,
    testPlayer: StreamPlayer? = null,
    testSchedule: ScheduleSource? = null,
    testPictures: PictureSource? = null,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val buildDay = LocalDate.ofEpochDay(BuildConfig.BUILD_EPOCH_DAY)

    // The usual folders, by name: asking Android for them looks at the disk on this thread.
    private val files = File(context.dataDir, "files")
    private val cache = File(context.dataDir, "cache")

    val clocks = Clocks(SystemClock::elapsedRealtime, Instant::now, ZoneId::systemDefault)
    val log: EventLog = FileEventLog(File(files, "events.log"), LocalDateTime::now)
    val settings = Settings(savedValues(context, "settings"), scope)
    val store = RadioStore(savedValues(context, "radio")) { RadioStore.bootCount(context.contentResolver) }
    val usage = StoredUsageMeter(savedValues(context, "usage"), scope, clocks.elapsedMs) {
        if (clockIsSet()) YearMonth.now(clocks.zone()) else null
    }
    val position = CarPosition(context, savedValues(context, "position"), scope, handler, clocks.now)
    val schedule: ScheduleRepository = StoredScheduleRepository(
        folder = File(files, "schedule"),
        source = testSchedule ?: ScheduleApi(usage::addBytes),
        online = { connectivity.activeNetwork != null },
        log = log,
    )
    val pictures = PictureStore(File(cache, "pictures"), testPictures ?: PictureApi(usage::addBytes), log)
    val details = DetailsReader(
        clocks = clocks,
        schedule = schedule,
        position = { position.position.value },
        method = { settings.values.value.prayerMethod },
        buildDay = buildDay,
    )
    val controller: RadioController = RadioController(
        player = testPlayer
            ?: Media3StreamPlayer(context, { settings.values.value.steadyVolume }, usage::addBytes, ::emit),
        focus = AndroidFocusGate(audio, handler, ::emit),
        sessions = AndroidSessionWatch(context, handler, clocks.elapsedMs, ::emit),
        voices = AndroidVoiceWatch(audio, handler, ::emit),
        network = AndroidNetworkWatch(connectivity, handler, onWifi = {}, ::emit),
        timers = HandlerTimers(handler, ::emit),
        sound = AndroidCarSound(audio),
        store = store,
        log = log,
        elapsedMs = clocks.elapsedMs,
        resumeAfterCarPlay = { settings.values.value.resumeAfterCarPlay },
        scope = scope,
    )
    val bootStart = BootStart(
        store = store,
        startWithCar = { settings.values.value.startWithCar },
        elapsedMs = clocks.elapsedMs,
        log = log,
        withoutRadio = {},
        startRadio = { RadioService.play(context, StartKind.AUTOMATIC) },
    )

    private lateinit var loading: Job

    /** Set by the activity while it can be seen. */
    val screenOpen = MutableStateFlow(false)

    /** Counts how often the car's clock or zone was set. */
    val clockChanges = MutableStateFlow(0)

    /** For a screen that can be seen: again at each change, and at least every 30 s for the minutes and the dial. */
    val detailsNow: Flow<Details> = flow {
        load()
        val changes = listOf(schedule.today, schedule.status, settings.values, position.position, clockChanges)
        emitAll(details.watch(combine(changes) {}))
    }

    private val appearance get() = settings.values.value.appearance
    private val widgets = WidgetPublisher(
        context = context,
        radio = { widgetModel(controller.state.value, details.read(), texts(), appearance) },
    )

    private fun emit(event: RadioEvent) = controller.dispatch(event)

    fun texts(): RadioTexts = RadioTexts.of(context, settings.values.value.language, clocks.zone())

    fun playForTheDriver() = RadioService.play(context, StartKind.DRIVER)

    fun accessGranted(): Boolean = SessionAccessService.granted(context)

    fun openLicence(file: String): InputStream = context.assets.open("licences/$file")

    /** Waits until everything that was saved is in memory. Nothing may be decided or drawn before. */
    suspend fun load() = loading.join()

    fun whenLoaded(work: suspend () -> Unit): Job = scope.launch {
        load()
        work()
    }

    fun redrawWidgets(): Job = whenLoaded { widgets.redraw() }

    /** Called once, right after the creation. The disk is read on other threads. */
    fun start() {
        loading = scope.launch {
            launch { settings.load() }
            launch { store.load() }
            launch { usage.load() }
            launch { position.load() }
        }
        watchClock()
        whenLoaded { startWork() }
    }

    private fun startWork() {
        scope.launch { controller.state.collect(usage::onState) }
        scope.launch {
            eachMinuteWhile(controller.state.map { it.phase == Phase.PLAYING }) {
                usage.update()
                log.add(heartbeat(usage.usage.value))
            }
        }
        scope.launch {
            settings.values.map { it.resumeAfterCarPlay }.distinctUntilChanged().drop(1)
                .collect { emit(RadioEvent.ResumeSettingChanged(it)) }
        }
        scope.launch {
            controller.state.map { it.wanted }.distinctUntilChanged().collect { if (it) position.readLast() }
        }
        scope.launch { keepSchedule() }
        scope.launch { keepWidgets() }
    }

    /**
     * Works only while the radio is wanted or the screen is open.
     * While the radio waits for internet it reads the saved lists once and then rests.
     */
    private suspend fun keepSchedule() {
        combine(controller.state, screenOpen, clockChanges) { radio, open, changes ->
            Triple(radio.wanted || open, radio.online || open, changes)
        }
            .distinctUntilChanged()
            .collectLatest { (needed, repeat, _) ->
                while (needed && clockIsSet()) {
                    schedule.refreshIfDue(clocks.now())
                    usage.update()
                    if (!repeat) break
                    delay(until(schedule.nextCheck(clocks.now())))
                }
            }
    }

    /** One timer waits for the next programme or prayer, only while the widgets show them. */
    private suspend fun keepWidgets() {
        combine(
            controller.state, schedule.today, settings.values, position.position, clockChanges,
        ) { radio, _, _, _, _ -> radio }
            .collectLatest { radio ->
                widgets.redrawIfChanged()
                while (!texts().offersPlay(radio)) {
                    delay(until(details.nextChange(details.read())))
                    widgets.redrawIfChanged()
                }
            }
    }

    /** The car may set its clock long after the boot, so everything that waits for a time looks again. */
    private fun watchClock() {
        val changed = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                clockChanges.value++
            }
        }
        val actions = IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) }
        context.registerReceiver(changed, actions) // only Android can send these
    }

    /** A clock earlier than the day this app was built is not set yet. */
    private fun clockIsSet() = !clocks.now().atZone(clocks.zone()).toLocalDate().isBefore(buildDay)

    private fun until(at: Instant): Long = Duration.between(clocks.now(), at).toMillis().coerceAtLeast(1_000)
}
```

- [ ] **Step 7: Keep the pictures away from the internet in every test, and watch the new parts for disk work too**

In `app/src/test/kotlin/app/quranradio/TestApp.kt` replace

```kotlin
/** The real app without the two parts that reach the internet. robolectric.properties gives it to every test. */
```

with

```kotlin
/** The real app without the three parts that reach the internet. robolectric.properties gives it to every test. */
```

In `app/src/test/kotlin/app/quranradio/TestApp.kt` replace

```kotlin
    override fun newGraph() = AppGraph(this, player, { throw IOException("no internet") })
```

with

```kotlin
    override fun newGraph() =
        AppGraph(this, player, { throw IOException("no internet") }, { throw IOException("no internet") })
```

In `app/src/test/kotlin/app/quranradio/AppGraphTest.kt` replace

```kotlin
            graph.log.add("a line")
            graph.schedule.nextCheck(Instant.now())
```

with

```kotlin
            graph.log.add("a line")
            graph.settings.update { it.copy(steadyVolume = false) }
            graph.usage.update()
            graph.schedule.nextCheck(Instant.now())
            graph.details.read()
            graph.redrawWidgets()
```

- [ ] **Step 8: Run all tests to see them pass**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, 357 tests passed.

- [ ] **Step 9: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt \
  app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt \
  app/src/main/res/values/widget_styles.xml \
  app/src/main/res/drawable/widget_background.xml \
  app/src/main/res/drawable/widget_play.xml \
  app/src/main/res/drawable/widget_stop.xml \
  app/src/main/res/layout/widget_frame.xml \
  app/src/main/res/layout/widget_compact_body.xml \
  app/src/main/res/layout/widget_compact_ltr.xml \
  app/src/main/res/layout/widget_compact_rtl.xml \
  app/src/main/res/layout/widget_compact_ltr_light.xml \
  app/src/main/res/layout/widget_compact_rtl_light.xml \
  app/src/main/res/layout/widget_compact_ltr_dark.xml \
  app/src/main/res/layout/widget_compact_rtl_dark.xml \
  app/src/main/res/layout/widget_wide_body.xml \
  app/src/main/res/layout/widget_wide_ltr.xml \
  app/src/main/res/layout/widget_wide_rtl.xml \
  app/src/main/res/layout/widget_wide_ltr_light.xml \
  app/src/main/res/layout/widget_wide_rtl_light.xml \
  app/src/main/res/layout/widget_wide_ltr_dark.xml \
  app/src/main/res/layout/widget_wide_rtl_dark.xml \
  app/src/main/res/xml/widget_compact.xml \
  app/src/main/res/xml/widget_wide.xml \
  app/src/main/kotlin/app/quranradio/widget/WidgetModel.kt \
  app/src/main/kotlin/app/quranradio/widget/TextSize.kt \
  app/src/main/kotlin/app/quranradio/widget/WidgetPublisher.kt \
  app/src/main/kotlin/app/quranradio/widget/WidgetProviders.kt \
  app/src/main/AndroidManifest.xml \
  app/src/main/kotlin/app/quranradio/AppGraph.kt \
  app/src/test/kotlin/app/quranradio/TestApp.kt \
  app/src/test/kotlin/app/quranradio/AppGraphTest.kt
git commit -m "Add the two radio widgets"
```

### Task 26: Prayer times widget

It must be right while the radio is stopped and the app's process is gone.
So it gets the only alarm of the app.

| Question | Answer |
|---|---|
| What | One exact `AlarmManager.RTC` alarm. It does not wake a sleeping car, and then comes when the car wakes |
| When | At the next prayer or at local midnight, whichever is first. Each one sets the next |
| While | Only while such a widget is placed. The last one takes the alarm with it |
| Who counts the seconds | The home screen, with a `Chronometer` that counts down. The app does not run for it |
| Newly set clock or time zone | `PrayerReceiver` hears of it. It is switched off while no such widget is placed |
| Little room | Below 176 dp in height or 400 dp in width the five times go, and the Hijri date loses its year |
| A long Hijri date | It stands beside the prayer, or on a line of its own. Without room for either, first the year goes and then the date |
| No position, smallest size | No Hijri date: the sentence that asks to open the app is worth more |

`TIME_SET` and `TIMEZONE_CHANGED` are two of the few broadcasts that Android still sends to a stopped app ([list of exceptions](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions)).
A new date needs no broadcast of its own, because the alarm is also set for midnight.

**Files:**

- Create: `app/src/main/res/drawable/widget_chip.xml`
- Create: `app/src/main/res/layout/widget_prayer_body.xml`
- Create: `app/src/main/res/layout/widget_prayer_ltr.xml`
- Create: `app/src/main/res/layout/widget_prayer_rtl.xml`
- Create: `app/src/main/res/layout/widget_prayer_ltr_light.xml`
- Create: `app/src/main/res/layout/widget_prayer_rtl_light.xml`
- Create: `app/src/main/res/layout/widget_prayer_ltr_dark.xml`
- Create: `app/src/main/res/layout/widget_prayer_rtl_dark.xml`
- Create: `app/src/main/res/xml/widget_prayer.xml`
- Create: `app/src/main/kotlin/app/quranradio/widget/PrayerModel.kt`
- Create: `app/src/main/kotlin/app/quranradio/widget/PrayerAlarm.kt`
- Modify: `app/src/main/kotlin/app/quranradio/widget/WidgetPublisher.kt`
- Modify: `app/src/main/kotlin/app/quranradio/widget/WidgetProviders.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/kotlin/app/quranradio/AppGraph.kt`
- Test: `app/src/test/kotlin/app/quranradio/widget/PrayerWidgetTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt`

**Interfaces:**

- Consumes: `Details.nextPrayerChange` and `PrayerDay.five` (Task 22), `RadioTexts` (23), the publisher and the graph from Task 25.
- Produces:

```kotlin
data class PrayerModel(
    val title: String,             // the next prayer and its time, or the widget's name
    val note: String?,             // said instead of the times
    val nextAt: Instant?,
    val countdownFormat: String,
    val names: List<String>,       // the five prayers, empty without a position
    val times: List<String>,
    val marked: Int,               // which of the five is next, or -1 when it is tomorrow's
    val hijri: String?,
    val changesAt: Instant,        // the next prayer or local midnight, whichever is first
    val look: WidgetLook,
)
fun prayerModel(details: Details, texts: RadioTexts, appearance: Appearance): PrayerModel
class PrayerAlarm(context: Context) { fun plan(at: Instant?) }   // null removes it
class PrayerReceiver : BroadcastReceiver()
class PrayerWidget : RadioWidget()
class WidgetPublisher(context: Context, clocks: Clocks, alarm: PrayerAlarm, radio: () -> WidgetModel, prayers: () -> PrayerModel) { fun redraw(); fun redrawIfChanged() }
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/widget/PrayerWidgetTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import app.quranradio.FakeClocks
import app.quranradio.R
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PrayerWidgetTest {
    private val context = testContext()
    private val manager = AppWidgetManager.getInstance(context)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val clocks = FakeClocks(elapsed = 5_000_000)
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private val reader = DetailsReader(
        clocks.clocks, FakeSchedule(), { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )

    @Before fun prepare() {
        ShadowSettings.set24HourTimeFormat(true)
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
    }

    private fun model(language: AppLanguage = AppLanguage.ENGLISH) =
        prayerModel(reader.read(), RadioTexts.of(context, language, clocks.clocks.zone()), Appearance.SAME_AS_CAR)

    private val publisher = WidgetPublisher(
        context, clocks.clocks, PrayerAlarm(context), { error("no radio widget is placed") }, { model() },
    )

    private fun draw(model: PrayerModel = model(), width: Int = 0, height: Int = 0): View =
        publisher.prayers(model, width, height).apply(context, FrameLayout(context))

    private fun View.line(id: Int): String? =
        findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun View.countdown() = findViewById<Chronometer>(R.id.widget_countdown)

    @Test fun itShowsTheNextPrayerTheFiveTimesAndTheHijriDate() {
        val next = reader.read().nextPrayer!!
        val view = draw()
        assertTrue(view.line(R.id.widget_prayer)!!.startsWith("Asr  "))
        assertEquals("15 Rajab 1448", view.line(R.id.widget_hijri))
        assertEquals("Fajr", view.line(R.id.widget_name_1))
        assertEquals("Isha", view.line(R.id.widget_name_5))
        assertEquals(view.line(R.id.widget_prayer)!!.substringAfter("  "), view.line(R.id.widget_time_3))
        assertNull(view.line(R.id.widget_note))
        assertEquals(2, model().marked)
        val left = next.at.toEpochMilli() - Instant.parse(clocks.now).toEpochMilli()
        assertTrue(view.countdown().isCountDown)
        assertEquals(clocks.elapsed + left, view.countdown().base)
        assertEquals("in %1\$s", view.countdown().format)
    }

    @Test fun afterIshaNoneOfTheFiveIsMarkedBecauseTheNextOneIsTomorrows() {
        clocks.now = reader.read().prayers!!.isha.toString()
        assertTrue(model().title.startsWith("Fajr  "))
        assertEquals(-1, model().marked)
    }

    @Test fun withoutAPositionItAsksToOpenTheApp() {
        position = null
        val view = draw()
        assertEquals("Prayer times", view.line(R.id.widget_prayer))
        assertEquals("Open the app to show prayer times", view.line(R.id.widget_note))
        assertEquals(View.GONE, view.findViewById<View>(R.id.widget_five).visibility)
        assertEquals(View.GONE, view.countdown().visibility)
        view.findViewById<View>(R.id.widget_root).performClick()
        val opened = shadowOf(context as Application).nextStartedActivity
        assertEquals(MainActivity::class.java.name, opened.component!!.className)
    }

    @Test fun aClockThatIsNotSetShowsNoTimesAndNoDate() {
        clocks.now = "2020-01-01T00:00:00Z"
        val view = draw()
        assertEquals("Prayer times", view.line(R.id.widget_prayer))
        assertNull(view.line(R.id.widget_note))
        assertNull(view.line(R.id.widget_hijri))
    }

    /** Five times in the smallest size would need letters that nobody can read while driving. */
    @Test fun theSmallestSizeKeepsTheNextPrayerAndLeavesTheFiveTimesOut() {
        val view = draw(model(), 250, 110)
        assertEquals(View.GONE, view.findViewById<View>(R.id.widget_five).visibility)
        assertEquals("15 Rajab", view.line(R.id.widget_hijri_below))
        assertEquals(View.VISIBLE, view.countdown().visibility)
        assertEquals(View.VISIBLE, draw(model(), 440, 193).findViewById<View>(R.id.widget_five).visibility)
    }

    @Test fun withLittleRoomTheYearGoesFirstAndThenTheDate() {
        fun dates(hijri: String, height: Int) = draw(model(AppLanguage.ARABIC).copy(title = "المغرب  5:45 م", hijri = hijri), 400, height)
            .let { it.line(R.id.widget_hijri) to it.line(R.id.widget_hijri_below) }
        assertEquals("15 رجب 1448" to null, dates("15 رجب 1448", 193))
        assertEquals("15 جمادى الآخرة" to null, dates("15 جمادى الآخرة 1448", 193))
        assertEquals(null to "15 جمادى الآخرة 1448", dates("15 جمادى الآخرة 1448", 220))
        assertEquals(null to null, dates("15 of a month with a very long name 1448", 193))
    }

    @Test fun arabicUsesTheRightToLeftLayout() {
        val view = draw(model(AppLanguage.ARABIC))
        view.measure(0, 0)
        assertEquals(View.LAYOUT_DIRECTION_RTL, view.findViewById<View>(R.id.widget_root).layoutDirection)
        assertTrue(view.line(R.id.widget_prayer)!!.startsWith("العصر"))
    }

    private fun place() = shadowOf(manager).createWidget(PrayerWidget::class.java, R.layout.widget_prayer_ltr)

    private fun receiverState() =
        context.packageManager.getComponentEnabledSetting(ComponentName(context, PrayerReceiver::class.java))

    private fun plannedAt(): Instant? = alarms.scheduledAlarms.map {
        assertEquals("it must not wake the car", AlarmManager.RTC, it.type)
        Instant.ofEpochMilli(it.triggerAtMs)
    }.also { assertTrue("$it", it.size <= 1) }.singleOrNull()

    @Test fun theAlarmIsAtTheNextPrayerOrAtMidnight() {
        place()
        publisher.redraw()
        val day = reader.read().prayers!!
        assertEquals(day.asr, plannedAt())
        clocks.now = day.isha.toString()
        publisher.redraw()
        assertEquals("midnight in Riyadh", Instant.parse("2026-12-24T21:00:00Z"), plannedAt())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, receiverState())
    }

    @Test fun withoutSuchAWidgetThereIsNoAlarmAndNobodyListens() {
        PrayerAlarm(context).plan(Instant.parse("2026-12-24T12:00:00Z"))
        assertEquals(1, alarms.scheduledAlarms.size)
        publisher.redraw() // none is placed any more
        assertNull(plannedAt())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, receiverState())
    }

    /** The real app, stopped: placing the widget draws it and sets the alarm, and the alarm sets the next one. */
    @Test fun itLivesWhileTheRadioIsStopped() {
        val id = place()
        onMain { context.graph.redrawWidgets().join() }
        assertEquals("Prayer times", shadowOf(manager).getViewFor(id).line(R.id.widget_prayer))
        val zone = ZoneId.systemDefault()
        val midnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant()
        assertEquals(midnight, plannedAt())
        PrayerAlarm(context).plan(null)
        PrayerReceiver().onReceive(context, Intent())
        onMain { context.graph.redrawWidgets().join() }
        assertEquals(midnight, plannedAt())
        assertFalse(context.graph.controller.state.value.wanted)
    }
}
```

- [ ] **Step 2: Give the older widget tests the new constructor, and lay out the new widget too, for all twelve months**

In `app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt` replace

```kotlin
    private fun publisher(model: WidgetModel) = WidgetPublisher(context) { model }
```

with

```kotlin
    private fun publisher(model: WidgetModel) = WidgetPublisher(context, clocks.clocks, PrayerAlarm(context), { model }) { error("no prayer widget") }
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt` replace

```kotlin
        val publisher = WidgetPublisher(context) { reads++; model }
```

with

```kotlin
        val publisher = WidgetPublisher(context, clocks.clocks, PrayerAlarm(context), { reads++; model }) { error("no prayer widget") }
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt` replace

```kotlin
import android.view.ViewGroup
```

with

```kotlin
import android.view.ViewGroup
import android.widget.Chronometer
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt` replace

```kotlin
import app.quranradio.FakeClocks
```

with

```kotlin
import app.quranradio.FakeClocks
import app.quranradio.R
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt` replace

```kotlin
import org.robolectric.annotation.GraphicsMode
```

with

```kotlin
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt` replace

```kotlin
    private val clocks = FakeClocks(now = "2026-12-24T12:30:00Z")
    private val reader = DetailsReader(
        clocks.clocks, FakeSchedule(), { Position(21.42, 39.83, Instant.EPOCH) }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )
    private val publisher = WidgetPublisher(context) { error("") }
```

with

```kotlin
    private val clocks = FakeClocks(now = "2026-12-24T12:30:00Z") // Maghrib is next, the longest name
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private val reader = DetailsReader(
        clocks.clocks, FakeSchedule(), { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )
    private val publisher = WidgetPublisher(context, clocks.clocks, PrayerAlarm(context), { error("") }, { error("") })
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt` replace

```kotlin
        val view = widget.apply(context, FrameLayout(context))
```

with

```kotlin
        val view = widget.apply(context, FrameLayout(context))
        // The running clock puts "in" before the time with its first tick.
        view.visible().filterIsInstance<Chronometer>().forEach { it.base = it.base }
```

In `app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt` replace

```kotlin
    }
}
```

with

```kotlin
    }

    @Test fun thePrayerWidgetInAllTwelveMonths() {
        listOf(false, true).forEach { twentyFour ->
            ShadowSettings.set24HourTimeFormat(twentyFour)
            languages.forEach { language ->
                val texts = texts(language)
                val model = prayerModel(reader.read(), texts, Appearance.SAME_AS_CAR)
                texts.context.resources.getStringArray(R.array.hijri_months).forEach { month ->
                    for (width in listOf(250, 399, 400, 440, 600)) for (height in listOf(110, 170, 175, 176, 193, 220, 260)) {
                        check(publisher.prayers(model.copy(hijri = "15 $month 1448"), width, height), width, height, "$language $month")
                    }
                }
            }
        }
        assertNoFaults()
    }

    @Test fun thePrayerWidgetWithoutAPosition() {
        position = null
        languages.forEach { language ->
            val model = prayerModel(reader.read(), texts(language), Appearance.SAME_AS_CAR).copy(hijri = "15 Jumada al-Akhirah 1448")
            for (width in listOf(250, 400, 440)) for (height in listOf(110, 170, 193)) {
                val view = check(publisher.prayers(model, width, height), width, height, "$language")
                val date = view.visible().filter { it.id == R.id.widget_hijri || it.id == R.id.widget_hijri_below }
                if (height == 110) assertTrue(date.isEmpty())
            }
        }
        assertNoFaults()
    }
}
```

- [ ] **Step 3: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.widget.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'PrayerAlarm'` among the errors.

- [ ] **Step 4: Write the resources**

Create `app/src/main/res/drawable/widget_chip.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="?attr/widgetOnAir" />
    <corners android:radius="9dp" />
</shape>
```

Create `app/src/main/res/layout/widget_prayer_body.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/widget_background"
    android:gravity="center_vertical"
    android:orientation="vertical"
    android:paddingHorizontal="12dp"
    android:paddingVertical="3dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">

        <TextView
            android:id="@+id/widget_prayer"
            style="@style/WidgetTitle"
            android:layout_width="0dp"
            android:layout_weight="1" />

        <TextView
            android:id="@+id/widget_hijri"
            style="@style/WidgetSecondLine"
            android:layout_width="wrap_content"
            android:layout_marginStart="12dp" />
    </LinearLayout>

    <TextView
        android:id="@+id/widget_note"
        style="@style/WidgetSecondLine"
        android:layout_marginTop="2dp"
        android:maxLines="2" />

    <Chronometer
        android:id="@+id/widget_countdown"
        style="@style/WidgetLine"
        android:textColor="?attr/widgetTime" />

    <TextView
        android:id="@+id/widget_hijri_below"
        style="@style/WidgetSecondLine"
        android:textSize="20sp" />

    <LinearLayout
        android:id="@+id/widget_five"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="4dp"
        android:baselineAligned="false"
        android:orientation="horizontal">

        <LinearLayout
            android:id="@+id/widget_chip_1"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:gravity="center_horizontal"
            android:orientation="vertical"
            android:paddingVertical="3dp">

            <TextView
                android:id="@+id/widget_name_1"
                style="@style/WidgetSecondLine"
                android:layout_width="wrap_content"
                android:textSize="20sp" />

            <TextView
                android:id="@+id/widget_time_1"
                style="@style/WidgetLine"
                android:layout_width="wrap_content" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/widget_chip_2"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:gravity="center_horizontal"
            android:orientation="vertical"
            android:paddingVertical="3dp">

            <TextView
                android:id="@+id/widget_name_2"
                style="@style/WidgetSecondLine"
                android:layout_width="wrap_content"
                android:textSize="20sp" />

            <TextView
                android:id="@+id/widget_time_2"
                style="@style/WidgetLine"
                android:layout_width="wrap_content" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/widget_chip_3"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:gravity="center_horizontal"
            android:orientation="vertical"
            android:paddingVertical="3dp">

            <TextView
                android:id="@+id/widget_name_3"
                style="@style/WidgetSecondLine"
                android:layout_width="wrap_content"
                android:textSize="20sp" />

            <TextView
                android:id="@+id/widget_time_3"
                style="@style/WidgetLine"
                android:layout_width="wrap_content" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/widget_chip_4"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:gravity="center_horizontal"
            android:orientation="vertical"
            android:paddingVertical="3dp">

            <TextView
                android:id="@+id/widget_name_4"
                style="@style/WidgetSecondLine"
                android:layout_width="wrap_content"
                android:textSize="20sp" />

            <TextView
                android:id="@+id/widget_time_4"
                style="@style/WidgetLine"
                android:layout_width="wrap_content" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/widget_chip_5"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:gravity="center_horizontal"
            android:orientation="vertical"
            android:paddingVertical="3dp">

            <TextView
                android:id="@+id/widget_name_5"
                style="@style/WidgetSecondLine"
                android:layout_width="wrap_content"
                android:textSize="20sp" />

            <TextView
                android:id="@+id/widget_time_5"
                style="@style/WidgetLine"
                android:layout_width="wrap_content" />
        </LinearLayout>
    </LinearLayout>
</LinearLayout>
```

Create `app/src/main/res/layout/widget_prayer_ltr.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetAsCar">

    <include layout="@layout/widget_prayer_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_prayer_rtl.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetAsCar">

    <include layout="@layout/widget_prayer_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_prayer_ltr_light.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetLight">

    <include layout="@layout/widget_prayer_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_prayer_rtl_light.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetLight">

    <include layout="@layout/widget_prayer_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_prayer_ltr_dark.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="ltr"
    android:theme="@style/WidgetDark">

    <include layout="@layout/widget_prayer_body" />
</FrameLayout>
```

Create `app/src/main/res/layout/widget_prayer_rtl_dark.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:layoutDirection="rtl"
    android:theme="@style/WidgetDark">

    <include layout="@layout/widget_prayer_body" />
</FrameLayout>
```

Create `app/src/main/res/xml/widget_prayer.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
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

- [ ] **Step 5: Write the model and the alarm**

Create `app/src/main/kotlin/app/quranradio/widget/PrayerModel.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.details.five
import app.quranradio.settings.Appearance
import app.quranradio.text.RadioTexts
import java.time.Instant

/** What the prayer widget shows. It does not depend on the radio. */
data class PrayerModel(
    val title: String,             // the next prayer and its time, or the widget's name
    val note: String?,             // said instead of the times
    val nextAt: Instant?,
    val countdownFormat: String,
    val names: List<String>,       // the five prayers, empty without a position
    val times: List<String>,
    val marked: Int,               // which of the five is next, or -1 when it is tomorrow's
    val hijri: String?,
    val changesAt: Instant,        // the next prayer or local midnight, whichever is first
    val look: WidgetLook,
)

fun prayerModel(details: Details, texts: RadioTexts, appearance: Appearance): PrayerModel {
    val next = details.nextPrayer
    val five = details.prayers?.five.orEmpty()
    return PrayerModel(
        title = next?.let { "${texts.prayer(it.prayer)}  ${texts.time(it.at)}" } ?: texts[R.string.prayer_times],
        // While the car's clock is not set, opening the app would not help.
        note = if (next == null && details.date != null) texts[R.string.open_for_prayer_times] else null,
        nextAt = next?.at,
        countdownFormat = texts[R.string.time_until],
        names = five.map { texts.prayer(it.prayer) },
        times = five.map { texts.shortTime(it.at) },
        marked = five.indexOf(next),
        hijri = details.date?.let(texts::hijri),
        changesAt = details.nextPrayerChange,
        look = WidgetLook(texts.rightToLeft, appearance),
    )
}
```

Create `app/src/main/kotlin/app/quranradio/widget/PrayerAlarm.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.quranradio.graph
import app.quranradio.holdWhile
import java.time.Instant

/**
 * The app's only alarm. It redraws the prayer widget, also while the radio is stopped.
 * It is set only while such a widget is placed, and it never wakes the car.
 */
class PrayerAlarm(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val receiver = ComponentName(context, PrayerReceiver::class.java)
    private val intent = PendingIntent.getBroadcast(
        context, 4, Intent(context, PrayerReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    /** Sets the one alarm, or removes it when there is no widget to redraw. */
    fun plan(at: Instant?) {
        listen(at != null)
        when {
            at == null -> manager.cancel(intent)
            // The car needs no permission for an exact alarm. A newer Android may refuse one.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms() ->
                manager.set(AlarmManager.RTC, at.toEpochMilli(), intent)
            else -> manager.setExact(AlarmManager.RTC, at.toEpochMilli(), intent)
        }
    }

    /** Without a prayer widget the receiver is off, so a newly set clock does not wake the app. */
    private fun listen(on: Boolean) {
        val wanted =
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val packages = context.packageManager
        if (packages.getComponentEnabledSetting(receiver) == wanted) return
        packages.setComponentEnabledSetting(receiver, wanted, PackageManager.DONT_KILL_APP)
    }
}

/** Receives the alarm, and Android's word that the car's clock or time zone was set. */
class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        holdWhile(context.graph) { redrawWidgets().join() }
}
```

- [ ] **Step 6: Draw the widget and add its provider**

Replace `app/src/main/kotlin/app/quranradio/widget/WidgetPublisher.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import app.quranradio.Clocks
import app.quranradio.R
import app.quranradio.radio.RadioService
import app.quranradio.ui.MainActivity
import java.time.Duration

/**
 * Draws the widgets. Play and Stop are two different actions, so an old widget never does the opposite.
 * No colour is set here: the layouts name them, and the home screen looks them up for day or night.
 */
class WidgetPublisher(
    private val context: Context,
    private val clocks: Clocks,
    private val alarm: PrayerAlarm,
    private val radio: () -> WidgetModel,
    private val prayers: () -> PrayerModel,
) {
    private val manager = AppWidgetManager.getInstance(context)

    private val size = TextSize(context.resources.displayMetrics)

    private var drawnRadio: WidgetModel? = null
    private var drawnPrayers: PrayerModel? = null

    fun redrawIfChanged() {
        if (radio() != drawnRadio) redrawRadio()
        if (ids(PrayerWidget::class.java).isNotEmpty() && prayers() != drawnPrayers) redrawPrayers()
    }

    fun redraw() {
        redrawRadio()
        redrawPrayers()
    }

    private fun redrawRadio() {
        val compact = ids(CompactWidget::class.java)
        val wide = ids(WideWidget::class.java)
        if (compact.isEmpty() && wide.isEmpty()) return
        val model = radio().also { drawnRadio = it }
        compact.forEach { manager.updateAppWidget(it, framed(compact(model, widthOf(it), heightOf(it)))) }
        wide.forEach { manager.updateAppWidget(it, framed(wide(model, heightOf(it), widthOf(it)))) }
    }

    /** The prayer widget must be right while the radio is stopped, so an alarm redraws it at its next change. */
    private fun redrawPrayers() {
        val ids = ids(PrayerWidget::class.java)
        val model = if (ids.isEmpty()) null else prayers()
        drawnPrayers = model
        alarm.plan(model?.changesAt)
        if (model == null) return
        ids.forEach { id ->
            manager.updateAppWidget(id, framed(prayers(model, widthOf(id), heightOf(id))))
        }
    }

    /** The home screen keeps the colours of a layout that it knows. A new child makes it look them up again. */
    private fun framed(widget: RemoteViews) = RemoteViews(context.packageName, R.layout.widget_frame).apply {
        removeAllViews(R.id.widget_frame)
        addView(R.id.widget_frame, widget)
    }

    private fun ids(provider: Class<*>) = manager.getAppWidgetIds(ComponentName(context, provider))

    /** In dp, or 0 when the home screen does not say. */
    private fun heightOf(id: Int) =
        manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

    private fun widthOf(id: Int) =
        manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)

    /** One cell is too small for words beside the button, and half a word helps nobody. Then it is only the button. */
    internal fun compact(model: WidgetModel, widthDp: Int, heightDp: Int): RemoteViews = views(COMPACT, model.look).apply {
        val small = widthDp in 1..<WORDS_FROM_WIDTH_DP || heightDp in 1..<WORDS_FROM_DP
        val room = Room(widthDp, 112f, heightDp, 8)
        show(R.id.widget_words, !small)
        setLine(R.id.widget_live, model.live)
        setLine(R.id.widget_state, model.shortState)
        room.take(model.live ?: model.shortState, 24f, medium = true, lines = 2)
        setLine(R.id.widget_name, room.take(model.name, 20f))
        setButton(model.takeUnless { small })
        if (small) setViewPadding(R.id.widget_root, 0, 0, 0, 0)
        show(R.id.widget_only_play, small && model.offersPlay)
        show(R.id.widget_only_stop, small && !model.offersPlay)
        val word = if (model.offersPlay) R.id.widget_only_play_text else R.id.widget_only_stop_text
        setTextViewText(word, model.button)
        setTextSize(word, if (heightDp in 1..<LINE_FROM_DP) 20f else 24f)
        // One cell may be too low for a large button, so the whole widget is the button.
        setOnClickPendingIntent(R.id.widget_root, buttonIntent(model))
    }

    /** The state comes first, then the programme, its time and the next one, as far as the height goes. */
    internal fun wide(model: WidgetModel, heightDp: Int, widthDp: Int = 0): RemoteViews = views(WIDE, model.look).apply {
        val low = heightDp in 1..<LARGE_FROM_DP
        val narrow = widthDp in 1..<LARGE_FROM_WIDTH_DP
        val side = if (narrow) 12 else 32
        val large = if (low) 24f else 32f
        val room = Room(widthDp, 44 + maxOf(76f, 2 * side + size.width(model.button, 24f, medium = true)), heightDp, 16)
        val state = if (low || narrow) model.shortState else model.state
        setLine(R.id.widget_live, model.live)
        setLine(R.id.widget_state, state)
        room.take(model.live ?: state, 24f, lines = 2)

        val name = model.name.takeIf { model.offersPlay }
        val largeName = room.take(name, large, medium = true)
        setLine(R.id.widget_name, largeName ?: room.take(name, 20f, medium = true))
        setTextSize(R.id.widget_name, if (largeName != null) large else 20f)

        // The station's titles can be longer than any widget, so only they may lose words.
        setLine(R.id.widget_programme, room.take(model.programme, large, medium = true, mayBeCut = true))
        setTextSize(R.id.widget_programme, large)
        val time = model.programmeTime.takeUnless { heightDp in 1..<TIME_FROM_DP }
        val largeTime = time?.let { room.take("${model.programmeLabel}  $it", 24f) ?: room.take(it, 24f) }
        setLine(R.id.widget_programme_time, largeTime ?: time?.let { room.take(model.programmeShortTime, 20f) })
        setTextSize(R.id.widget_programme_time, if (largeTime != null) 24f else 20f)
        val next = model.next.takeUnless { heightDp in 1..<NEXT_FROM_DP }
        setLine(R.id.widget_next, room.take(next, 24f, mayBeCut = true))

        setButton(model)
        listOf(R.id.widget_play, R.id.widget_stop).forEach { setViewPadding(it, dp(side), 0, dp(side), 0) }
        setOnClickPendingIntent(if (model.offersPlay) R.id.widget_play else R.id.widget_stop, buttonIntent(model))
        setOnClickPendingIntent(R.id.widget_root, openApp())
    }

    /** The home screen counts the seconds itself, and only while the widget can be seen. */
    internal fun prayers(model: PrayerModel, widthDp: Int, heightDp: Int): RemoteViews =
        views(PRAYER, model.look).apply {
            val low = widthDp in 1..<LARGE_FROM_WIDTH_DP || heightDp in 1..<FIVE_FROM_DP
            val titleSize = if (!low) 32f else if (model.note != null) 20f else 24f
            setLine(R.id.widget_prayer, model.title)
            setTextSize(R.id.widget_prayer, titleSize)
            setLine(R.id.widget_note, model.note)
            setTextSize(R.id.widget_note, if (low) 20f else 24f)
            setCountdown(model)
            show(R.id.widget_five, model.names.isNotEmpty() && !low) // smaller letters cannot be read in a car
            setHijri(model, low, widthDp, heightDp, titleSize)
            CHIPS.forEachIndexed { index, (chip, name, time) ->
                setInt(chip, "setBackgroundResource", if (index == model.marked) R.drawable.widget_chip else 0)
                setTextViewText(name, model.names.getOrNull(index).orEmpty())
                setTextViewText(time, model.times.getOrNull(index).orEmpty())
            }
            setOnClickPendingIntent(R.id.widget_root, openApp())
        }

    /** Beside the prayer, or on a line of its own. Without room for either the year goes first, and then the date. */
    private fun RemoteViews.setHijri(model: PrayerModel, low: Boolean, widthDp: Int, heightDp: Int, titleSize: Float) {
        val withoutYear = model.hijri?.substringBeforeLast(' ')
        val beside = Room(widthDp, 36 + size.width(model.title, titleSize, medium = true), 0, 0)
        val below = Room(widthDp, 24f, heightDp, 6)
        below.take(model.title, titleSize, medium = true)
        below.take(model.note, if (low) 20f else 24f, lines = 2)
        if (model.nextAt != null) below.take(model.countdownFormat, 24f)
        if (model.names.isNotEmpty() && !low) {
            below.leave(10f + size.height(model.names.first(), 20f) + size.height(model.times.first(), 24f))
        }
        val large = if (low) null else beside.take(model.hijri, 24f)
        val own = if (large != null || (low && model.note != null)) null else below.take(model.hijri.takeUnless { low } ?: withoutYear, 20f)
        setLine(R.id.widget_hijri, large ?: if (low || own != null) null else beside.take(withoutYear, 24f))
        setLine(R.id.widget_hijri_below, own)
    }

    /** What is left of a widget while it is filled line by line. A size of 0 is one that the home screen did not say. */
    private inner class Room(widthDp: Int, besideDp: Float, heightDp: Int, aroundDp: Int) {
        private val width = if (widthDp == 0) Float.MAX_VALUE else widthDp - besideDp
        private var height = if (heightDp == 0) Float.MAX_VALUE else (heightDp - aroundDp).toFloat()

        /** The text if it fits. Then its room is gone. */
        fun take(text: String?, sp: Float, medium: Boolean = false, lines: Int = 1, mayBeCut: Boolean = false): String? {
            if (text == null) return null
            if (mayBeCut) return take(size.shorten(text, sp, medium, width), sp, medium)
            if (lines == 1 && size.width(text, sp, medium) > width) return null
            val needs = size.height(text, sp, medium, if (lines == 1) Float.MAX_VALUE else width)
            if (needs > height) return null
            leave(needs)
            return text
        }

        fun leave(dp: Float) {
            height -= dp
        }
    }

    private fun RemoteViews.setCountdown(model: PrayerModel) {
        val left = model.nextAt?.let { Duration.between(clocks.now(), it).toMillis() }
        setViewVisibility(R.id.widget_countdown, if (left == null) View.GONE else View.VISIBLE)
        setChronometerCountDown(R.id.widget_countdown, true)
        setChronometer(
            R.id.widget_countdown, clocks.elapsedMs() + (left ?: 0), model.countdownFormat, left != null,
        )
    }

    private fun views(layouts: List<Int>, look: WidgetLook) =
        RemoteViews(context.packageName, layouts[look.appearance.ordinal * 2 + if (look.rightToLeft) 1 else 0])

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun RemoteViews.show(id: Int, shown: Boolean) =
        setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    private fun RemoteViews.setLine(id: Int, text: String?) {
        setTextViewText(id, text.orEmpty())
        show(id, text != null)
    }

    private fun RemoteViews.setTextSize(id: Int, sp: Float) = setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)

    /** Two buttons with their own colours, of which one is shown, or none. */
    private fun RemoteViews.setButton(model: WidgetModel?) {
        show(R.id.widget_play, model?.offersPlay == true)
        show(R.id.widget_stop, model?.offersPlay == false)
        if (model != null) setTextViewText(if (model.offersPlay) R.id.widget_play_text else R.id.widget_stop_text, model.button)
    }

    private fun buttonIntent(model: WidgetModel): PendingIntent =
        if (model.offersPlay) RadioService.playIntent(context) else RadioService.stopIntent(context)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val WORDS_FROM_WIDTH_DP = 250
        const val WORDS_FROM_DP = 90
        const val LINE_FROM_DP = 42
        const val TIME_FROM_DP = 130
        const val LARGE_FROM_DP = 170
        const val NEXT_FROM_DP = 195
        const val LARGE_FROM_WIDTH_DP = 400
        const val FIVE_FROM_DP = 176

        // In the order of Appearance, each left to right and then right to left.
        private val COMPACT = listOf(
            R.layout.widget_compact_ltr, R.layout.widget_compact_rtl,
            R.layout.widget_compact_ltr_light, R.layout.widget_compact_rtl_light,
            R.layout.widget_compact_ltr_dark, R.layout.widget_compact_rtl_dark,
        )
        private val WIDE = listOf(
            R.layout.widget_wide_ltr, R.layout.widget_wide_rtl,
            R.layout.widget_wide_ltr_light, R.layout.widget_wide_rtl_light,
            R.layout.widget_wide_ltr_dark, R.layout.widget_wide_rtl_dark,
        )
        private val PRAYER = listOf(
            R.layout.widget_prayer_ltr, R.layout.widget_prayer_rtl,
            R.layout.widget_prayer_ltr_light, R.layout.widget_prayer_rtl_light,
            R.layout.widget_prayer_ltr_dark, R.layout.widget_prayer_rtl_dark,
        )

        private val CHIPS = listOf(
            Triple(R.id.widget_chip_1, R.id.widget_name_1, R.id.widget_time_1),
            Triple(R.id.widget_chip_2, R.id.widget_name_2, R.id.widget_time_2),
            Triple(R.id.widget_chip_3, R.id.widget_name_3, R.id.widget_time_3),
            Triple(R.id.widget_chip_4, R.id.widget_name_4, R.id.widget_time_4),
            Triple(R.id.widget_chip_5, R.id.widget_name_5, R.id.widget_time_5),
        )
    }
}
```

In `app/src/main/kotlin/app/quranradio/widget/WidgetProviders.kt` replace

```kotlin

abstract class RadioWidget : AppWidgetProvider() {
```

with

```kotlin

/** "Prayer times", 4x2. It has a life of its own: it is also right while the radio is stopped. */
class PrayerWidget : RadioWidget() {
    /** The last one was removed, and with it goes the alarm. */
    override fun onDisabled(context: Context) = holdWhile(context.graph) { redrawWidgets().join() }
}

abstract class RadioWidget : AppWidgetProvider() {
```

- [ ] **Step 7: Add the two receivers at the end of the `application` element**

In `app/src/main/AndroidManifest.xml` replace

```xml
        </receiver>
    </application>
```

with

```xml
        </receiver>

        <receiver
            android:name=".widget.PrayerWidget"
            android:exported="false"
            android:label="@string/prayer_times">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_prayer" />
        </receiver>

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
    </application>
```

- [ ] **Step 8: Connect it in the graph**

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
import app.quranradio.usage.heartbeat
import app.quranradio.widget.WidgetPublisher
```

with

```kotlin
import app.quranradio.usage.heartbeat
import app.quranradio.widget.PrayerAlarm
import app.quranradio.widget.WidgetPublisher
import app.quranradio.widget.prayerModel
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
        context = context,
        radio = { widgetModel(controller.state.value, details.read(), texts(), appearance) },
```

with

```kotlin
        context = context,
        clocks = clocks,
        alarm = PrayerAlarm(context),
        radio = { widgetModel(controller.state.value, details.read(), texts(), appearance) },
        prayers = { prayerModel(details.read(), texts(), appearance) },
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
        scope.launch { keepWidgets() }
```

with

```kotlin
        scope.launch { keepWidgets() }
        scope.launch { clockChanges.drop(1).collect { redrawWidgets() } } // the countdown starts from the clock
```

- [ ] **Step 9: Run all tests to see them pass**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, 369 tests passed.

- [ ] **Step 10: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/widget/PrayerWidgetTest.kt \
  app/src/test/kotlin/app/quranradio/widget/WidgetTest.kt \
  app/src/test/kotlin/app/quranradio/widget/WidgetFitTest.kt \
  app/src/main/res/drawable/widget_chip.xml \
  app/src/main/res/layout/widget_prayer_body.xml \
  app/src/main/res/layout/widget_prayer_ltr.xml \
  app/src/main/res/layout/widget_prayer_rtl.xml \
  app/src/main/res/layout/widget_prayer_ltr_light.xml \
  app/src/main/res/layout/widget_prayer_rtl_light.xml \
  app/src/main/res/layout/widget_prayer_ltr_dark.xml \
  app/src/main/res/layout/widget_prayer_rtl_dark.xml \
  app/src/main/res/xml/widget_prayer.xml \
  app/src/main/kotlin/app/quranradio/widget/PrayerModel.kt \
  app/src/main/kotlin/app/quranradio/widget/PrayerAlarm.kt \
  app/src/main/kotlin/app/quranradio/widget/WidgetPublisher.kt \
  app/src/main/kotlin/app/quranradio/widget/WidgetProviders.kt \
  app/src/main/AndroidManifest.xml \
  app/src/main/kotlin/app/quranradio/AppGraph.kt
git commit -m "Add the Prayer times widget"
```

## Phase 7: screen

At the end the app is complete, except that it cannot update itself.

### Task 27: The dial

The day's schedule like the scale of a radio: 100 minutes wide, with now fixed at 20 of them from the start side.
This task is only its maths, in plain Kotlin: which programmes are in the window, where they stand, and which titles and labels have room.
Task 29 draws it.

| Rule | Reason |
|---|---|
| The scale runs from right to left in Arabic | Like the text around it |
| A gap in the list stays a gap | Nothing is invented |
| The later start wins where two programmes overlap | As in the schedule rules of the spec |
| A title is shown whole on at most two lines, or not at all | A cut title can mislead |
| The needle's label always stays, then the prayer's, then the quarter hours | Labels never touch |

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/ui/Dial.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/DialTest.kt`

**Interfaces:**

- Consumes: `Details` (Task 22), `RadioTexts` (23), `CairoTime` (11).
- Produces:

```kotlin
const val DIAL_MINUTES = 100L
const val NEEDLE_AT = 20L
data class DialBlock(val from: Long, val to: Long, val title: String, val isNow: Boolean)   // minutes from the start side
data class DialMark(val at: Long, val text: String)
data class Dial(val now: String, val blocks: List<DialBlock>, val quarters: List<DialMark>, val prayer: DialMark?)
fun dial(details: Details, texts: RadioTexts): Dial?   // null while the car's clock is not set
class DialScale(width: Float, rightToLeft: Boolean) {
    val minute: Float
    fun x(at: Long): Float
    fun left(block: DialBlock): Float
    fun labels(dial: Dial, space: Float, textWidth: (String) -> Float): List<DialMark>
}
data class Room(val left: Float, val width: Float)
fun DialScale.roomFor(block: DialBlock, inset: Float): Room   // the wider side of the needle
fun titleLines(title: String, width: Float, lines: Int, textWidth: (String) -> Float): List<String>
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/ui/DialTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import app.quranradio.FakeClocks
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.Programme
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DialTest {
    private val clocks = FakeClocks(now = "2026-12-24T10:07:40Z") // 12:07 in Cairo, 13:07 in Riyadh
    private val schedule = FakeSchedule()
    private var position: Position? = null
    private val reader = DetailsReader(
        clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )

    @Before fun use24Hours() = ShadowSettings.set24HourTimeFormat(true)

    private fun dial() =
        dial(reader.read(), RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone()))

    private fun programme(title: String, from: String, to: String) =
        Programme(title, null, LocalDateTime.parse("2026-12-$from"), LocalDateTime.parse("2026-12-$to"))

    private fun places() = dial()!!.blocks.map { Triple(it.title, it.from, it.to) }

    @Test fun theWindowGoesFrom20MinutesAgoTo80MinutesAhead() {
        // Programmes 11:30 to 12:10 and 12:30 to 13:00 in Cairo, seen from 11:47.
        assertEquals(listOf(Triple("أ", 0L, 23L), Triple("ب", 43L, 73L)), places())
        assertEquals(listOf(true, false), dial()!!.blocks.map { it.isNow })
        assertEquals("13:07", dial()!!.now)
        assertEquals(listOf("13:00", "13:15", "13:30", "13:45", "14:00", "14:15"), dial()!!.quarters.map { it.text })
        assertEquals(listOf(13L, 28L, 43L, 58L, 73L, 88L), dial()!!.quarters.map { it.at })
    }

    @Test fun aQuarterAtTheEdgeIsThere() {
        clocks.now = "2026-12-24T10:05:00Z"
        assertEquals(listOf(0L, 15L, 30L, 45L, 60L, 75L, 90L), dial()!!.quarters.map { it.at })
    }

    @Test fun aGapStaysEmptyAndTheLaterStartWins() {
        schedule.nearby = listOf(
            programme("أ", "24T11:30", "24T12:10"), programme("ب", "24T12:05", "24T12:15"),
            programme("ج", "24T12:40", "24T12:41"),
        )
        assertEquals(listOf(Triple("أ", 0L, 18L), Triple("ب", 18L, 28L), Triple("ج", 53L, 54L)), places())
    }

    @Test fun theListChangeAtOneInTheMorningLeavesNoHole() {
        clocks.now = "2026-12-24T22:59:30Z" // 00:59 in Cairo
        schedule.nearby = listOf(programme("ليل", "25T00:30", "25T01:00"), programme("صباح", "25T01:00", "25T01:27"))
        assertEquals(listOf(Triple("ليل", 0L, 21L), Triple("صباح", 21L, 48L)), places())
        clocks.now = "2026-12-24T23:01:00Z"
        assertEquals(listOf(Triple("ليل", 0L, 19L), Triple("صباح", 19L, 46L)), places())
    }

    @Test fun midnightIsAnOrdinaryQuarter() {
        clocks.now = "2026-12-24T20:50:00Z" // 23:50 in Riyadh
        schedule.nearby = listOf(programme("أ", "24T22:40", "24T23:20"))
        assertEquals(listOf("23:30", "23:45", "00:00", "00:15", "00:30", "00:45", "01:00"), dial()!!.quarters.map { it.text })
        assertEquals(listOf(Triple("أ", 10L, 50L)), places())
    }

    @Test fun theNextPrayerIsMarkedOnlyInsideTheScale() {
        position = Position(21.42, 39.83, Instant.EPOCH)
        val asr = reader.read().nextPrayer!!.at
        clocks.now = asr.minusSeconds(80 * 60).toString()
        assertEquals("Asr", dial()!!.prayer?.text)
        clocks.now = asr.minusSeconds(82 * 60).toString()
        assertNull(dial()!!.prayer)
    }

    @Test fun withoutAScheduleTheScaleStaysAndWithoutAClockNothingDoes() {
        schedule.nearby = emptyList()
        schedule.answer = NowAndNext(null, null)
        assertTrue(dial()!!.blocks.isEmpty())
        assertEquals(6, dial()!!.quarters.size)
        clocks.now = "2020-01-01T00:00:00Z"
        assertNull(dial())
    }

    @Test fun theScaleRunsFromTheStartSide() {
        val block = DialBlock(10, 30, "أ", isNow = true)
        DialScale(1_200f, rightToLeft = false).run {
            assertEquals(240f, x(20))
            assertEquals(120f, left(block))
        }
        DialScale(1_200f, rightToLeft = true).run {
            assertEquals(960f, x(20))
            assertEquals(840f, left(block))
        }
    }

    /** Every letter is 10 dp wide here, and a minute is 12 dp. */
    private val textWidth = { text: String -> text.length * 10f }

    private fun shown(prayer: DialMark?, quarters: List<DialMark>) = listOf(false, true).map { rightToLeft ->
        DialScale(1_200f, rightToLeft).labels(Dial("13:07", emptyList(), quarters, prayer), 4f, textWidth).map { it.text }
    }.also { (english, arabic) -> assertEquals("the same in both directions", english, arabic) }.first()

    @Test fun labelsNeverTouch() {
        val quarters = listOf(0L, 15L, 30L, 98L).map { DialMark(it, "00:%02d".format(it)) }
        assertEquals("the edges have no room", listOf("00:15", "00:30"), shown(null, quarters))
        assertEquals("the prayer wins over a quarter", listOf("Maghrib", "00:15"), shown(DialMark(32, "Maghrib"), quarters))
        assertEquals("the needle wins over the prayer", listOf("00:15", "00:30"), shown(DialMark(23, "Asr"), quarters))
        val nearNeedle = listOf(DialMark(17, "00:17"), DialMark(24, "00:24"), DialMark(25, "00:25"))
        assertEquals(listOf("00:25"), shown(null, nearNeedle))
    }

    @Test fun aTitleNeverTouchesTheNeedle() {
        fun room(from: Long, to: Long, rightToLeft: Boolean) =
            DialScale(1_200f, rightToLeft).roomFor(DialBlock(from, to, "أ", isNow = true), inset = 10f)
        assertEquals(Room(250f, 184f), room(9, 37, rightToLeft = false)) // the needle stands at 240
        assertEquals("the longer side", Room(10f, 220f), room(0, 25, rightToLeft = false))
        assertEquals(Room(766f, 184f), room(9, 37, rightToLeft = true)) // here it stands at 960
        assertEquals("nothing in the way", Room(490f, 100f), room(40, 50, rightToLeft = false))
        assertEquals("it begins at the needle", Room(250f, 100f), room(20, 30, rightToLeft = false))
    }

    @Test fun aTitleIsWholeOrNotThere() {
        assertEquals(listOf("one two"), titleLines("one two", 70f, 2, textWidth))
        assertEquals(listOf("one", "two"), titleLines("one\ntwo", 60f, 2, textWidth))
        assertEquals(emptyList<String>(), titleLines("one two three", 60f, 2, textWidth))
        assertEquals(emptyList<String>(), titleLines("one two", 60f, 1, textWidth))
        assertEquals("never cut in a word", emptyList<String>(), titleLines("programme", 60f, 2, textWidth))
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.DialTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'DialMark'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/ui/Dial.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.runtime.Immutable
import app.quranradio.details.Details
import app.quranradio.details.MINUTES_AHEAD
import app.quranradio.details.MINUTES_BEFORE
import app.quranradio.schedule.CairoTime
import app.quranradio.text.RadioTexts
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Positions are minutes from the start side: 0 to 100, with the needle at 20. */
const val DIAL_MINUTES = MINUTES_BEFORE + MINUTES_AHEAD
const val NEEDLE_AT = MINUTES_BEFORE
private const val QUARTER = 15L

data class DialBlock(val from: Long, val to: Long, val title: String, val isNow: Boolean) {
    val minutes get() = to - from
}

data class DialMark(val at: Long, val text: String)

/** The schedule around now, like the scale of a radio. A gap in the list stays a gap. */
@Immutable
data class Dial(val now: String, val blocks: List<DialBlock>, val quarters: List<DialMark>, val prayer: DialMark?)

/** Null while the car's clock is not set. */
fun dial(details: Details, texts: RadioTexts): Dial? {
    if (details.date == null) return null
    val start = details.now.truncatedTo(ChronoUnit.MINUTES).minus(Duration.ofMinutes(NEEDLE_AT))
    fun at(instant: Instant) = Duration.between(start, instant).toMinutes()

    val list = details.nearby
    val blocks = list.mapIndexed { index, programme ->
        // The later start wins, as everywhere else.
        val end = listOfNotNull(programme.endCairoExclusive, list.getOrNull(index + 1)?.startCairo).min()
        DialBlock(
            from = at(CairoTime.instantOf(programme.startCairo)).coerceAtLeast(0),
            to = at(CairoTime.instantOf(end)).coerceAtMost(DIAL_MINUTES),
            title = programme.title,
            isNow = programme == details.programme.now,
        )
    }.filter { it.minutes > 0 }

    val firstQuarter = Math.floorMod(-start.epochSecond / 60, QUARTER)
    return Dial(
        now = texts.shortTime(details.now),
        blocks = blocks,
        quarters = (firstQuarter..DIAL_MINUTES step QUARTER).map {
            DialMark(it, texts.shortTime(start.plus(Duration.ofMinutes(it))))
        },
        prayer = details.nextPrayer?.let { DialMark(at(it.at), texts.prayer(it.prayer)) }
            ?.takeIf { it.at in 0..DIAL_MINUTES },
    )
}

/** Turns minutes into places on a scale of this width. In Arabic the scale runs from right to left. */
class DialScale(val width: Float, private val rightToLeft: Boolean) {
    val minute = width / DIAL_MINUTES

    fun x(at: Long): Float = if (rightToLeft) width - at * minute else at * minute

    fun left(block: DialBlock): Float = x(if (rightToLeft) block.to else block.from)

    /**
     * The marks whose label has room. The needle's label always stays, then comes the prayer.
     * A label that would touch another one, or leave the scale, is left out.
     */
    fun labels(dial: Dial, space: Float, textWidth: (String) -> Float): List<DialMark> {
        fun range(at: Long, text: String) = textWidth(text).let { x(at) - it / 2..x(at) + it / 2 }
        val taken = mutableListOf(range(NEEDLE_AT, dial.now))
        return (listOfNotNull(dial.prayer) + dial.quarters).filter { mark ->
            val own = range(mark.at, mark.text)
            val fits = own.start >= 0 && own.endInclusive <= width &&
                taken.all { own.start - space > it.endInclusive || own.endInclusive + space < it.start }
            if (fits) taken += own
            fits
        }
    }
}

/** A place for a title, in the same unit as the scale. */
data class Room(val left: Float, val width: Float)

/** Where the title of a block may stand. The needle never crosses a title, so beside it the larger side is taken. */
fun DialScale.roomFor(block: DialBlock, inset: Float): Room {
    val left = left(block) + inset
    val right = left(block) + block.minutes * minute - inset
    val needle = x(NEEDLE_AT)
    if (needle + inset <= left || needle - inset >= right) return Room(left, right - left)
    val before = needle - inset - left
    val after = right - needle - inset
    return if (after >= before) Room(needle + inset, after) else Room(left, before)
}

/** The title in whole words on at most this many lines, or nothing when it does not fit. */
fun titleLines(title: String, width: Float, lines: Int, textWidth: (String) -> Float): List<String> {
    val result = mutableListOf<String>()
    for (word in title.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        val longer = result.lastOrNull()?.let { "$it $word" }
        when {
            longer != null && textWidth(longer) <= width -> result[result.lastIndex] = longer
            result.size < lines && textWidth(word) <= width -> result += word
            else -> return emptyList()
        }
    }
    return result
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.DialTest"
```

Expected: `BUILD SUCCESSFUL`, 11 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/ui/DialTest.kt \
  app/src/main/kotlin/app/quranradio/ui/Dial.kt
git commit -m "Work out the dial of the schedule"
```

### Task 28: What the main screen and the list say

Two pure functions from facts to ready texts, so that the screens themselves decide nothing.
A description is cut at the end of a sentence or word, at 120 characters at most, because a driver may only glance at it.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/ui/HomeModel.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/TodayModel.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/HomeModelTest.kt`

**Interfaces:**

- Consumes: `RadioState` (Task 2), `Details` (22), `Usage` (21), `RadioTexts` (23), `dial` (27).
- Produces:

```kotlin
data class Labelled(val label: String, val value: String)
enum class PrayerPanel { TIMES, ASK, SEARCHING, NOT_AVAILABLE, HIDDEN }
data class PositionSearch(val allowed: Boolean, val searching: Boolean, val asked: Boolean)
data class HomeState(val radio: RadioState, val details: Details, val usage: Usage, val search: PositionSearch)
data class HomeModel(
    val state: String,
    val stateLine: String,
    val live: Boolean,
    val offersPlay: Boolean,
    val waitsForCarPlay: Boolean,
    val programmeRange: String?,
    val programmeLeft: String?,
    val programmeTitle: String?,
    val programmeDescription: String?,
    val programmeNote: String?,        // said instead of a programme
    val adhanNote: String?,
    val pictureUrl: String?,
    val next: Labelled?,               // time and title
    val sourceNote: String?,
    val date: String?,
    val hijri: String?,
    val prayerPanel: PrayerPanel,
    val nextPrayer: Labelled?,
    val nextPrayerIn: String?,
    val dial: Dial?,                   // null while the car's clock is not set
    val dialDescription: String,       // the dial for someone who cannot see it
)
fun homeModel(facts: HomeState, texts: RadioTexts): HomeModel
data class PrayerTime(val name: String, val time: String, val isNext: Boolean)
data class ProgrammeRow(val time: String, val title: String, val description: String?, val isNow: Boolean)
data class TodayModel(val prayers: List<PrayerTime>, val rows: List<ProgrammeRow>, val note: String?)
fun todayModel(details: Details, texts: RadioTexts): TodayModel
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/ui/HomeModelTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import app.quranradio.FakeClocks
import app.quranradio.details.DetailsReader
import app.quranradio.details.FakeSchedule
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.Focus
import app.quranradio.radio.Gate
import app.quranradio.radio.PlayerPhase
import app.quranradio.radio.RadioState
import app.quranradio.schedule.NowAndNext
import app.quranradio.schedule.ScheduleStatus
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.usage.Usage
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class HomeModelTest {
    private val clocks = FakeClocks()
    private val schedule = FakeSchedule()
    private var position: Position? = Position(21.42, 39.83, Instant.EPOCH)
    private var search = PositionSearch(allowed = false, searching = false, asked = false)
    private val reader = DetailsReader(
        clocks.clocks, schedule, { position }, { PrayerMethod.AUTOMATIC }, LocalDate.parse("2026-12-24"),
    )
    private val playing = RadioState(wanted = true, online = true, focus = Focus.HELD, player = PlayerPhase.PLAYING)

    private fun model(radio: RadioState = playing) = homeModel(
        HomeState(radio, reader.read(), Usage(2_520, 111_000_000, 1_000_000_000), search),
        RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone()),
    )

    @Test fun playing() {
        val model = model()
        assertEquals("Live", model.state)
        assertEquals("Official stream · 42 min · about 111 MB", model.stateLine)
        assertTrue(model.live)
        assertEquals("أ", model.programmeTitle)
        assertEquals("From the broadcaster's schedule", model.sourceNote)
        assertEquals("ب", model.next!!.value)
        assertFalse(model.waitsForCarPlay)
    }

    @Test fun stoppedShowsTheScheduleButNoSession() {
        val model = model(RadioState())
        assertEquals("أ", model.programmeTitle)
        assertEquals("About 1 GB this month", model.stateLine)
        assertFalse(model.live)
    }

    @Test fun aShortPauseKeepsTheSessionInView() {
        assertTrue(model(playing.copy(focus = Focus.LOST_FOR_NOW)).stateLine.startsWith("Official stream · "))
        assertFalse(model(playing.copy(focus = Focus.LOST_FOR_NOW)).live)
    }

    @Test fun minutesLeftAndMinutesUntilPrayer() {
        // The programme ends at 12:10 in Cairo.
        clocks.now = "2026-12-24T09:53:00Z"
        assertEquals("17 min left", model().programmeLeft)
        clocks.now = "2026-12-24T09:53:30Z"
        assertEquals("a started minute counts", "17 min left", model().programmeLeft)
        val prayer = reader.read().nextPrayer!!.at
        clocks.now = prayer.minusSeconds(31 * 60).toString()
        assertEquals("in 31 min", model().nextPrayerIn)
        clocks.now = prayer.minusSeconds(102 * 60).toString()
        assertEquals("in 1 h 42 min", model().nextPrayerIn)
    }

    @Test fun thePictureBelongsToTheProgrammeOfNow() {
        val address = "https://example.invalid/a.jpeg"
        schedule.answer = NowAndNext(schedule.first.copy(pictureUrl = address), schedule.second)
        assertEquals(address, model().pictureUrl)
        schedule.answer = NowAndNext(null, schedule.second.copy(pictureUrl = address))
        assertNull(model().pictureUrl)
    }

    /** The dial is a picture, so its words are said too. */
    @Test fun theDialIsDescribedWithNowAndNext() {
        assertTrue(model().dialDescription.matches(Regex("Scheduled now: أ, .+\\. Next programme: ب, .+")))
    }

    @Test fun waitingForCarPlayOffersPlayAndStayStopped() {
        val model = model(RadioState(wanted = true, online = true, gate = Gate.CARPLAY_MUSIC))
        assertTrue(model.offersPlay)
        assertTrue(model.waitsForCarPlay)
        assertEquals("The radio comes back by itself", model.stateLine)
    }

    @Test fun aGapIsNamedAndTheNextProgrammeStays() {
        schedule.answer = NowAndNext(null, schedule.second)
        assertEquals("No programme listed for this time", model().programmeNote)
        assertTrue("ب" in model().dialDescription)
        assertEquals("the dial still has its blocks", "From the broadcaster's schedule", model().sourceNote)
        assertEquals("ب", model().next!!.value)
    }

    @Test fun aMissingListSaysWhy() {
        schedule.today.value = null
        schedule.answer = NowAndNext(null, null)
        schedule.nearby = emptyList()
        mapOf(
            ScheduleStatus.LOADING to "Loading the schedule",
            ScheduleStatus.NOT_AVAILABLE to "Schedule not available",
            ScheduleStatus.NOT_PUBLISHED to "The broadcaster has not published this day yet",
        ).forEach { (status, words) ->
            schedule.status.value = status
            assertEquals(words, model().programmeNote)
            assertNull(model().sourceNote)
            assertEquals(words, model().dialDescription)
        }
    }

    @Test fun theAdhanNoteIsShownOutsideCairoOnly() {
        schedule.answer = NowAndNext(schedule.first.copy(title = "أذان الظهر"), null)
        assertEquals("Adhan at Cairo's time, not yours", model().adhanNote)
        clocks.zone = "Africa/Cairo"
        assertNull(model().adhanNote)
        schedule.answer = NowAndNext(schedule.first.copy(title = "أذانان"), null)
        clocks.zone = "Asia/Riyadh"
        assertNull(model().adhanNote)
    }

    @Test fun theProgrammePanelWithoutAPosition() {
        position = null
        assertEquals(PrayerPanel.ASK, model().prayerPanel)
        search = PositionSearch(allowed = true, searching = true, asked = true)
        assertEquals(PrayerPanel.SEARCHING, model().prayerPanel)
        search = PositionSearch(allowed = true, searching = false, asked = true)
        assertEquals(PrayerPanel.NOT_AVAILABLE, model().prayerPanel)
    }

    @Test fun aClockThatIsNotSetHidesTheDetails() {
        clocks.now = "2020-01-01T00:00:00Z"
        val model = model()
        assertNull(model.programmeTitle)
        assertNull(model.programmeNote)
        assertNull(model.date)
        assertNull(model.dial)
        assertNull(model.sourceNote)
        assertEquals(PrayerPanel.HIDDEN, model.prayerPanel)
    }

    /** Google: at most 120 characters of one text beside a driving person. */
    @Test fun aLongTextIsCutBetweenTwoWords() {
        assertEquals("قصير", glance("قصير"))
        val cut = glance("كلمة ".repeat(60))
        assertTrue("${cut.length}", cut.length in 100..120)
        assertTrue(cut.endsWith("كلمة…"))
    }

    @Test fun theListMarksNowAndTheNextPrayer() {
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, clocks.clocks.zone())
        val today = todayModel(reader.read(), texts)
        assertEquals(listOf(true, false), today.rows.map { it.isNow })
        assertEquals(listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"), today.prayers.map { it.name })
        assertEquals("Asr", today.prayers.single { it.isNext }.name)
        assertNull(today.note)
        clocks.now = reader.read().prayers!!.isha.toString()
        assertTrue("the next one is tomorrow's", todayModel(reader.read(), texts).prayers.none { it.isNext })
        schedule.today.value = null
        schedule.status.value = ScheduleStatus.NOT_AVAILABLE
        assertEquals("Schedule not available", todayModel(reader.read(), texts).note)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.HomeModelTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'PositionSearch'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/ui/HomeModel.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.runtime.Immutable
import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioState
import app.quranradio.schedule.CairoTime
import app.quranradio.schedule.ScheduleStatus
import app.quranradio.text.RadioTexts
import app.quranradio.usage.Usage
import java.time.ZoneId

data class Labelled(val label: String, val value: String)

/** What the prayer panel shows when there are no times. */
enum class PrayerPanel { TIMES, ASK, SEARCHING, NOT_AVAILABLE, HIDDEN }

/** What the screen knows about looking for the position. */
data class PositionSearch(val allowed: Boolean, val searching: Boolean, val asked: Boolean)

/** The facts for the main screen, without any words. */
data class HomeState(val radio: RadioState, val details: Details, val usage: Usage, val search: PositionSearch)

/** The main screen as ready texts. */
@Immutable
data class HomeModel(
    val state: String,
    val stateLine: String,
    val live: Boolean,
    val offersPlay: Boolean,
    val waitsForCarPlay: Boolean,
    val programmeRange: String?,
    val programmeLeft: String?,
    val programmeTitle: String?,
    val programmeDescription: String?,
    val programmeNote: String?,        // said instead of a programme
    val adhanNote: String?,
    val pictureUrl: String?,
    val next: Labelled?,               // time and title
    val sourceNote: String?,
    val date: String?,
    val hijri: String?,
    val prayerPanel: PrayerPanel,
    val nextPrayer: Labelled?,
    val nextPrayerIn: String?,
    val dial: Dial?,                   // null while the car's clock is not set
    val dialDescription: String,       // the dial for someone who cannot see it
)

fun homeModel(facts: HomeState, texts: RadioTexts): HomeModel {
    val (radio, details, usage, search) = facts
    val now = details.programme.now
    val next = details.programme.next
    val adhanElsewhere = now != null && now.title.startsWith("أذان ") && details.zone != ZoneId.of("Africa/Cairo")
    val note = if (now == null && details.date != null) missingProgramme(details, texts) else null
    val dial = dial(details, texts)
    return HomeModel(
        state = texts.state(radio),
        stateLine = stateLine(radio, usage, texts),
        live = radio.phase == Phase.PLAYING,
        offersPlay = texts.offersPlay(radio),
        waitsForCarPlay = radio.phase == Phase.YIELDED,
        programmeRange = now?.let(texts::range),
        programmeLeft = now?.let { texts.timeLeft(details.now, CairoTime.instantOf(it.endCairoExclusive)) },
        programmeTitle = now?.title?.let(::glance),
        programmeDescription = now?.description?.let(::glance),
        programmeNote = note,
        adhanNote = if (adhanElsewhere) texts[R.string.adhan_cairo] else null,
        pictureUrl = now?.pictureUrl,
        next = next?.let { Labelled(texts.startOf(it), glance(it.title)) },
        sourceNote = if (dial?.blocks.isNullOrEmpty()) null else texts[R.string.from_schedule],
        date = details.date?.let(texts::shortDate),
        hijri = details.date?.let(texts::hijri),
        prayerPanel = when {
            details.date == null -> PrayerPanel.HIDDEN
            details.prayers != null -> PrayerPanel.TIMES
            search.searching -> PrayerPanel.SEARCHING
            search.asked && search.allowed -> PrayerPanel.NOT_AVAILABLE
            else -> PrayerPanel.ASK
        },
        nextPrayer = details.nextPrayer?.let { Labelled(texts.prayer(it.prayer), texts.time(it.at)) },
        nextPrayerIn = details.nextPrayer?.let { texts.timeUntil(details.now, it.at) },
        dial = dial,
        dialDescription = listOfNotNull(
            now?.let { "${texts[R.string.scheduled_now]}: ${it.title}, ${texts.range(it)}" } ?: note,
            next?.let { "${texts[R.string.next_programme]}: ${it.title}, ${texts.startOf(it)}" },
        ).joinToString(". "),
    )
}

/** Google's limit for a text beside a driving person: 120 characters. It is cut between two words. */
internal fun glance(text: String): String =
    if (text.length <= GLANCE) text else text.take(GLANCE - 1).substringBeforeLast(' ').trimEnd() + "…"

private const val GLANCE = 120

/** The second line of the header: use while there is sound, otherwise the month, or what comes next. */
private fun stateLine(radio: RadioState, usage: Usage, texts: RadioTexts): String = when (radio.phase) {
    Phase.PLAYING, Phase.INTERRUPTED, Phase.CHECKING_SOUND -> listOf(
        texts.stream(radio.source),
        texts.listening(usage),
        texts.format(R.string.about_data, texts.data(usage.sessionBytes)),
    ).joinToString(" · ")
    Phase.YIELDED -> texts[R.string.comes_back]
    else -> texts.format(R.string.about_month, texts.data(usage.monthBytes))
}

internal fun missingProgramme(details: Details, texts: RadioTexts): String = texts[
    when {
        details.list != null -> R.string.no_programme
        details.scheduleStatus == ScheduleStatus.LOADING -> R.string.schedule_loading
        details.scheduleStatus == ScheduleStatus.NOT_PUBLISHED -> R.string.schedule_not_published
        else -> R.string.schedule_not_available
    }
]
```

Create `app/src/main/kotlin/app/quranradio/ui/TodayModel.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.runtime.Immutable
import app.quranradio.R
import app.quranradio.details.Details
import app.quranradio.details.Prayer
import app.quranradio.text.RadioTexts

data class PrayerTime(val name: String, val time: String, val isNext: Boolean)

data class ProgrammeRow(val time: String, val title: String, val description: String?, val isNow: Boolean)

/** The programme list of the day, with the six times above it. */
@Immutable
data class TodayModel(val prayers: List<PrayerTime>, val rows: List<ProgrammeRow>, val note: String?)

fun todayModel(details: Details, texts: RadioTexts): TodayModel {
    val rows = details.list?.items.orEmpty().map {
        ProgrammeRow(texts.startOf(it), it.title, it.description, isNow = it == details.programme.now)
    }
    return TodayModel(
        prayers = prayers(details, texts),
        rows = rows,
        note = if (rows.isEmpty() && details.date != null) missingProgramme(details, texts) else null,
    )
}

private fun prayers(details: Details, texts: RadioTexts): List<PrayerTime> {
    val day = details.prayers ?: return emptyList()
    val next = details.nextPrayer
    return listOf(
        Triple(R.string.fajr, day.fajr, Prayer.FAJR),
        Triple(R.string.sunrise, day.sunrise, null),
        Triple(R.string.dhuhr, day.dhuhr, Prayer.DHUHR),
        Triple(R.string.asr, day.asr, Prayer.ASR),
        Triple(R.string.maghrib, day.maghrib, Prayer.MAGHRIB),
        Triple(R.string.isha, day.isha, Prayer.ISHA),
    ).map { (name, at, prayer) ->
        PrayerTime(texts[name], texts.shortTime(at), isNext = prayer != null && next?.prayer == prayer && next.at == at)
    }
}
```

- [ ] **Step 4: Run it to see it pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.HomeModelTest"
```

Expected: `BUILD SUCCESSFUL`, 14 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/ui/HomeModelTest.kt \
  app/src/main/kotlin/app/quranradio/ui/HomeModel.kt \
  app/src/main/kotlin/app/quranradio/ui/TodayModel.kt
git commit -m "Say what the main screen and the list show"
```

### Task 29: Main screen

From top to bottom: the state with two buttons, then Play or Stop with the picture, the programme and the next prayer, then the dial.
It fits without scrolling from 360 dp in height at normal text size, and the tests check it at 1200x480, 880x360 and 1840x720 dp.
If the car uses larger text, the page scrolls instead of losing its end.
Below 600 dp in width everything stacks.

| When space is short | What happens |
|---|---|
| First | The description loses its lines |
| Then | The date, and then the Hijri date |
| Then | The picture gets smaller, and goes below 160 dp in width |
| Below 440 dp in height | Smaller gaps and titles, and "Stay stopped" stands beside Play |
| Never | The button, the state, the title and the needle go |

The font is IBM Plex Sans Arabic for both languages, in two weights.
All its digits have the same width, so the times do not jump.
`PaletteTest` measures the contrast of every text by day and by night.
`RedrawTest` counts what one new minute costs: at most a third of the parts, and nothing at all when no text changed.

**Files:**

- Create: `app/src/main/res/drawable/ic_back.xml`
- Create: `app/src/main/kotlin/app/quranradio/ui/Palette.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/HomeSizes.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/Parts.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/DialView.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/HomeScreen.kt`
- Create: `app/src/main/res/font/plex_arabic_regular.ttf`
- Create: `app/src/main/res/font/plex_arabic_medium.ttf`
- Create: `app/src/main/assets/licences/ibm-plex-ofl.txt`
- Test: `app/src/test/kotlin/app/quranradio/ui/ScreenFixtures.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/PaletteTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/HomeSizesTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/HomeScreenTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/RedrawTest.kt`

**Interfaces:**

- Consumes: `HomeModel` (Task 28), `Dial` and `DialScale` (27), `RadioTexts` (23), `Appearance` (20).
- Produces:

```kotlin
fun Context.inAppearance(appearance: Appearance): Context
class Palette(context: Context) { val dark: Boolean; val ground: Color /* and the other colours of colors.xml */ }
val colours: Palette   // @Composable, the ones in use
val LocalTexts: ProvidableCompositionLocal<RadioTexts>
val plex: FontFamily
@Composable fun RadioTheme(texts: RadioTexts, palette: Palette, content: @Composable () -> Unit)
@Composable fun Words(text: String, size: Float, line: Float, ...)        // one text in the app's font
@Composable fun ArabicText(text: String, size: Float, line: Float, ...)   // a text of the broadcaster, from right to left
@Composable fun Tile(onClick: () -> Unit, ...)
@Composable fun SideButton(text: String, modifier: Modifier = Modifier, side: Dp = 26.dp, onClick: () -> Unit)
@Composable fun PageHeader(title: String, below: String, small: Boolean, back: () -> Unit)
data class HomeSizes { companion object { fun of(width: Float, height: Float, text: Float): HomeSizes } }
@Composable fun DialView(...)
data class HomeActions(
    val play: () -> Unit,
    val stop: () -> Unit,
    val showPrayerTimes: () -> Unit,
    val openToday: () -> Unit,
    val openSettings: () -> Unit,
)
@Composable fun HomeScreen(model: HomeModel, actions: HomeActions, picture: ImageBitmap? = null)
// Test helpers: fullHome: HomeModel; longHome: HomeModel
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/ui/ScreenFixtures.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

/** The main screen with every detail there. All programmes in the tests are invented. */
internal val fullHome = HomeModel(
    state = "Live",
    stateLine = "Official stream · 42 min · about 111 MB",
    live = true,
    offersPlay = false,
    waitsForCarPlay = false,
    programmeRange = "\u206614:09 – 14:36\u2069",
    programmeLeft = "17 min left",
    programmeTitle = "حديث المساء",
    programmeDescription = "وصف قصير لهذا البرنامج",
    programmeNote = null,
    adhanNote = null,
    pictureUrl = null,
    date = "Thu 24 December",
    hijri = "15 Rajab 1448",
    prayerPanel = PrayerPanel.TIMES,
    nextPrayer = Labelled("Asr", "14:51"),
    nextPrayerIn = "in 31 min",
    dial = Dial(
        now = "14:20",
        blocks = listOf(
            DialBlock(0, 9, "أسئلة وأجوبة", false), DialBlock(9, 37, "حديث المساء", true),
            DialBlock(37, 46, "عنوان أطول من مكانه هنا", false), DialBlock(46, 51, "عنوان لا مكان له", false),
            DialBlock(62, 68, "كتاب وكاتب", false), DialBlock(68, 100, "مجلس العلم", false),
        ),
        quarters = listOf("14:15", "14:30", "14:45", "15:00", "15:15", "15:30").mapIndexed { index, time ->
            DialMark(15L + 15 * index, time)
        },
        prayer = DialMark(51, "Asr"),
    ),
    next = Labelled("14:37", "جولة في كتاب"),
    sourceNote = "From the broadcaster's schedule",
    dialDescription = "Scheduled now: حديث المساء, 14:09 – 14:36",
)

internal val fullToday = TodayModel(
    prayers = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha").zip(
        listOf("05:11", "06:35", "11:53", "14:51", "17:11", "18:41"),
    ) { name, time -> PrayerTime(name, time, isNext = name == "Asr") },
    rows = List(40) { ProgrammeRow("%02d:00".format(it % 24), "برنامج $it", "وصف $it", isNow = it == 20) },
    note = null,
)

/** The longest texts that the app can show at once. */
internal val longHome = fullHome.copy(
    state = "No sound from the station. Trying again",
    live = false,
    programmeRange = "\u206610:09 – 10:36 PM\u2069",
    programmeLeft = "1 h 17 min left",
    programmeTitle = glance("عنوان طويل جدًا لبرنامج في الجدول ".repeat(20)),
    programmeDescription = glance("وصف طويل للبرنامج ".repeat(20)),
    next = Labelled("10:37 PM", "عنوان طويل جدًا لبرنامج في الجدول ".repeat(5)),
    date = "Wed 30 September",
    hijri = "29 Jumada al-Akhirah 1448",
    nextPrayer = Labelled("Maghrib", "10:51 PM"),
    nextPrayerIn = "in 10 h 42 min",
)
```

Create `app/src/test/kotlin/app/quranradio/ui/PaletteTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.quranradio.R
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PaletteTest {
    private fun palette(appearance: Appearance) = Palette(testContext().inAppearance(appearance))

    private val nightGround = Color(0xFF0A1512)
    private val dayGround = Color(0xFFEDF3EF)

    @Test @Config(qualifiers = "night") fun atNightTheCarMakesItDark() {
        assertEquals(nightGround, palette(Appearance.SAME_AS_CAR).ground)
        assertEquals(dayGround, palette(Appearance.LIGHT).ground)
        assertFalse(palette(Appearance.LIGHT).dark)
    }

    @Test @Config(qualifiers = "notnight") fun byDayTheCarMakesItLight() {
        assertEquals(dayGround, palette(Appearance.SAME_AS_CAR).ground)
        assertEquals(nightGround, palette(Appearance.DARK).ground)
        assertTrue(palette(Appearance.DARK).dark)
    }


    private fun contrast(one: Color, other: Color): Float {
        val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** Every text and graphic, on every ground that it stands on. */
    private fun pairs(appearance: Appearance): Pair<Map<String, Float>, Map<String, Float>> {
        val c = palette(appearance)
        val widget = Color(testContext().inAppearance(appearance).getColor(R.color.widget_ground))
        fun on(name: String, ground: Color, vararg inks: Pair<String, Color>) =
            inks.map { (ink, colour) -> "$ink on $name" to contrast(colour, ground) }
        val text = "text" to c.text
        val second = "second text" to c.secondText
        val sound = "sound" to c.sound
        val time = "time" to c.time
        val texts = on("ground", c.ground, text, second, time, "source text" to c.sourceText) +
            on("row", c.row, text, second, sound, "quiet title" to c.quietTitle) +
            on("small button", c.smallButton, text) +
            on("on air", c.onAir, text, second, time, "quiet title" to c.quietTitle) +
            on("stop", c.stop, text) +
            on("sound", c.sound, "its text" to c.onSound) +
            on("time", c.time, "its text" to c.onTime) +
            on("widget", widget, text, second, sound, time)
        val graphics = on("ground", c.ground, sound, time, second, "stop line" to c.stopLine, "tick" to c.tick) +
            on("stop", c.stop, "stop line" to c.stopLine) +
            on("row", c.row, sound, "switch off" to c.switchOff) +
            on("switch off", c.switchOff, second)
        return texts.toMap() to graphics.toMap()
    }

    @Test fun everyTextCanBeReadByDayAndByNight() = listOf(Appearance.LIGHT, Appearance.DARK).forEach {
        assertEquals("$it", emptyMap<String, Float>(), pairs(it).first.filterValues { found -> found < 4.5f })
    }

    /**
     * These three stay below 3 to 1, and none of them says anything alone: the minute ticks stand between the marks
     * of the quarters, a switch has its knob and the word Off, and the Stop button's line also stands on the ground.
     */
    @Test fun onlyTheseGraphicsAreFainter() = mapOf(
        Appearance.DARK to setOf("tick on ground", "switch off on row", "stop line on stop"),
        Appearance.LIGHT to setOf("tick on ground", "switch off on row"),
    ).forEach { (appearance, faint) ->
        assertEquals("$appearance", faint, pairs(appearance).second.filterValues { found -> found < 3f }.keys)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ui/HomeSizesTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSizesTest {
    @Test fun theDrawnSizeHasRoomForEverything() {
        val sizes = HomeSizes.of(1_200f, 480f, 1f)
        assertEquals(320f, sizes.pictureWidth)
        assertEquals(180f, sizes.pictureHeight)
        assertEquals(3, sizes.dateLines)
        assertTrue(sizes.stayUnderPlay && !sizes.low)
    }

    @Test fun theDatesGoBeforeThePicture() {
        val low = HomeSizes.of(1_200f, 360f, 1f)
        assertEquals(1, low.dateLines)
        assertTrue("smaller", low.pictureWidth in 160f..<320f)
        assertEquals("none", 0f, HomeSizes.of(880f, 360f, 1f).pictureWidth)
    }

    @Test fun theButtonsKeepTheirSizeEverywhere() {
        for (height in 300..720 step 10) for (text in listOf(1f, 1.3f, 1.6f)) {
            val sizes = HomeSizes.of(880f, height.toFloat(), text)
            assertTrue(sizes.body >= 96)
            if (sizes.stayUnderPlay) assertTrue(sizes.body - 76 - 23 >= 96)
        }
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ui/HomeScreenTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val CAR = "w1200dp-h480dp-land"          // 1280x480 without the car's bar
private const val LOW = "w880dp-h360dp-land"           // 960x360 without the car's bar
private const val LARGE = "w1840dp-h720dp-land"        // 1920x720 without the car's bar

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = CAR)
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()
    private val picture: ImageBitmap by lazy {
        Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun show(language: AppLanguage = AppLanguage.ENGLISH, screen: @Composable () -> Unit) {
        val texts = RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh"))
        compose.setContent { RadioTheme(texts, Palette(testContext()), screen) }
    }

    private val actions = HomeActions(
        play = { done += "play" }, stop = { done += "stop" }, showPrayerTimes = { done += "prayer times" },
        openToday = { done += "today" }, openSettings = { done += "settings" },
    )

    private fun button(text: String) = compose.onNode(hasClickAction() and hasText(text))
    private fun dial() = compose.onNodeWithContentDescription("Scheduled now", substring = true)

    private fun SemanticsNodeInteraction.isInside(): SemanticsNodeInteraction {
        val screen = RuntimeEnvironment.getApplication().resources.configuration
        val bounds = assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$bounds", bounds.top >= 0.dp && bounds.bottom <= screen.screenHeightDp.dp)
        assertTrue("$bounds", bounds.left >= 0.dp && bounds.right <= screen.screenWidthDp.dp)
        return this
    }

    private val always = listOf(
        "Live", "Official stream · 42 min · about 111 MB", "Today", "Settings", "Stop", "Scheduled now",
        "حديث المساء", "\u206614:09 – 14:36\u2069", "17 min left", "Thu 24 December", "15 Rajab 1448", "Asr",
        "14:51", "Next prayer", "in 31 min", "From the broadcaster's schedule", "Next", "14:37", "جولة في كتاب",
    )

    private fun allFits(texts: List<String>) {
        show { HomeScreen(fullHome, actions, picture) }
        texts.forEach { compose.onNodeWithText(it).isInside() }
        dial().isInside()
    }

    @Test fun everythingFitsInTheCar() {
        allFits(always + fullHome.programmeDescription!!)
        val bounds = compose.onNodeWithTag("picture").isInside().getUnclippedBoundsInRoot()
        assertEquals(320f, (bounds.right - bounds.left).value, 1f)
    }

    @Test @Config(qualifiers = LARGE) fun everythingFitsOnALargeScreen() = allFits(always + fullHome.programmeDescription!!)

    /** The description goes first, then the date of the car, then the picture. */
    @Test @Config(qualifiers = LOW) fun onALowScreenTheLessImportantPartsGo() {
        allFits(always - "Thu 24 December")
        compose.onNodeWithText("Thu 24 December").assertDoesNotExist()
        compose.onNodeWithTag("picture").assertDoesNotExist()
    }

    private fun longTextsFit(low: Boolean) {
        show { HomeScreen(longHome.copy(waitsForCarPlay = true, offersPlay = true), actions, picture) }
        button("Play").isInside().assertHeightIsAtLeast(96.dp).assertWidthIsAtLeast(96.dp)
        button("Stay stopped").isInside().assertHeightIsAtLeast(76.dp)
        listOf(longHome.state, longHome.programmeTitle!!, longHome.sourceNote!!, "1 h 17 min left", "10:51 PM", "in 10 h 42 min", "Next prayer")
            .forEach { compose.onNodeWithText(it).isInside() }
        dial().isInside()
        if (low) compose.onNodeWithText(longHome.hijri!!).isInside()
    }

    @Test fun aLongTitleDoesNotPushTheButtonOut() = longTextsFit(low = false)

    @Test @Config(qualifiers = LOW) fun norDoesItOnALowScreen() = longTextsFit(low = true)

    @Test @Config(qualifiers = LOW) fun withVeryLargeTextEverythingCanStillBeReached() {
        RuntimeEnvironment.setFontScale(1.6f)
        show { HomeScreen(fullHome, actions) }
        button("Stop").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("in 31 min").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("From the broadcaster's schedule").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("stop"), done)
    }

    @Test fun buttonsAreLargeAndDoWhatTheySay() {
        show { HomeScreen(fullHome.copy(offersPlay = true, waitsForCarPlay = true), actions) }
        button("Play").assertHeightIsAtLeast(96.dp).performClick()
        listOf("Stay stopped", "Today", "Settings").forEach { button(it).assertHeightIsAtLeast(76.dp).performClick() }
        assertEquals(listOf("play", "stop", "today", "settings"), done)
    }

    @Test fun stopStops() {
        show { HomeScreen(fullHome, actions) }
        button("Stop").performClick()
        assertEquals(listOf("stop"), done)
    }

    @Test fun withoutAPictureTheTextMovesOver() {
        show { HomeScreen(fullHome, actions) }
        assertEquals(232f, compose.onNodeWithText("Scheduled now").getUnclippedBoundsInRoot().left.value, 1f)
    }

    @Test @Config(qualifiers = LOW) fun withoutAPositionOneButtonAsksForIt() {
        val panel = fullHome.copy(
            prayerPanel = PrayerPanel.ASK, nextPrayer = null, nextPrayerIn = null,
        )
        show { HomeScreen(panel, actions) }
        button("Show prayer times").isInside().performClick()
        assertEquals(listOf("prayer times"), done)
    }

    @Test fun withoutAScheduleTheDialStays() {
        val empty = fullHome.copy(
            programmeTitle = null, programmeNote = "Loading the schedule", dial = fullHome.dial!!.copy(blocks = emptyList()),
            next = null, sourceNote = null, dialDescription = "Schedule not available",
        )
        show { HomeScreen(empty, actions) }
        compose.onNodeWithText("Quran Radio").isInside()
        compose.onNodeWithText("Loading the schedule").isInside()
        compose.onNodeWithContentDescription("Schedule not available").isInside()
    }

    @Test fun inArabicTheSidesSwap() {
        show(AppLanguage.ARABIC) { HomeScreen(fullHome, actions, picture) }
        val button = button("إيقاف").getUnclippedBoundsInRoot()
        val picture = compose.onNodeWithTag("picture").getUnclippedBoundsInRoot()
        val date = compose.onNodeWithText("15 Rajab 1448").getUnclippedBoundsInRoot()
        assertTrue(button.left > picture.left && picture.left > date.left)
    }

    @Test @Config(qualifiers = "w400dp-h800dp-port") fun aNarrowWindowStacksAndScrolls() {
        show { HomeScreen(fullHome, actions, picture) }
        compose.onNodeWithText("From the broadcaster's schedule").performScrollTo().assertIsDisplayed()
    }

    /** The needle is amber, a fifth of the way from the start side. */
    @Test fun theDialIsDrawnFromTheStartSide() {
        var arabic by mutableStateOf(false)
        val palette = Palette(testContext())
        compose.setContent {
            val language = if (arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH
            RadioTheme(RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh")), palette) {
                Box(Modifier.requiredSize(1_000.dp, 200.dp)) {
                    DialView(fullHome.dial!!, HomeSizes.of(1_200f, 480f, 1f), "dial")
                }
            }
        }
        fun amberAt(x: Int) =
            compose.onNodeWithContentDescription("dial").captureToImage().toPixelMap()[x, 2] == palette.time
        assertTrue(amberAt(200) && !amberAt(800))
        arabic = true
        compose.waitForIdle()
        assertTrue(amberAt(800) && !amberAt(200))
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ui/RedrawTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.RecomposeScope
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.CompositionObserver
import androidx.compose.runtime.tooling.ObservableComposition
import androidx.compose.runtime.tooling.setObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The car is weak, so the main screen may work only for what changed. */
@OptIn(ExperimentalComposeRuntimeApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1200dp-h480dp-land")
class RedrawTest {
    @get:Rule val compose = createComposeRule()
    private var model by mutableStateOf(fullHome)
    private var draws = 0
    private var parts = 0
    private val actions = HomeActions({}, {}, {}, {}, {})

    private val counter = object : CompositionObserver {
        override fun onScopeEnter(scope: RecomposeScope) { parts++ }
        override fun onBeginComposition(composition: ObservableComposition) = Unit
        override fun onReadInScope(scope: RecomposeScope, value: Any) = Unit
        override fun onScopeExit(scope: RecomposeScope) = Unit
        override fun onEndComposition(composition: ObservableComposition) = Unit
        override fun onScopeInvalidated(scope: RecomposeScope, value: Any?) = Unit
        override fun onScopeDisposed(scope: RecomposeScope) = Unit
    }

    private fun show() {
        val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, ZoneId.of("Asia/Riyadh"))
        val palette = Palette(testContext())
        compose.setContent {
            currentComposer.composition.setObserver(counter)
            RadioTheme(texts, palette) {
                Box(Modifier.drawWithContent { draws++; drawContent() }) { HomeScreen(model, actions) }
            }
        }
        compose.waitForIdle()
    }

    /** How many parts and drawings one change costs. */
    private fun cost(change: () -> Unit): Pair<Int, Int> {
        parts = 0
        draws = 0
        change()
        compose.waitForIdle()
        return parts to draws
    }

    @Test fun theSameTextsDrawNothing() {
        show()
        assertEquals(0 to 0, cost { model = model.copy() })
        assertEquals("a minute without news", 0 to 0, cost { compose.mainClock.advanceTimeBy(60_000) })
    }

    @Test fun aMinuteTouchesOnlyItsOwnTexts() {
        show()
        val all = parts
        val (minute, _) = cost { model = model.copy(programmeLeft = "16 min left") }
        assertTrue("$minute of $all", minute in 1..all / 3)
    }
}
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.PaletteTest" --tests "app.quranradio.ui.HomeSizesTest" --tests "app.quranradio.ui.HomeScreenTest" --tests "app.quranradio.ui.RedrawTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'HomeActions'` among the errors.

- [ ] **Step 3: Get the font and its licence**

The release is fixed by its tag, and the files by their SHA-256.

```shell
font="$(mktemp -d)"
curl --fail --silent --show-error --location --max-time 120 -o "$font/plex.zip" \
  'https://github.com/IBM/plex/releases/download/%40ibm%2Fplex-sans-arabic%401.1.0/ibm-plex-sans-arabic.zip'
echo "f03915581aea37d82792c188b08064023a73494d679b8e19f85f5971db714013  $font/plex.zip" | shasum -a 256 -c -
unzip -q "$font/plex.zip" -d "$font"
mkdir -p app/src/main/res/font app/src/main/assets/licences
cp "$font/ibm-plex-sans-arabic/fonts/complete/ttf/IBMPlexSansArabic-Regular.ttf" app/src/main/res/font/plex_arabic_regular.ttf
cp "$font/ibm-plex-sans-arabic/fonts/complete/ttf/IBMPlexSansArabic-Medium.ttf" app/src/main/res/font/plex_arabic_medium.ttf
cp "$font/ibm-plex-sans-arabic/LICENSE.txt" app/src/main/assets/licences/ibm-plex-ofl.txt
shasum -a 256 -c - <<'SUMS'
8e0f1046c736bf939d4939ee3ae0116acf61cbcd6592deae7656761627080981  app/src/main/res/font/plex_arabic_regular.ttf
eef162792cf2a6ba5af7943af9f86843b1286ab67aaf615c18c07fd8e97a4a90  app/src/main/res/font/plex_arabic_medium.ttf
7e6b2818edbd8f6a01ae80641cc8f16a51080d08fb4e532be3a0b6f74adb07da  app/src/main/assets/licences/ibm-plex-ofl.txt
SUMS
```

Expected: Four lines that end with `OK`.
If one does not, stop and tell the user: do not use another copy of the font.

- [ ] **Step 4: Write the colours, the sizes and the small parts**

Create `app/src/main/res/drawable/ic_back.xml`:

```xml
<!-- SPDX-License-Identifier: GPL-3.0-only -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="29dp"
    android:height="29dp"
    android:autoMirrored="true"
    android:viewportWidth="44"
    android:viewportHeight="44">
    <path
        android:pathData="M27,8L13,22L27,36"
        android:strokeColor="#FFFFFFFF"
        android:strokeLineCap="round"
        android:strokeLineJoin="round"
        android:strokeWidth="5" />
</vector>
```

Create `app/src/main/kotlin/app/quranradio/ui/Palette.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Configuration.UI_MODE_NIGHT_MASK
import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.quranradio.R
import app.quranradio.settings.Appearance

/** This context in the chosen appearance. "Same as the car" leaves it as Android made it. */
fun Context.inAppearance(appearance: Appearance): Context {
    val night = when (appearance) {
        Appearance.SAME_AS_CAR -> return this
        Appearance.LIGHT -> UI_MODE_NIGHT_NO
        Appearance.DARK -> UI_MODE_NIGHT_YES
    }
    val config = Configuration(resources.configuration)
    config.uiMode = (config.uiMode and UI_MODE_NIGHT_MASK.inv()) or night
    return createConfigurationContext(config)
}

/** The colours of values/colors.xml, light or dark as this context says. */
class Palette(context: Context) {
    /** A car that says neither day nor night gets the dark colours, as the resources do. */
    val dark = context.resources.configuration.uiMode and UI_MODE_NIGHT_MASK != UI_MODE_NIGHT_NO

    private val read = { id: Int -> Color(context.getColor(id)) }
    val ground = read(R.color.ground)
    val row = read(R.color.row)
    val smallButton = read(R.color.small_button)
    val onAir = read(R.color.on_air)
    val stop = read(R.color.stop)
    val stopLine = read(R.color.stop_line)
    val text = read(R.color.text)
    val secondText = read(R.color.second_text)
    val sourceText = read(R.color.source_text)
    val quietTitle = read(R.color.quiet_title)
    val tick = read(R.color.tick)
    val sound = read(R.color.sound)
    val onSound = read(R.color.on_sound)
    val time = read(R.color.time)
    val onTime = read(R.color.on_time)
    val switchOff = read(R.color.switch_off)
}

val LocalPalette = staticCompositionLocalOf<Palette> { error("no palette") }

/** The colours in use. */
val colours: Palette @Composable get() = LocalPalette.current
```

Create `app/src/main/kotlin/app/quranradio/ui/HomeSizes.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

/**
 * What the main screen has room for. All numbers are dp, and `text` is the car's text size, 1 by default.
 * When space is short the description goes first, then the dates, then the picture gets smaller and goes.
 * They stand in different columns, so each of them goes only when its own column has no room.
 */
data class HomeSizes(
    val low: Boolean,              // smaller gaps, and one line of titles on the dial
    val body: Float,               // the height between the header and the dial
    val dateLines: Int,
    val pictureWidth: Float,       // 0 when there is no room
    val stayUnderPlay: Boolean,    // or beside it
) {
    val pictureHeight get() = pictureWidth * 9 / 16
    val block get() = if (low) 36f else 67f
    val gap get() = if (low) 4f else 11f
    val underDial get() = if (low) 0f else 4f
    val textGap get() = if (low) 0f else 2f

    /** Blocks, ticks and labels, without the line under them. */
    fun dial(text: Float) = block + DIAL_EXTRA + LINE * text

    companion object {
        const val BUTTON = 176f
        const val BUTTONS_BESIDE = 240f
        const val PRAYERS = 240f
        const val COLUMN_GAP = 27f
        const val SIDE = 29f
        const val TOUCH = 76f
        const val BETWEEN = 23f
        const val TITLE_LINE = 44f
        const val LINE = 31f
        const val DESCRIPTION_LINE = 37f

        private const val LOW_BELOW = 440f
        private const val FULL_BODY = 240f
        private const val MIN_TEXT = 300f
        private const val MIN_PICTURE = 160f
        private const val DIAL_EXTRA = 21f

        fun of(width: Float, height: Float, text: Float): HomeSizes {
            val low = height < LOW_BELOW
            val draft = HomeSizes(low, 0f, dateLines = 0, pictureWidth = 0f, stayUnderPlay = false)
            val header = maxOf(TOUCH, 73 * text)
            val rest = header + draft.dial(text) + LINE * text + 3 * draft.gap + 2 * draft.underDial
            // The label, a title of two lines, and the time are never cut. Rather the page scrolls.
            val least = (2 * LINE + 2 * TITLE_LINE) * text + 3 * draft.textGap
            val body = (height - rest).coerceIn(least, maxOf(least, FULL_BODY))
            val prayer = (2 * LINE + TITLE_LINE) * text + 6 * draft.textGap
            val free = width - 2 * SIDE - BUTTON - PRAYERS - 3 * COLUMN_GAP - MIN_TEXT * text
            val picture = minOf(320f, body * 16 / 9, free)
            return draft.copy(
                body = body,
                // A long Hijri date takes two lines, so both dates need three.
                dateLines = ((body - prayer) / (LINE * text)).toInt().coerceIn(0, 3),
                pictureWidth = if (picture >= MIN_PICTURE) picture else 0f,
                stayUnderPlay = body >= 96 + TOUCH + BETWEEN,
            )
        }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/ui/Parts.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quranradio.R
import app.quranradio.text.RadioTexts

/** The app's own texts, which can be in another language than the car. */
val LocalTexts = staticCompositionLocalOf<RadioTexts> { error("no texts") }

/** For Arabic and Latin, in the two weights that can be read at a glance. All its digits have the same width. */
val plex = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
)

@Composable
fun RadioTheme(texts: RadioTexts, palette: Palette, content: @Composable () -> Unit) {
    val direction = if (texts.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalTexts provides texts,
        LocalPalette provides palette,
        LocalLayoutDirection provides direction,
        content = content,
    )
}

/**
 * One piece of text. `line` is the height of a line, so that the screen can count on it.
 * With `shrink` it may get smaller to stay on its line, but never below 20 sp.
 */
@Composable
fun Words(
    text: String,
    size: Float,
    line: Float,
    modifier: Modifier = Modifier,
    colour: Color = colours.text,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
    shrink: Boolean = false,
) = Text(
    text, if (shrink) modifier.lineBox(line) else modifier,
    autoSize = if (shrink) TextAutoSize.StepBased(20.sp, size.sp, 0.5.sp) else null,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = TextStyle(colour, size.sp, weight, fontFamily = plex, lineHeight = line.sp, textAlign = align),
)

/** A text that can shrink forgets its line height and takes more, so here it gets exactly its line. */
private fun Modifier.lineBox(line: Float) = layout { measurable, constraints ->
    val text = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = line.sp.roundToPx()
    layout(text.width, height) { text.placeRelative(0, (height - text.height) / 2) }
}

/** Programme text is always Arabic and always reads from right to left. It stands at the start side. */
@Composable
fun arabicStyle(size: Float, line: Float, colour: Color, weight: FontWeight) = TextStyle(
    colour, size.sp, weight, fontFamily = plex, lineHeight = line.sp, textDirection = TextDirection.Rtl,
    textAlign = if (LocalLayoutDirection.current == LayoutDirection.Ltr) TextAlign.Left else TextAlign.Right,
)

@Composable
fun ArabicText(
    text: String,
    size: Float,
    line: Float,
    modifier: Modifier = Modifier,
    colour: Color = colours.text,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
) = Text(
    text, modifier,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = arabicStyle(size, line, colour, weight),
)

/** Every button. Its content is centred. */
@Composable
fun Tile(
    onClick: () -> Unit,
    colour: Color,
    corner: Dp,
    modifier: Modifier = Modifier,
    line: Color? = null,
    content: @Composable () -> Unit,
) = Surface(
    onClick = onClick,
    modifier = modifier.semantics { role = Role.Button },
    shape = RoundedCornerShape(corner),
    color = colour,
    contentColor = colours.text,
    border = line?.let { BorderStroke(2.dp, it) },
) { Box(contentAlignment = Alignment.Center) { content() } }

/** Every button except the large one: at least 76 dp, Google's size for a finger in a car. */
@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, side: Dp = 26.dp, onClick: () -> Unit) =
    Tile(onClick, colours.smallButton, 16.dp, modifier.defaultMinSize(minWidth = 76.dp, minHeight = 76.dp)) {
        Words(text, 24f, 30f, Modifier.padding(horizontal = side), maxLines = 2, align = TextAlign.Center)
    }

/** The top of the programme list and of the settings. */
@Composable
fun PageHeader(title: String, below: String, small: Boolean, back: () -> Unit) {
    val name = LocalTexts.current[R.string.back]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(19.dp)) {
        Tile(back, colours.smallButton, 16.dp, Modifier.size(76.dp).semantics { contentDescription = name }) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = null, Modifier.size(29.dp))
        }
        Column {
            Words(title, 32f, 41f, weight = FontWeight.Medium)
            Words(below, if (small) 20f else 24f, if (small) 28f else 32f, colour = colours.secondText)
        }
    }
}
```

- [ ] **Step 5: Draw the dial and the screen**

Create `app/src/main/kotlin/app/quranradio/ui/DialView.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The dial, in one drawing without movement. It changes only with the screen's own refresh. */
@Composable
fun DialView(dial: Dial, sizes: HomeSizes, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val height = sizes.dial(LocalDensity.current.fontScale).dp
    val palette = colours
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        DialDrawing(this, measurer, palette, dial, sizes.block.dp.toPx()).draw()
    }
}

private class DialDrawing(
    private val scope: DrawScope,
    private val measurer: TextMeasurer,
    private val colours: Palette,
    private val dial: Dial,
    private val blockHeight: Float,
) {
    private val rightToLeft = scope.layoutDirection == LayoutDirection.Rtl
    private val scale = DialScale(scope.size.width, rightToLeft)
    private val blockTop = px(5)
    private val tickTop = blockTop + blockHeight + px(5)
    private val labelTop = tickTop + px(11)

    private val label = TextStyle(colours.secondText, 20.sp, fontFamily = plex, lineHeight = 25.sp)
    private val strong = label.copy(fontWeight = FontWeight.Medium)
    private val clock = strong.copy(color = colours.onTime, fontSize = 24.sp, lineHeight = 31.sp)

    private fun px(dp: Int) = with(scope) { dp.dp.toPx() }

    fun draw() {
        dial.blocks.forEach(::block)
        (0..DIAL_MINUTES).forEach { bar(it, px(1), px(8), colours.tick) }
        dial.quarters.forEach { bar(it.at, px(2), px(15), colours.secondText) }
        dial.prayer?.let { bar(it.at, px(2), px(15), colours.time) }
        scale.labels(dial, px(8)) { measure(it, if (it == dial.now) clock else strong).size.width.toFloat() }.forEach {
            text(it, if (it == dial.prayer) strong.copy(color = colours.time) else label)
        }
        needle()
    }

    private fun measure(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1)

    private fun bar(at: Long, width: Float, height: Float, colour: Color) =
        scope.drawRect(colour, Offset(scale.x(at) - width / 2, tickTop), Size(width, height))

    private fun text(mark: DialMark, style: TextStyle) {
        val words = measure(mark.text, style)
        scope.drawText(words, topLeft = Offset(scale.x(mark.at) - words.size.width / 2, labelTop))
    }

    private fun needle() {
        val x = scale.x(NEEDLE_AT)
        val round = CornerRadius(px(2))
        scope.drawRoundRect(colours.time, Offset(x - px(2), 0f), Size(px(4), labelTop), round)
        val words = measure(dial.now, clock)
        val plate = Size(words.size.width + px(12), words.size.height.toFloat() + px(1))
        scope.drawRoundRect(colours.time, Offset(x - plate.width / 2, labelTop), plate, CornerRadius(px(6)))
        scope.drawText(words, topLeft = Offset(x - words.size.width / 2, labelTop))
    }

    private fun block(block: DialBlock) {
        val gap = px(1)
        val left = scale.left(block) + gap
        val width = (block.minutes * scale.minute - 2 * gap).coerceAtLeast(gap)
        val fill = if (block.isNow) colours.onAir else colours.row
        scope.drawRoundRect(fill, Offset(left, blockTop), Size(width, blockHeight), CornerRadius(px(8)))
        val style = TextStyle(
            if (block.isNow) colours.text else colours.quietTitle, 24.sp, FontWeight.Normal, fontFamily = plex,
            lineHeight = 31.sp, textDirection = TextDirection.Rtl,
        )
        val lineHeight = with(scope) { 31.sp.toPx() }
        val room = scale.roomFor(block, inset = px(8))
        val lines = titleLines(block.title, room.width, (blockHeight / lineHeight).toInt().coerceAtMost(2)) {
            measure(it, style).size.width.toFloat()
        }
        val top = blockTop + (blockHeight - lines.size * lineHeight) / 2
        lines.forEachIndexed { index, line ->
            val words = measure(line, style)
            val x = if (rightToLeft) room.left + room.width - words.size.width else room.left
            scope.drawText(words, topLeft = Offset(x, top + index * lineHeight))
        }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/ui/HomeScreen.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quranradio.R

/** What the main screen can ask for. */
data class HomeActions(
    val play: () -> Unit,
    val stop: () -> Unit,
    val showPrayerTimes: () -> Unit,
    val openToday: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun HomeScreen(model: HomeModel, actions: HomeActions, picture: ImageBitmap? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val text = LocalDensity.current.fontScale
        val sizes = HomeSizes.of(maxWidth.value, maxHeight.value, text)
        // Fits without scrolling from 360 dp. With larger text in the car it scrolls instead of losing its end.
        val page = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(top = sizes.gap.dp)
        val inside = Modifier.fillMaxWidth().padding(horizontal = HomeSizes.SIDE.dp)
        if (maxWidth < 600.dp) {
            Narrow(model, actions, picture, sizes, page, inside)
        } else {
            Column(page, verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    inside.heightIn(min = HomeSizes.TOUCH.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HomeSizes.BETWEEN.dp),
                ) {
                    State(model.state, model.stateLine, model.live, Modifier.weight(1f))
                    PageButtons(actions)
                }
                Row(
                    inside.heightIn(min = sizes.body.dp),
                    horizontalArrangement = Arrangement.spacedBy(HomeSizes.COLUMN_GAP.dp),
                ) {
                    RadioButtons(model.offersPlay, model.waitsForCarPlay, actions, sizes)
                    if (picture != null && sizes.pictureWidth > 0) {
                        Picture(picture, Modifier.size(sizes.pictureWidth.dp, sizes.pictureHeight.dp))
                    }
                    Programme(model, sizes, Modifier.weight(1f).height(sizes.body.dp))
                    Prayers(model, actions, sizes, Modifier.width((HomeSizes.PRAYERS * text.coerceAtMost(1.3f)).dp))
                }
                DialPanel(model, sizes)
            }
        }
    }
}

/** One column that scrolls, for a phone. */
@Composable
private fun Narrow(
    model: HomeModel, actions: HomeActions, picture: ImageBitmap?, sizes: HomeSizes, modifier: Modifier, inside: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    State(model.state, model.stateLine, model.live, inside)
    Row(inside, horizontalArrangement = Arrangement.spacedBy(HomeSizes.BETWEEN.dp)) { PageButtons(actions) }
    LargeButton(model.offersPlay, actions, inside.height(120.dp))
    if (model.waitsForCarPlay) StayStopped(actions, inside.height(HomeSizes.TOUCH.dp))
    picture?.let { Picture(it, inside.height(180.dp)) }
    Programme(model, sizes, inside.height(sizes.body.dp))
    Prayers(model, actions, sizes.copy(dateLines = 3), inside)
    DialPanel(model, sizes)
}

@Composable
private fun RowScope.PageButtons(actions: HomeActions) {
    val texts = LocalTexts.current
    SideButton(texts[R.string.today], onClick = actions.openToday)
    SideButton(texts[R.string.settings], onClick = actions.openSettings)
}

/** The state in words. The dot only repeats it: full while live, a ring otherwise. */
@Composable
private fun State(state: String, line: String, live: Boolean, modifier: Modifier) = Row(
    modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    val dot = if (live) colours.sound else colours.secondText
    Box(
        Modifier.size(20.dp).border(4.dp, dot, CircleShape)
            .background(if (live) dot else Color.Transparent, CircleShape),
    )
    Column {
        Words(state, 32f, 41f, weight = FontWeight.Medium, shrink = true)
        Words(line, 24f, 32f, colour = colours.secondText, shrink = true)
    }
}

@Composable
private fun RadioButtons(offersPlay: Boolean, waitsForCarPlay: Boolean, actions: HomeActions, sizes: HomeSizes) {
    val between = Arrangement.spacedBy(HomeSizes.BETWEEN.dp)
    if (!waitsForCarPlay) {
        LargeButton(offersPlay, actions, Modifier.size(HomeSizes.BUTTON.dp, sizes.body.dp))
    } else if (sizes.stayUnderPlay) {
        Column(Modifier.size(HomeSizes.BUTTON.dp, sizes.body.dp), between) {
            LargeButton(offersPlay, actions, Modifier.fillMaxWidth().weight(1f))
            StayStopped(actions, Modifier.fillMaxWidth().height(HomeSizes.TOUCH.dp))
        }
    } else {
        Row(Modifier.size(HomeSizes.BUTTONS_BESIDE.dp, sizes.body.dp), between) {
            LargeButton(offersPlay, actions, Modifier.fillMaxHeight().weight(1f))
            StayStopped(actions, Modifier.fillMaxHeight().weight(1f))
        }
    }
}

@Composable
private fun LargeButton(offersPlay: Boolean, actions: HomeActions, modifier: Modifier) {
    val texts = LocalTexts.current
    val ink = if (offersPlay) colours.onSound else colours.text
    Tile(
        onClick = if (offersPlay) actions.play else actions.stop,
        colour = if (offersPlay) colours.sound else colours.stop,
        line = if (offersPlay) colours.sound else colours.stopLine,
        corner = 29.dp,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val icon = if (offersPlay) R.drawable.ic_play else R.drawable.ic_stop
            Icon(painterResource(icon), contentDescription = null, Modifier.size(56.dp), tint = ink)
            Words(if (offersPlay) texts.play else texts.stop, 32f, 40f, colour = ink, weight = FontWeight.Medium)
        }
    }
}

@Composable
private fun StayStopped(actions: HomeActions, modifier: Modifier) =
    SideButton(LocalTexts.current[R.string.stay_stopped], modifier, side = 6.dp, onClick = actions.stop)

@Composable
private fun Picture(picture: ImageBitmap, modifier: Modifier) = Image(
    picture, contentDescription = null, contentScale = ContentScale.Crop,
    modifier = modifier.clip(RoundedCornerShape(19.dp)).testTag("picture"),
)

/** The description takes only the lines that are left. */
@Composable
private fun Programme(model: HomeModel, sizes: HomeSizes, modifier: Modifier) {
    val texts = LocalTexts.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(sizes.textGap.dp)) {
        if (model.programmeTitle == null) {
            Words(texts.appName, 32f, HomeSizes.TITLE_LINE, weight = FontWeight.Medium, maxLines = 2)
            model.programmeNote?.let { Words(it, 24f, 32f, colour = colours.secondText, maxLines = 3) }
            return@Column
        }
        Words(texts[R.string.scheduled_now], 24f, HomeSizes.LINE, colour = colours.secondText)
        ArabicText(
            model.programmeTitle, 32f, HomeSizes.TITLE_LINE, Modifier.fillMaxWidth(),
            weight = FontWeight.Medium, maxLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Words(
                model.programmeRange.orEmpty(), 24f, HomeSizes.LINE,
                Modifier.weight(1f, fill = false).alignByBaseline(), shrink = true,
            )
            Words(model.programmeLeft.orEmpty(), 24f, HomeSizes.LINE, Modifier.alignByBaseline(), colours.time)
        }
        BoxWithConstraints(Modifier.weight(1f).padding(top = 5.dp)) {
            val lines = with(LocalDensity.current) { (maxHeight / HomeSizes.DESCRIPTION_LINE.sp.toDp()).toInt() }
            if (lines == 0) return@BoxWithConstraints
            if (model.adhanNote != null) {
                Words(model.adhanNote, 24f, 32f, colour = colours.secondText, maxLines = lines)
            } else if (model.programmeDescription != null) {
                ArabicText(
                    model.programmeDescription, 24f, HomeSizes.DESCRIPTION_LINE, Modifier.fillMaxWidth(),
                    colours.secondText, maxLines = lines,
                )
            }
        }
    }
}

@Composable
private fun Prayers(model: HomeModel, actions: HomeActions, sizes: HomeSizes, modifier: Modifier) {
    val texts = LocalTexts.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(sizes.textGap.dp)) {
        if (model.prayerPanel != PrayerPanel.HIDDEN) {
            Words(texts[R.string.next_prayer], 24f, HomeSizes.LINE, colour = colours.secondText)
        }
        model.nextPrayer?.let {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Words(
                    it.label, 32f, HomeSizes.TITLE_LINE, Modifier.weight(1f).alignByBaseline(),
                    weight = FontWeight.Medium, shrink = true,
                )
                Words(it.value, 32f, HomeSizes.TITLE_LINE, Modifier.alignByBaseline(), weight = FontWeight.Medium)
            }
        }
        model.nextPrayerIn?.let { Words(it, 24f, HomeSizes.LINE, colour = colours.time, shrink = true) }
        when (model.prayerPanel) {
            PrayerPanel.SEARCHING -> Words(texts[R.string.finding_position], 24f, HomeSizes.LINE, maxLines = 2)
            PrayerPanel.NOT_AVAILABLE -> Words(texts[R.string.position_not_available], 24f, HomeSizes.LINE)
            else -> Unit
        }
        if (model.prayerPanel == PrayerPanel.ASK || model.prayerPanel == PrayerPanel.NOT_AVAILABLE) {
            SideButton(
                texts[R.string.show_prayer_times], Modifier.fillMaxWidth(), side = 6.dp, onClick = actions.showPrayerTimes,
            )
        }
        // The car shows its own date somewhere, so the Hijri date stays longer.
        if (sizes.dateLines > 1) model.date?.let { Date(it, 1) }
        if (sizes.dateLines > 0) model.hijri?.let { Date(it, sizes.dateLines.coerceAtMost(2)) }
    }
}

@Composable
private fun Date(text: String, lines: Int) =
    Words(text, 24f, HomeSizes.LINE, colour = colours.secondText, maxLines = lines, shrink = lines == 1)

/** The dial, and under it the next programme and where the schedule comes from. */
@Composable
private fun DialPanel(model: HomeModel, sizes: HomeSizes) = Column {
    model.dial?.let { DialView(it, sizes, model.dialDescription) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = HomeSizes.SIDE.dp, vertical = sizes.underDial.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val next = model.next
        if (next == null) {
            Words("", 24f, HomeSizes.LINE, Modifier.weight(1f))
        } else {
            Words(LocalTexts.current[R.string.next], 24f, HomeSizes.LINE, colour = colours.secondText)
            Words(next.label, 24f, HomeSizes.LINE)
            ArabicText(next.value, 24f, HomeSizes.LINE, Modifier.weight(1f))
        }
        model.sourceNote?.let { Words(it, 20f, HomeSizes.LINE, colour = colours.sourceText) }
    }
}
```

- [ ] **Step 6: Run them to see them pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.PaletteTest" --tests "app.quranradio.ui.HomeSizesTest" --tests "app.quranradio.ui.HomeScreenTest" --tests "app.quranradio.ui.RedrawTest"
```

Expected: `BUILD SUCCESSFUL`, 23 tests passed.

- [ ] **Step 7: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/ui/ScreenFixtures.kt \
  app/src/test/kotlin/app/quranradio/ui/PaletteTest.kt \
  app/src/test/kotlin/app/quranradio/ui/HomeSizesTest.kt \
  app/src/test/kotlin/app/quranradio/ui/HomeScreenTest.kt \
  app/src/test/kotlin/app/quranradio/ui/RedrawTest.kt \
  app/src/main/res/drawable/ic_back.xml \
  app/src/main/kotlin/app/quranradio/ui/Palette.kt \
  app/src/main/kotlin/app/quranradio/ui/HomeSizes.kt \
  app/src/main/kotlin/app/quranradio/ui/Parts.kt \
  app/src/main/kotlin/app/quranradio/ui/DialView.kt \
  app/src/main/kotlin/app/quranradio/ui/HomeScreen.kt \
  app/src/main/res/font/plex_arabic_regular.ttf \
  app/src/main/res/font/plex_arabic_medium.ttf \
  app/src/main/assets/licences/ibm-plex-ofl.txt
git commit -m "Add the main screen"
```

### Task 30: Programme list, settings and About

The settings are two columns of rows, and one column below 600 dp in width.
What needs more words, such as the notification access, opens under its row, one at a time.
"About" has one large card with the version, which later also carries the update, then the event log, and the sources with every licence.
The view models hold the facts and work only while a page collects them.
The words are added on the page, because they need the car's language.

**Files:**

- Create: `app/src/main/assets/licences/adhan2-mit.txt`
- Create: `NOTICE`
- Create: `app/src/main/kotlin/app/quranradio/ui/ViewModels.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/TodayScreen.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/SettingsScreen.kt`
- Create: `app/src/main/kotlin/app/quranradio/ui/AboutScreen.kt`
- Create: `app/src/main/assets/licences/gpl-3.0.txt`
- Create: `app/src/main/assets/licences/apache-2.0.txt`
- Create: `app/src/main/assets/licences/protobuf-bsd.txt`
- Create: `app/src/test/screens/*.png`, 28 pictures
- Test: `app/src/test/kotlin/app/quranradio/ui/TodayAndSettingsTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/AboutTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/ScreenshotTest.kt`

**Interfaces:**

- Consumes: `TodayModel` (Task 28), the parts from Task 29, `Settings` (20), `EventLog` (4), `DetailsReader.watch` (22).
- Produces:

```kotlin
@Composable fun TodayScreen(model: TodayModel, back: () -> Unit)
class MainViewModel; class HomeViewModel; class TodayViewModel; class SettingsViewModel; class AboutViewModel   // uiState: StateFlow<...?>, null until known
data class SettingsState(val values: SettingsValues, val methodInUse: PrayerMethod, val accessGranted: Boolean, val updateAvailable: Boolean)
data class SettingsActions(
    val update: ((SettingsValues) -> SettingsValues) -> Unit,
    val openAccessPage: () -> Unit,
    val openAbout: () -> Unit,
    val back: () -> Unit,
)
const val ACCESS_COMMAND: String
@Composable fun SettingsScreen(model: SettingsState, actions: SettingsActions)
enum class UpdateTap { CHECK, DOWNLOAD, CANCEL, INSTALL }
data class UpdateCard(
    val title: String,
    val line: String?,
    val notes: String?,
    val progress: Float?,          // 0 to 1 while it downloads
    val tap: UpdateTap?,           // no button without it
    val strong: Boolean,           // the button that moves the update on
    val showHelp: Boolean,         // how to allow installing
)
data class AboutActions(
    val tapUpdate: (UpdateTap) -> Unit,
    val openInstallPage: () -> Unit,
    val readLog: suspend () -> String,
    val clearLog: () -> Unit,
    val sourceAddress: String,     // empty while no repository is set
    val readLicence: suspend (Licence) -> String,
    val back: () -> Unit,
)
@Composable fun AboutScreen(version: String, card: UpdateCard, lastPosition: Instant?, actions: AboutActions)
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/ui/TodayAndSettingsTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.settings.SettingsValues
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE) // real font sizes
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w880dp-h360dp-land")
class TodayAndSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()

    private fun show(language: AppLanguage = AppLanguage.ENGLISH, screen: @Composable () -> Unit) {
        val texts = RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh"))
        compose.setContent { RadioTheme(texts, Palette(testContext()), screen) }
    }

    private fun button(text: String) = compose.onNode(hasClickAction() and hasText(text))
    private fun back() = compose.onNode(hasClickAction() and hasContentDescription("Back"))

    @Test fun theListOpensAtNowAndARowOpensItsDescription() {
        show { TodayScreen(fullToday, back = { done += "back" }) }
        compose.onNodeWithText("Now").assertIsDisplayed()
        compose.onNodeWithText("From the broadcaster's schedule").assertIsDisplayed()
        listOf("Fajr", "06:35", "Isha").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("وصف 20").assertDoesNotExist()
        button("برنامج 20").assertHeightIsAtLeast(76.dp).performClick()
        compose.onNodeWithText("وصف 20").assertIsDisplayed()
        back().assertHeightIsAtLeast(76.dp).performClick()
        assertEquals(listOf("back"), done)
    }

    private var values = SettingsValues()

    private fun settings(granted: Boolean, update: Boolean = false) = show {
        SettingsScreen(
            SettingsState(values, PrayerMethod.UMM_AL_QURA, granted, updateAvailable = update),
            SettingsActions(
                update = { values = it(values) }, openAccessPage = { done += "access" },
                openAbout = { done += "about" }, back = { done += "back" },
            ),
        )
    }

    @Test fun settingsChangeTheirValues() {
        settings(granted = false)
        button("Start with the car").performScrollTo().performClick()
        assertEquals(SettingsValues(startWithCar = false), values)
        button("Resume after CarPlay music").performScrollTo().performClick()
        assertEquals(SettingsValues(startWithCar = false, resumeAfterCarPlay = false), values)
    }

    @Test fun choicesOpenUnderTheirRow() {
        settings(granted = false)
        button("Language").performScrollTo().performClick()
        button("العربية").performScrollTo().assertHeightIsAtLeast(76.dp).performClick()
        assertEquals(AppLanguage.ARABIC, values.language)
        button("Appearance").performScrollTo().performClick()
        button("Dark").performScrollTo().performClick()
        assertEquals(Appearance.DARK, values.appearance)
        button("Prayer time method").performScrollTo().performClick()
        button("Automatic · Umm al-Qura").performScrollTo().assertIsDisplayed()
        button("Egyptian").performScrollTo().performClick()
        assertEquals(PrayerMethod.EGYPTIAN, values.prayerMethod)
    }

    @Test fun missingAccessIsExplained() {
        settings(granted = false)
        compose.onNodeWithText(ACCESS_COMMAND).assertDoesNotExist()
        button("Notification access").performScrollTo().performClick()
        compose.onNodeWithText(ACCESS_COMMAND).performScrollTo().assertIsDisplayed()
        button("Open the car's settings").performScrollTo().performClick()
        assertEquals(listOf("access"), done)
    }

    @Test fun anUpdateIsNamedInTheAboutRowOnly() {
        settings(granted = true, update = true)
        button("About").performScrollTo().performClick()
        compose.onNode(hasText("About") and hasText("Update available")).assertIsDisplayed()
        assertEquals(listOf("about"), done)
    }

    @Test fun grantedAccessNeedsNoHelp() {
        settings(granted = true)
        button("Notification access").performScrollTo().performClick()
        compose.onNodeWithText("Lets the radio see", substring = true).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText(ACCESS_COMMAND).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    private fun rowOf(text: String) = button(text).performScrollTo().assertHeightIsAtLeast(76.dp).getUnclippedBoundsInRoot()

    @Test fun theRowsStandInTwoColumns() {
        settings(granted = true)
        assertEquals(rowOf("Start with the car").top, rowOf("Resume after CarPlay music").top)
    }

    @Test @Config(qualifiers = "w400dp-h800dp-port") fun aNarrowWindowHasOneColumn() {
        settings(granted = true)
        assertTrue(rowOf("Start with the car").bottom <= rowOf("Resume after CarPlay music").top)
        compose.onNodeWithText("Version, event log").performScrollTo().assertIsDisplayed()
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ui/AboutTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1200dp-h480dp-land")
class AboutTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()
    private val texts = RadioTexts.of(testContext(), AppLanguage.ENGLISH, ZoneId.of("Asia/Riyadh"))
    private val version = UpdateCard("Version 1.1", null, null, null, tap = null, strong = false, showHelp = false)
    private var card by mutableStateOf(version)

    private fun show() = compose.setContent {
        RadioTheme(texts, Palette(testContext())) {
            AboutScreen(
                "1.1", card, lastPosition = null,
                AboutActions(
                    tapUpdate = { done += it.name }, openInstallPage = { done += "page" },
                    readLog = { "first\nsecond" }, clearLog = { done += "clear" },
                    sourceAddress = "https://example.invalid/source", readLicence = { "text of ${it.label}" },
                    back = { done += "back" },
                ),
            )
        }
    }

    private fun button(text: String) = compose.onNode(hasClickAction() and hasText(text))

    @Test fun oneButtonDoesWhatItSays() {
        show()
        mapOf(
            UpdateTap.CHECK to "Check now", UpdateTap.DOWNLOAD to "Download", UpdateTap.CANCEL to "Cancel",
            UpdateTap.INSTALL to "Install",
        ).forEach { (tap, word) ->
            card = version.copy(line = "A line", tap = tap)
            compose.onNodeWithText("A line").assertIsDisplayed()
            button(word).assertHeightIsAtLeast(76.dp).performClick()
        }
        assertEquals(listOf("CHECK", "DOWNLOAD", "CANCEL", "INSTALL"), done)
    }

    @Test fun withoutAButtonOnlyTheVersionIsShown() {
        show()
        compose.onNodeWithText("Version 1.1").assertIsDisplayed()
        listOf("Check now", "Download", "Cancel", "Install").forEach { button(it).assertDoesNotExist() }
    }

    @Test fun aCarThatBlocksInstallingGetsTheCommand() {
        card = version.copy(showHelp = true)
        show()
        compose.onNodeWithText(INSTALL_COMMAND).performScrollTo().assertIsDisplayed()
        button("Open the car's settings").performScrollTo().performClick()
        assertEquals(listOf("page"), done)
        card = version
        compose.onNodeWithText(INSTALL_COMMAND).assertDoesNotExist()
    }

    @Test fun theLogAndTheLicencesOpen() {
        show()
        button("Event log").performClick()
        compose.onNode(hasClickAction() and hasText("Clear")).performScrollTo().assertIsDisplayed()
        button("Event log").performScrollTo().performClick()
        button("Sources and licences").performScrollTo().performClick()
        compose.onNodeWithText("no warranty", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Source code: https://example.invalid/source").performScrollTo().assertIsDisplayed()
        button("GPL-3.0").performScrollTo().performClick()
        compose.onNodeWithText("text of GPL-3.0").performScrollTo().assertIsDisplayed()
        assertTrue(done.isEmpty())
    }

    @Test fun everyLicenceIsInsideTheApp() {
        fun text(licence: Licence) =
            testContext().assets.open("licences/${licence.file}").bufferedReader().use { it.readText() }
        assertTrue("GNU GENERAL PUBLIC LICENSE" in text(Licence.GPL) && "END OF TERMS AND CONDITIONS" in text(Licence.GPL))
        assertTrue("Apache License" in text(Licence.APACHE))
        assertTrue("Batoul Apps" in text(Licence.MIT))
        assertTrue("Google Inc." in text(Licence.BSD))
        assertTrue("SIL OPEN FONT LICENSE" in text(Licence.OFL))
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ui/ScreenshotTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.quranradio.R
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.SettingsValues
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of every screen, in both languages, by day and by night. The programme picture is drawn here. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1200dp-h480dp-land-hdpi")
class ScreenshotTest(private val language: AppLanguage, private val night: Boolean) {
    @get:Rule val compose = createComposeRule()
    private val arabic = language == AppLanguage.ARABIC
    private val texts by lazy { RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh")) }

    private val picture = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).also {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas = Canvas(it)
        canvas.drawColor(0xFF2E6E8E.toInt())
        paint.color = 0xFFE8D9A8.toInt()
        canvas.drawCircle(240f, 150f, 90f, paint)
    }.asImageBitmap()

    private val home by lazy {
        if (!arabic) fullHome else fullHome.copy(
            state = "مباشر", stateLine = "البث الرسمي · 42 دقيقة · نحو 111 م.ب", programmeLeft = "باقي 17 دقيقة",
            date = "الخميس 24 ديسمبر", hijri = "15 رجب 1448", nextPrayer = Labelled("العصر", "14:51"),
            nextPrayerIn = "بعد 31 دقيقة", sourceNote = "من جدول برامج الإذاعة",
            dial = fullHome.dial!!.copy(prayer = DialMark(51, "العصر")),
        )
    }

    private fun take(name: String, screen: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")
        compose.setContent {
            RadioTheme(texts, Palette(testContext())) { Box(Modifier.fillMaxSize().background(colours.ground)) { screen() } }
        }
        val file = "${name}_${if (arabic) "ar" else "en"}_${if (night) "night" else "day"}.png"
        compose.onRoot().captureRoboImage("src/test/screens/$file")
    }

    private val actions = HomeActions({}, {}, {}, {}, {})

    @Test fun playing() = take("main_playing") { HomeScreen(home, actions, picture) }

    @Test fun waitingForCarPlayMusic() = take("main_waiting") {
        HomeScreen(
            home.copy(
                state = texts[R.string.state_yielded], stateLine = texts[R.string.comes_back],
                live = false, offersPlay = true, waitsForCarPlay = true,
            ),
            actions, picture,
        )
    }

    @Test fun withoutDetails() = take("main_no_details") {
        HomeScreen(
            home.copy(
                programmeTitle = null, programmeNote = texts[R.string.schedule_not_available],
                pictureUrl = null, next = null, sourceNote = null, prayerPanel = PrayerPanel.ASK, nextPrayer = null,
                nextPrayerIn = null, dial = home.dial!!.copy(blocks = emptyList(), prayer = null),
            ),
            actions,
        )
    }

    @Test @Config(qualifiers = "w880dp-h360dp-land-hdpi") fun onALowScreen() =
        take("main_low") { HomeScreen(home, actions, picture) }

    @Test fun programmeList() = take("today") {
        val names = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")
        val prayers = fullToday.prayers.mapIndexed { i, it -> if (arabic) it.copy(name = names[i]) else it }
        TodayScreen(fullToday.copy(prayers = prayers)) {}
    }

    @Test fun settings() = take("settings") {
        SettingsScreen(
            SettingsState(SettingsValues(), PrayerMethod.UMM_AL_QURA, accessGranted = true, updateAvailable = true),
            SettingsActions({}, {}, {}, {}),
        )
    }

    @Test fun about() = take("about") {
        val card = if (arabic) {
            UpdateCard(
                texts.format(R.string.update_ready, "1.2"), texts[R.string.install_when_parked], null, null,
                UpdateTap.INSTALL, strong = true, showHelp = false,
            )
        } else {
            UpdateCard(
                texts.format(R.string.downloading, "1.2"), texts.progress(3_700_000, 6_100_000), null, 0.6f,
                UpdateTap.CANCEL, strong = false, showHelp = false,
            )
        }
        AboutScreen("1.1", card, null, AboutActions({}, {}, { "" }, {}, "", { "" }, {}))
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, night {1}")
        fun cases() = listOf(AppLanguage.ENGLISH, AppLanguage.ARABIC).flatMap { listOf(arrayOf<Any>(it, true), arrayOf<Any>(it, false)) }
    }
}
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.TodayAndSettingsTest" --tests "app.quranradio.ui.AboutTest" --tests "app.quranradio.ui.ScreenshotTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'TodayScreen'` among the errors.

- [ ] **Step 3: Get the licence texts**

They are shown without internet.
Apache 2.0 covers AndroidX, Media3, Kotlin and its libraries, Okio, Guava and JSpecify, and the BSD licence covers Protocol Buffers inside DataStore.

```shell
cd app/src/main/assets/licences
cp ../../../../../LICENSE gpl-3.0.txt
curl --fail --silent --show-error --max-time 60 -o apache-2.0.txt https://www.apache.org/licenses/LICENSE-2.0.txt
curl --fail --silent --show-error --max-time 60 -o protobuf-bsd.txt https://raw.githubusercontent.com/protocolbuffers/protobuf/v28.2/LICENSE
shasum -a 256 -c - <<'SUMS'
3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986  gpl-3.0.txt
cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30  apache-2.0.txt
6e5e117324afd944dcf67f36cf329843bc1a92229a8cd9bb573d7a83130fea7d  protobuf-bsd.txt
SUMS
cd -
```

Expected: Three lines that end with `OK`.

Create `app/src/main/assets/licences/adhan2-mit.txt`:

```text
The MIT License (MIT). Copyright (c) 2016 Batoul Apps.
Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:
The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
```

Create `NOTICE`:

```text
Quran Radio
Copyright (C) 2026 the authors of Quran Radio
SPDX-License-Identifier: GPL-3.0-only

The app contains the following works. Their licence texts are in app/src/main/assets/licences.

IBM Plex Sans Arabic, SIL Open Font License 1.1
  Copyright 2017 IBM Corp. with Reserved Font Name "Plex". Unchanged files.
  https://github.com/IBM/plex

AndroidX, Jetpack Compose and Media3, Apache License 2.0
  https://github.com/androidx/androidx and https://github.com/androidx/media

Kotlin, kotlinx.coroutines, kotlinx-datetime and atomicfu, Apache License 2.0
  https://github.com/JetBrains/kotlin and https://github.com/Kotlin

Okio, Apache License 2.0
  https://github.com/square/okio

Guava, Apache License 2.0
  https://github.com/google/guava

JSpecify, Apache License 2.0
  https://github.com/jspecify/jspecify

adhan2, MIT License
  Copyright (c) 2016 Batoul Apps
  https://github.com/batoulapps/adhan-kotlin

Protocol Buffers, inside AndroidX DataStore, BSD 3-Clause License
  https://github.com/protocolbuffers/protobuf
```

- [ ] **Step 4: Write the view models**

Create `app/src/main/kotlin/app/quranradio/ui/ViewModels.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.quranradio.details.Details
import app.quranradio.log.EventLog
import app.quranradio.prayer.Position
import app.quranradio.prayer.PrayerMethod
import app.quranradio.radio.RadioState
import app.quranradio.settings.Settings
import app.quranradio.settings.SettingsValues
import app.quranradio.usage.Usage
import java.io.InputStream
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** Works only while a screen collects it, and 5 s longer, so that a short look elsewhere starts nothing again. */
private fun <T> Flow<T>.asUiState(owner: ViewModel): StateFlow<T?> =
    stateIn(owner.viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

/** What the whole window needs: the language and the appearance. Null until the saved values are known. */
data class MainState(val settings: SettingsValues, val clockChanges: Int)

class MainViewModel(
    load: suspend () -> Unit,
    settings: StateFlow<SettingsValues>,
    clockChanges: StateFlow<Int>,
) : ViewModel() {
    val uiState: StateFlow<MainState?> = combine(settings, clockChanges, ::MainState).onStart { load() }.asUiState(this)
}

/** The facts of the main screen. The words are added on the screen, because they need the car's language. */
class HomeViewModel(
    details: Flow<Details>,
    radio: StateFlow<RadioState>,
    usage: StateFlow<Usage>,
    searching: StateFlow<Boolean>,
    private val positionAllowed: () -> Boolean,
    private val loadPicture: suspend (address: String, width: Int, height: Int) -> Bitmap?,
    val play: () -> Unit,
    val stop: () -> Unit,
) : ViewModel() {
    private val asked = MutableStateFlow(false)

    val uiState: StateFlow<HomeState?> = combine(details, radio, usage, searching, asked) { now, state, use, looking, was ->
        HomeState(state, now, use, PositionSearch(positionAllowed(), looking, was))
    }.asUiState(this)

    fun askedForPosition() {
        asked.value = true
    }

    /** In pixels. Null for any failure. */
    suspend fun picture(address: String, width: Int, height: Int): Bitmap? = loadPicture(address, width, height)
}

class TodayViewModel(details: Flow<Details>) : ViewModel() {
    val uiState: StateFlow<Details?> = details.asUiState(this)
}

data class SettingsState(
    val values: SettingsValues,
    val methodInUse: PrayerMethod,     // never AUTOMATIC
    val accessGranted: Boolean,
    val updateAvailable: Boolean,
)

class SettingsViewModel(
    details: Flow<Details>,
    private val settings: Settings,
    updateAvailable: Flow<Boolean>,
    private val accessIsGranted: () -> Boolean,
    private val log: EventLog,
) : ViewModel() {
    private val access = MutableStateFlow(accessIsGranted())

    val uiState: StateFlow<SettingsState?> = combine(details, settings.values, access, updateAvailable) { now, values, on, update ->
        SettingsState(values, now.prayerMethod, on, update)
    }.asUiState(this)

    /** The driver may come back from the car's own page for notification access. */
    fun lookAtAccess() {
        access.value = accessIsGranted()
    }

    fun update(change: (SettingsValues) -> SettingsValues) = settings.update(change)

    fun noAccessPage() = log.add("This car has no page for notification access")
}

class AboutViewModel(
    val position: StateFlow<Position?>,
    private val log: EventLog,
    private val openLicence: (file: String) -> InputStream,
) : ViewModel() {
    fun noInstallPage() = log.add("This car has no page for installing from an app")

    suspend fun readLog(): String = log.read()

    fun clearLog() = log.clear()

    suspend fun readLicence(licence: Licence): String =
        withContext(Dispatchers.IO) { openLicence(licence.file).bufferedReader().use { it.readText() } }
}
```

- [ ] **Step 5: Write the three screens**

Create `app/src/main/kotlin/app/quranradio/ui/TodayScreen.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.quranradio.R

/** The six prayer times and the list of the current Cairo list day. A tap opens the description in the same row. */
@Composable
fun TodayScreen(model: TodayModel, back: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val texts = LocalTexts.current
    val wide = maxWidth >= 1_000.dp
    var open by remember { mutableStateOf<Int?>(null) }
    val nowRow = model.rows.indexOfFirst { it.isNow }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = nowRow)
    Column(
        Modifier.fillMaxSize().padding(start = 29.dp, top = 13.dp, end = 29.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val title = @Composable {
            PageHeader(texts[R.string.today], texts[R.string.from_schedule], small = true, back)
        }
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { title() }
                Prayers(model.prayers)
            }
        } else {
            title()
            Prayers(model.prayers)
        }
        model.note?.let { Words(it, 24f, 32f, maxLines = 3) }
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            itemsIndexed(model.rows) { index, row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (row.isNow) colours.onAir else colours.row)
                        .clickable { open = if (open == index) null else index }
                        .heightIn(min = 76.dp)
                        .padding(horizontal = 21.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(27.dp),
                ) {
                    Words(
                        row.time, 24f, 33f, Modifier.widthIn(min = 73.dp),
                        colour = if (row.isNow) colours.time else colours.secondText,
                    )
                    Column(Modifier.weight(1f)) {
                        ArabicText(
                            row.title, 32f, 44f, Modifier.fillMaxWidth(), weight = FontWeight.Medium, maxLines = 2,
                        )
                        if (open == index) {
                            row.description?.let {
                                ArabicText(it, 24f, 37f, Modifier.fillMaxWidth(), colours.quietTitle, maxLines = 20)
                            }
                        }
                    }
                    if (row.isNow) {
                        Words(
                            texts[R.string.now], 24f, 33f,
                            Modifier.background(colours.time, RoundedCornerShape(8.dp)).padding(13.dp, 3.dp),
                            colour = colours.onTime, weight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/** The six times. The next prayer has the colour of time. */
@Composable
private fun Prayers(prayers: List<PrayerTime>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
    prayers.forEach {
        val colour = if (it.isNext) colours.time else colours.secondText
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Words(it.name, 20f, 28f, colour = colour)
            Words(it.time, 24f, 31f, colour = colour)
        }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/ui/SettingsScreen.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.quranradio.R
import app.quranradio.prayer.PrayerMethod
import app.quranradio.settings.AppLanguage
import app.quranradio.settings.Appearance
import app.quranradio.settings.SettingsValues

const val ACCESS_COMMAND =
    "cmd notification allow_listener app.quranradio/app.quranradio.audio.SessionAccessService"

data class SettingsActions(
    val update: ((SettingsValues) -> SettingsValues) -> Unit,
    val openAccessPage: () -> Unit,
    val openAbout: () -> Unit,
    val back: () -> Unit,
)

/** What opens under a row. */
private enum class Panel { ACCESS, LANGUAGE, APPEARANCE, METHOD }

private class Item(
    val title: String,
    val value: String = "",
    val panel: Panel? = null,
    val switch: Switch? = null,
    val open: (() -> Unit)? = null,    // another page
)

private class Switch(val on: Boolean, val change: (Boolean) -> Unit)

@Composable
fun SettingsScreen(model: SettingsState, actions: SettingsActions) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val texts = LocalTexts.current
    var open by remember { mutableStateOf<Panel?>(null) }
    val columns = if (maxWidth < 600.dp) 1 else 2
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 29.dp, vertical = 16.dp),
        // Google asks for 23 dp between two targets. Four rows fit on the car only with 16.
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(texts[R.string.settings], texts.appName, small = false, actions.back)
        items(model, actions).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(23.dp)) {
                row.forEach { item ->
                    Line(item, Modifier.weight(1f)) {
                        item.open?.invoke() ?: run { open = if (open == item.panel) null else item.panel }
                    }
                }
            }
            row.firstOrNull { it.panel != null && it.panel == open }?.let { Opened(it.panel!!, model, actions) }
        }
    }
}

@Composable
private fun items(model: SettingsState, actions: SettingsActions): List<Item> {
    val texts = LocalTexts.current
    val values = model.values
    fun switch(on: Boolean, change: (SettingsValues, Boolean) -> SettingsValues) =
        Switch(on) { new -> actions.update { change(it, new) } }
    return listOf(
        Item(texts[R.string.start_with_car], switch = switch(values.startWithCar) { it, on -> it.copy(startWithCar = on) }),
        Item(
            texts[R.string.resume_after_carplay],
            switch = switch(values.resumeAfterCarPlay) { it, on -> it.copy(resumeAfterCarPlay = on) },
        ),
        Item(texts[R.string.steady_volume], switch = switch(values.steadyVolume) { it, on -> it.copy(steadyVolume = on) }),
        Item(
            texts[R.string.notification_access],
            texts[if (model.accessGranted) R.string.on else R.string.off],
            Panel.ACCESS,
        ),
        Item(texts[R.string.language], languages().getValue(values.language), Panel.LANGUAGE),
        Item(texts[R.string.appearance], appearances().getValue(values.appearance), Panel.APPEARANCE),
        Item(texts[R.string.prayer_method], texts.method(values.prayerMethod), Panel.METHOD),
        Item(
            texts[R.string.about],
            texts[if (model.updateAvailable) R.string.update_available else R.string.about_value],
            open = actions.openAbout,
        ),
    )
}

@Composable
private fun languages() = mapOf(
    AppLanguage.SAME_AS_CAR to LocalTexts.current[R.string.same_as_car],
    AppLanguage.ARABIC to "العربية",
    AppLanguage.ENGLISH to "English",
)

@Composable
private fun appearances() = LocalTexts.current.let { texts ->
    mapOf(
        Appearance.SAME_AS_CAR to texts[R.string.looks_as_car],
        Appearance.LIGHT to texts[R.string.light],
        Appearance.DARK to texts[R.string.dark],
    )
}

@Composable
private fun Line(item: Item, modifier: Modifier, tap: () -> Unit) {
    val texts = LocalTexts.current
    val switch = item.switch
    val touch = if (switch != null) {
        Modifier.toggleable(value = switch.on, role = Role.Switch, onValueChange = switch.change)
    } else {
        Modifier.clickable(role = Role.Button, onClick = tap)
    }
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(colours.row).then(touch)
            .heightIn(min = 76.dp).padding(horizontal = 21.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Words(item.title, 24f, 32f, Modifier.weight(1f), maxLines = 2)
        if (switch == null) {
            Words(item.value, 24f, 32f, colour = colours.secondText)
        } else {
            val words = texts[if (switch.on) R.string.on else R.string.off]
            Words(words, 24f, 32f, colour = if (switch.on) colours.sound else colours.secondText)
            Knob(switch.on)
        }
    }
}

@Composable
private fun Knob(on: Boolean) = Box(
    Modifier.size(61.dp, 35.dp).background(if (on) colours.sound else colours.switchOff, CircleShape).padding(4.dp),
    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
) { Box(Modifier.size(27.dp).background(if (on) colours.onSound else colours.secondText, CircleShape)) }

@Composable
private fun Opened(panel: Panel, model: SettingsState, actions: SettingsActions) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 21.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val texts = LocalTexts.current
    when (panel) {
        Panel.ACCESS -> Access(model.accessGranted, actions.openAccessPage)
        Panel.LANGUAGE -> Choice(languages(), model.values.language) { language ->
            actions.update { it.copy(language = language) }
        }
        Panel.APPEARANCE -> Choice(appearances(), model.values.appearance) { appearance ->
            actions.update { it.copy(appearance = appearance) }
        }
        Panel.METHOD -> {
            val methods = PrayerMethod.entries.associateWith { method ->
                if (method != PrayerMethod.AUTOMATIC) texts.method(method)
                else "${texts.method(method)} · ${texts.method(model.methodInUse)}"
            }
            Choice(methods, model.values.prayerMethod) { method -> actions.update { it.copy(prayerMethod = method) } }
        }
    }
}

/** The chosen one is light green and marked for screen readers. */
@Composable
private fun <T> Choice(options: Map<T, String>, chosen: T, choose: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(23.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        options.forEach { (value, name) ->
            val on = value == chosen
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) colours.sound else colours.smallButton)
                    .selectable(selected = on, role = Role.RadioButton) { choose(value) }
                    .heightIn(min = 76.dp).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Words(name, 24f, 32f, colour = if (on) colours.onSound else colours.text) }
        }
    }

@Composable
internal fun Note(text: String) = Words(text, 20f, 28f, colour = colours.secondText, maxLines = 60)

@Composable
private fun Access(granted: Boolean, openPage: () -> Unit) {
    val texts = LocalTexts.current
    Note(texts[R.string.access_why])
    if (granted) return
    Note(texts[R.string.access_without])
    SideButton(texts[R.string.open_car_settings], onClick = openPage)
    Note(texts[R.string.access_command])
    Machine(ACCESS_COMMAND)
}
```

Create `app/src/main/kotlin/app/quranradio/ui/AboutScreen.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quranradio.R
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

const val INSTALL_COMMAND = "appops set app.quranradio REQUEST_INSTALL_PACKAGES allow"

data class AboutActions(
    val tapUpdate: (UpdateTap) -> Unit,
    val openInstallPage: () -> Unit,
    val readLog: suspend () -> String,
    val clearLog: () -> Unit,
    val sourceAddress: String,         // empty while no repository is set
    val readLicence: suspend (Licence) -> String,
    val back: () -> Unit,
)

/** What the one button of the card does. */
enum class UpdateTap { CHECK, DOWNLOAD, CANCEL, INSTALL }

/** The large card. Without updates it shows only the version. */
@Immutable
data class UpdateCard(
    val title: String,
    val line: String?,
    val notes: String?,
    val progress: Float?,          // 0 to 1 while it downloads
    val tap: UpdateTap?,           // no button without it
    val strong: Boolean,           // the button that moves the update on
    val showHelp: Boolean,         // how to allow installing
)

private enum class AboutPanel { LOG, SOURCES }

@Composable
fun AboutScreen(version: String, card: UpdateCard, lastPosition: Instant?, actions: AboutActions) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val texts = LocalTexts.current
        var open by remember { mutableStateOf<AboutPanel?>(null) }
        val wide = maxWidth >= 600.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 29.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(19.dp),
        ) {
            PageHeader(texts[R.string.about], "${texts.appName} $version", small = false, actions.back)
            Update(card, wide, actions)
            if (card.showHelp) InstallHelp(actions.openInstallPage)
            val rows = listOf(
                AboutPanel.LOG to texts[R.string.event_log],
                AboutPanel.SOURCES to texts[R.string.sources_and_licences],
            )
            rows.chunked(if (wide) 2 else 1).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(23.dp)) {
                    line.forEach { (panel, name) ->
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(colours.row)
                                .clickable(role = Role.Button) { open = if (open == panel) null else panel }
                                .heightIn(min = 76.dp).padding(horizontal = 21.dp),
                            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                        ) {
                            Words(name, 24f, 32f, Modifier.weight(1f), maxLines = 2)
                            Words(texts[R.string.show], 24f, 32f, colour = colours.secondText)
                        }
                    }
                }
                when (open.takeIf { panel -> line.any { it.first == panel } }) {
                    AboutPanel.LOG -> Log(actions)
                    AboutPanel.SOURCES -> Sources(lastPosition, actions)
                    null -> Unit
                }
            }
            Note(texts[R.string.hijri_note])
        }
    }

/** One card and one button, whatever the update is doing. The button is not green: green means sound. */
@Composable
private fun Update(card: UpdateCard, wide: Boolean, actions: AboutActions) {
    val words = @Composable { modifier: Modifier ->
        Column(modifier) {
            Words(card.title, 32f, 43f, weight = FontWeight.Medium, maxLines = 2)
            card.line?.let { Words(it, 24f, 33f, colour = colours.secondText, maxLines = 2) }
            card.notes?.let { Words(it, 20f, 28f, colour = colours.secondText, maxLines = 2) }
            card.progress?.let { Progress(it) }
        }
    }
    val button = @Composable { card.tap?.let { UpdateButton(it, card.strong) { actions.tapUpdate(it) } } }
    val box = Modifier.fillMaxWidth().background(colours.row, RoundedCornerShape(19.dp))
        .heightIn(min = 167.dp).padding(horizontal = 25.dp, vertical = 23.dp)
    if (wide) {
        Row(box, Arrangement.spacedBy(29.dp), Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            button()
        }
    } else {
        Column(box, Arrangement.spacedBy(16.dp)) {
            words(Modifier)
            button()
        }
    }
}

@Composable
private fun UpdateButton(tap: UpdateTap, strong: Boolean, onClick: () -> Unit) {
    val name = LocalTexts.current[
        when (tap) {
            UpdateTap.CHECK -> R.string.check_now
            UpdateTap.DOWNLOAD -> R.string.download
            UpdateTap.CANCEL -> R.string.cancel
            UpdateTap.INSTALL -> R.string.install
        }
    ]
    Tile(onClick, if (strong) colours.text else colours.switchOff, 19.dp, Modifier.widthIn(min = 227.dp).height(87.dp)) {
        Words(
            name, 24f, 32f, Modifier.padding(horizontal = 26.dp),
            colour = if (strong) colours.ground else colours.text, weight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Progress(part: Float) = Box(
    Modifier.padding(top = 15.dp).fillMaxWidth().height(11.dp).background(colours.switchOff, RoundedCornerShape(5.dp)),
) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(11.dp).background(colours.text, RoundedCornerShape(5.dp))) }

@Composable
private fun InstallHelp(openPage: () -> Unit) {
    val texts = LocalTexts.current
    Note(texts[R.string.allow_installing])
    SideButton(texts[R.string.open_car_settings], onClick = openPage)
    Note(texts[R.string.access_command])
    Machine(INSTALL_COMMAND)
}

/** Text for a computer: the command, and the log. */
@Composable
internal fun Machine(text: String) =
    Text(text, color = colours.text, fontFamily = FontFamily.Monospace, fontSize = 20.sp, lineHeight = 27.sp)

@Composable
private fun Log(actions: AboutActions) {
    val texts = LocalTexts.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(23.dp)) {
        SideButton(texts[R.string.show]) { scope.launch { text = actions.readLog() } }
        SideButton(texts[R.string.clear]) {
            actions.clearLog()
            text = ""
        }
    }
    // The newest lines are enough on the screen, and a very long text is slow to lay out.
    if (text.isNotEmpty()) Machine(text.trim().lines().takeLast(200).asReversed().joinToString("\n"))
}

/** Every licence text is inside the app, so it can be read without internet. */
enum class Licence(val label: String, val file: String) {
    GPL("GPL-3.0", "gpl-3.0.txt"),
    APACHE("Apache 2.0", "apache-2.0.txt"),
    MIT("adhan2 (MIT)", "adhan2-mit.txt"),
    BSD("Protocol Buffers (BSD)", "protobuf-bsd.txt"),
    OFL("IBM Plex Sans Arabic (OFL)", "ibm-plex-ofl.txt"),
}

@Composable
private fun Sources(lastPosition: Instant?, actions: AboutActions) {
    val texts = LocalTexts.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    Note(texts[R.string.unofficial])
    Note(texts[R.string.sources])
    lastPosition?.let {
        val day = it.atZone(ZoneId.systemDefault()).toLocalDate()
        Note(texts.format(R.string.last_position, "${texts.shortDate(day)} ${texts.time(it)}"))
    }
    Note(texts[R.string.free_software])
    if (actions.sourceAddress.isNotEmpty()) Note(texts.format(R.string.source_code, actions.sourceAddress))
    Note(texts[R.string.licences])
    FlowRow(horizontalArrangement = Arrangement.spacedBy(23.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Licence.entries.forEach { SideButton(it.label) { scope.launch { text = actions.readLicence(it) } } }
    }
    if (text.isNotEmpty()) Machine(text)
}
```

- [ ] **Step 6: Run them to see them pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.TodayAndSettingsTest" --tests "app.quranradio.ui.AboutTest" --tests "app.quranradio.ui.ScreenshotTest"
```

Expected: `BUILD SUCCESSFUL`, 41 tests passed.

- [ ] **Step 7: Save the pictures of all screens and look at them**

The test draws the four screens as they look in the car, in both languages, by day and by night: 28 files in `app/src/test/screens`.
In a normal test run it only checks that they can be drawn.
`:app:verifyRoborazziDebug` compares them with the saved ones, and `:app:recordRoborazziDebug` saves them again after a wanted change.
The picture of the programme in them is drawn by the test, because the real ones belong to the broadcaster.

```shell
./gradlew :app:recordRoborazziDebug
ls app/src/test/screens | wc -l
```

Expected: `BUILD SUCCESSFUL` and 28.
Open every picture and look: no text is cut, nothing overlaps, and the Arabic screens are mirrored.
On another computer the letters can differ by single pixels; then record them once there.

- [ ] **Step 8: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/ui/TodayAndSettingsTest.kt \
  app/src/test/kotlin/app/quranradio/ui/AboutTest.kt \
  app/src/test/kotlin/app/quranradio/ui/ScreenshotTest.kt \
  app/src/main/assets/licences/adhan2-mit.txt \
  NOTICE \
  app/src/main/kotlin/app/quranradio/ui/ViewModels.kt \
  app/src/main/kotlin/app/quranradio/ui/TodayScreen.kt \
  app/src/main/kotlin/app/quranradio/ui/SettingsScreen.kt \
  app/src/main/kotlin/app/quranradio/ui/AboutScreen.kt \
  app/src/main/assets/licences/gpl-3.0.txt \
  app/src/main/assets/licences/apache-2.0.txt \
  app/src/main/assets/licences/protobuf-bsd.txt \
  app/src/test/screens
git commit -m "Add the programme list, the settings and the About page"
```

### Task 31: Activity

Replaces the plain screen of Task 15, with Navigation 3 for the four pages.
It reads the time only while it can be seen, at least every 30 s, and never keeps the screen on.
The picture is loaded only while the main screen can be seen, and leaves the memory with it.

The car changes between day and night by itself, also in a tunnel, so two changes can come close together.
The activity takes such a change itself instead of starting again.
Each one is followed at once, and only the colours notice: not the sound, the open page, its place, an open row, the picture or the schedule.
`DayAndNightTest` drives through three tunnels on each page.

**Files:**

- Modify: `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/MainActivityTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/DayAndNightTest.kt`

**Interfaces:**

- Consumes: `AppGraph` (Task 25), the view models and the four screens.
- Produces:

```kotlin
class MainActivity : ComponentActivity()
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/ui/MainActivityTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.net.ConnectivityManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.picture.PictureStore
import app.quranradio.picture.jpeg
import app.quranradio.radio.RadioService
import app.quranradio.schedule.CairoTime
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real app without a network. */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w1200dp-h480dp-land-notnight")
class MainActivityTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = testContext()

    @Before fun goOffline() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        onMain { context.graph.load() }
    }

    @Test fun playStartsTheServiceAndTheLanguageChangesAtOnce() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertTrue(context.graph.screenOpen.value)
            compose.onNodeWithText("Stopped").assertIsDisplayed()
            compose.onNodeWithText("Play").performClick()
            val started = shadowOf(context as android.app.Application).nextStartedService
            assertEquals(RadioService::class.java.name, started.component!!.className)
            context.graph.settings.update { it.copy(language = AppLanguage.ARABIC) }
            compose.onNodeWithText("متوقف").assertIsDisplayed()
            scenario.onActivity { it.finish() }
        }
        assertFalse(context.graph.screenOpen.value)
    }

    /** The list and the picture are both saved already, so nothing is asked of the internet. */
    @Test fun thePictureIsOnTheMainScreenOnly() {
        val address = "https://example.invalid/a.jpeg"
        val date = CairoTime.listDate(Instant.now())
        File(context.filesDir, "schedule").mkdirs()
        File(context.filesDir, "schedule/$date.json").writeText(
            """{"isSuccess":true,"data":[{"day":"$date","fromTime":"01:00 AM","toTime":"12:59 AM",
                "title":"أ","imageURL":"$address"}]}"""
        )
        File(context.cacheDir, "pictures").mkdirs()
        File(context.cacheDir, "pictures/${PictureStore.name(address)}").writeBytes(jpeg(1138, 640))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntilAtLeastOneExists(hasTestTag("picture"), 10_000)
            compose.onNodeWithText("Today").performClick()
            compose.onNodeWithTag("picture").assertDoesNotExist()
            scenario.onActivity { it.finish() }
        }
    }

    @Test fun aboutLeadsBackToTheSettings() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Settings").performClick()
            compose.onNodeWithText("About").performScrollTo().performClick()
            compose.onNodeWithText("Sources and licences").assertIsDisplayed()
            compose.onNodeWithText("Check now").assertDoesNotExist() // no repository is set
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Start with the car").assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Stopped").assertIsDisplayed()
            scenario.onActivity { it.finish() }
        }
    }
}
```

Create `app/src/test/kotlin/app/quranradio/ui/DayAndNightTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import app.quranradio.TestApp
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.picture.PictureStore
import app.quranradio.picture.jpeg
import app.quranradio.radio.Phase
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.StartKind
import app.quranradio.schedule.CairoTime
import app.quranradio.settings.Appearance
import app.quranradio.testContext
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The car changes between day and night often, also in a tunnel. Only the colours may notice. */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w1200dp-h480dp-land-notnight")
class DayAndNightTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = testContext()
    private val app = context as TestApp
    private val audio = shadowOf(context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
    private val day = Color(0xFFEDF3EF)
    private val night = Color(0xFF0A1512)
    private val picture = File(context.cacheDir, "pictures/${PictureStore.name(ADDRESS)}")
    private val activity by lazy { Robolectric.buildActivity(MainActivity::class.java).setup() }

    /** A list with a programme each half hour, and its picture, are already saved. */
    @Before fun play() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        val date = CairoTime.listDate(Instant.now())
        val clock = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
        val rows = (0 until 48).joinToString(",") {
            val start = LocalTime.of(1, 0).plusMinutes(30L * it)
            """{"day":"$date","fromTime":"${clock.format(start)}","toTime":"${clock.format(start.plusMinutes(29))}",
                "title":"برنامج $it","description":"وصف $it","imageURL":"$ADDRESS"}"""
        }
        File(context.filesDir, "schedule").mkdirs()
        File(context.filesDir, "schedule/$date.json").writeText("""{"isSuccess":true,"data":[$rows]}""")
        picture.parentFile!!.mkdirs()
        picture.writeBytes(jpeg(1138, 640))
        onMain {
            context.graph.load()
            context.graph.controller.play(StartKind.DRIVER)
        }
        context.graph.controller.dispatch(RadioEvent.NetworkAvailable)
        context.graph.controller.dispatch(RadioEvent.PlayerReady)
        assertEquals(Phase.PLAYING, context.graph.controller.state.value.phase)
    }

    @After fun close() {
        activity.pause().stop().destroy()
        context.graph.controller.stop()
    }

    private fun ground() = compose.onNode(isRoot()).captureToImage().toPixelMap()[2, 2]

    private fun switchTo(mode: Int) {
        val config = Configuration(activity.get().resources.configuration)
        config.uiMode = Configuration.UI_MODE_TYPE_NORMAL or mode
        app.onConfigurationChanged(config)
        activity.configurationChange(config)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Into a tunnel and out again, three times. */
    private fun tunnels(check: () -> Unit) {
        val opened = activity.get()
        val radio = context.graph.controller.state.value
        val calls = app.player.calls.toList()
        val focus = audio.lastAudioFocusRequest
        val list = context.graph.schedule.today.value
        shadowOf(app).clearStartedServices()
        repeat(3) {
            switchTo(Configuration.UI_MODE_NIGHT_YES)
            assertEquals(night, ground())
            check()
            switchTo(Configuration.UI_MODE_NIGHT_NO)
            assertEquals(day, ground())
            check()
        }
        assertSame("the activity did not restart", opened, activity.get())
        assertSame("the radio did not notice", radio, context.graph.controller.state.value)
        assertEquals(listOf("connect"), calls)
        assertEquals(calls, app.player.calls)
        assertSame("no new request for the sound", focus, audio.lastAudioFocusRequest)
        assertNull(audio.lastAbandonedAudioFocusRequest)
        assertNull(shadowOf(app).nextStartedService)
        assertSame("the list was not read again", list, context.graph.schedule.today.value)
    }

    @Test fun thePictureStaysWithoutBeingLoadedAgain() {
        activity
        compose.waitUntilAtLeastOneExists(hasTestTag("picture"), 10_000)
        picture.delete()
        tunnels { compose.onNodeWithTag("picture").assertIsDisplayed() }
    }

    @Test fun theProgrammeListKeepsItsPlaceAndItsOpenRow() {
        activity
        compose.waitUntilAtLeastOneExists(hasTestTag("picture"), 10_000)
        compose.onNodeWithText("Today").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        compose.onNodeWithText("برنامج 31").performClick()
        val place = compose.onNodeWithText("وصف 31").getUnclippedBoundsInRoot()
        tunnels { assertEquals(place, compose.onNodeWithText("وصف 31").assertIsDisplayed().getUnclippedBoundsInRoot()) }
    }

    @Test fun theSettingsKeepTheirPlaceAndTheirOpenRow() {
        activity
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Appearance").performScrollTo().performClick()
        val place = compose.onNodeWithText("Dark").performScrollTo().getUnclippedBoundsInRoot()
        tunnels { assertEquals(place, compose.onNodeWithText("Dark").assertIsDisplayed().getUnclippedBoundsInRoot()) }
    }

    @Test fun aFixedChoiceWins() {
        activity
        context.graph.settings.update { it.copy(appearance = Appearance.LIGHT) }
        switchTo(Configuration.UI_MODE_NIGHT_YES)
        assertEquals(day, ground())
    }

    private companion object {
        const val ADDRESS = "https://example.invalid/a.jpeg"
    }
}
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.MainActivityTest"
```

Expected: FAILED in all three tests with `java.lang.IllegalStateException`, because the plain screen has no Compose content.

- [ ] **Step 3: Write the implementation**

Replace `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.quranradio.AppGraph
import app.quranradio.BuildConfig
import app.quranradio.R
import app.quranradio.graph
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class Page { HOME, TODAY, SETTINGS, ABOUT }

/** The one window. It takes a change between day and night itself, so the page stays open. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Window() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.load()
                graph.screenOpen.value = true
                graph.position.refreshIfOld()
                try {
                    awaitCancellation()
                } finally {
                    graph.position.stopSearch()
                    graph.screenOpen.value = false
                }
            }
        }
    }

    @Composable
    private fun Window(model: MainViewModel = viewModel {
        MainViewModel(graph::load, graph.settings.values, graph.clockChanges)
    }) {
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val configuration = LocalConfiguration.current // the car's language, and day or night
        val texts = remember(state.settings.language, state.clockChanges, configuration) { graph.texts() }
        val palette = remember(state.settings.appearance, configuration) {
            Palette(inAppearance(state.settings.appearance))
        }
        DisposableEffect(palette) {
            enableEdgeToEdge(SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { palette.dark })
            window.setBackgroundDrawable(ColorDrawable(palette.ground.toArgb()))
            onDispose {}
        }
        RadioTheme(texts, palette) {
            Surface(Modifier.fillMaxSize(), color = palette.ground) {
                Box(Modifier.safeDrawingPadding()) { Pages() }
            }
        }
    }

    /** Nothing moves on the screen while somebody drives, so one page simply takes the place of the other. */
    @Composable
    private fun Pages() {
        var page by rememberSaveable { mutableStateOf(Page.HOME) }
        val home = { page = Page.HOME }
        NavDisplay(
            backStack = when (page) {
                Page.HOME -> listOf(Page.HOME)
                Page.ABOUT -> listOf(Page.HOME, Page.SETTINGS, Page.ABOUT)
                else -> listOf(Page.HOME, page)
            },
            onBack = { page = if (page == Page.ABOUT) Page.SETTINGS else Page.HOME },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            entryProvider = entryProvider {
                entry(Page.HOME) { Home(openToday = { page = Page.TODAY }, openSettings = { page = Page.SETTINGS }) }
                entry(Page.TODAY) { Today(home) }
                entry(Page.SETTINGS) { SettingsPage(home, openAbout = { page = Page.ABOUT }) }
                entry(Page.ABOUT) { About(back = { page = Page.SETTINGS }) }
            },
        )
    }

    @Composable
    private fun Home(
        openToday: () -> Unit,
        openSettings: () -> Unit,
        parts: AppGraph = graph, // a model lives longer than the activity, so it may hold only the graph
        model: HomeViewModel = viewModel {
            HomeViewModel(
                details = parts.detailsNow,
                radio = parts.controller.state,
                usage = parts.usage.usage,
                searching = parts.position.searching,
                positionAllowed = parts.position::allowed,
                loadPicture = { address, width, height ->
                    parts.pictures.load(address, width, height).also { parts.usage.update() }
                },
                play = parts::playForTheDriver,
                stop = parts.controller::stop,
            )
        },
    ) {
        val askPosition = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            graph.position.refreshIfOld()
            model.askedForPosition()
        }
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val texts = LocalTexts.current
        val home = remember(state, texts) { homeModel(state, texts) }
        val actions = remember(model) { // the same object each time, so the buttons are not made again every 30 s
            HomeActions(
                play = model.play,
                stop = model.stop,
                showPrayerTimes = {
                    askPosition.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                },
                openToday = openToday,
                openSettings = openSettings,
            )
        }
        HomeScreen(home, actions, picture(home.pictureUrl, model))
    }

    /** In memory only while the main screen can be seen. When the driver comes back it is read from the disk. */
    @Composable
    private fun picture(address: String?, model: HomeViewModel): ImageBitmap? {
        var picture by remember(address) { mutableStateOf<ImageBitmap?>(null) }
        val (width, height) = with(LocalDensity.current) { 320.dp.roundToPx() to 180.dp.roundToPx() }
        val lifecycle = LocalLifecycleOwner.current
        LaunchedEffect(address) {
            if (address == null) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                picture = model.picture(address, width, height)?.asImageBitmap()
                try {
                    awaitCancellation()
                } finally {
                    picture = null
                }
            }
        }
        return picture
    }

    @Composable
    private fun Today(back: () -> Unit, model: TodayViewModel = viewModel { TodayViewModel(graph.detailsNow) }) {
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val texts = LocalTexts.current
        TodayScreen(remember(state, texts) { todayModel(state, texts) }, back)
    }

    @Composable
    private fun SettingsPage(
        back: () -> Unit,
        openAbout: () -> Unit,
        model: SettingsViewModel = viewModel {
            SettingsViewModel(
                details = graph.detailsNow,
                settings = graph.settings,
                updateAvailable = flowOf(false),
                accessIsGranted = graph::accessGranted,
                log = graph.log,
            )
        },
    ) {
        LifecycleResumeEffect(model) {
            model.lookAtAccess()
            onPauseOrDispose {}
        }
        val state = model.uiState.collectAsStateWithLifecycle().value ?: return
        val actions = SettingsActions(
            update = model::update,
            openAccessPage = { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), model::noAccessPage) },
            openAbout = openAbout,
            back = back,
        )
        SettingsScreen(state, actions)
    }

    @Composable
    private fun About(
        back: () -> Unit,
        model: AboutViewModel = viewModel { AboutViewModel(graph.position.position, graph.log, graph::openLicence) },
    ) {
        val lastPosition = model.position.collectAsStateWithLifecycle().value?.at
        val texts = LocalTexts.current
        val card = remember(texts) {
            val version = texts.format(R.string.version, BuildConfig.VERSION_NAME)
            UpdateCard(version, null, null, null, tap = null, strong = false, showHelp = false)
        }
        val actions = AboutActions(
            tapUpdate = {},
            openInstallPage = {
                val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())
                open(page, model::noInstallPage)
            },
            readLog = model::readLog,
            clearLog = model::clearLog,
            sourceAddress = BuildConfig.SOURCE_ADDRESS,
            readLicence = model::readLicence,
            back = back,
        )
        AboutScreen(BuildConfig.VERSION_NAME, card, lastPosition, actions)
    }

    /** Some cars leave out pages that Android should have. */
    private fun open(page: Intent, missing: () -> Unit) {
        try {
            startActivity(page)
        } catch (_: ActivityNotFoundException) {
            missing()
        }
    }
}
```

- [ ] **Step 4: Run all tests to see them pass**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, 465 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/ui/MainActivityTest.kt \
  app/src/test/kotlin/app/quranradio/ui/DayAndNightTest.kt \
  app/src/main/kotlin/app/quranradio/ui/MainActivity.kt
git commit -m "Show the app"
```

## Phase 8: updates from GitHub

At the end the app can find, download and install a newer version of itself.
The app of Phase 7 is complete without this phase, and all of it stays switched off while `githubRepository` is empty.
No test reaches GitHub.

### Task 32: What GitHub answers

Two small files of the latest release: `update.json`, which says what there is, and `quran-radio.apk`.
They come from the download addresses of the release and not from GitHub's API, which allows 60 requests an hour for one internet address, and a car shares its address with many others.

| Rule | Value |
|---|---|
| Hosts | HTTPS to `github.com` and `*.githubusercontent.com`, checked at each redirect |
| `update.json` | At most 16 KB, 20 s for the whole answer |
| `quran-radio.apk` | At most 20 MB, and never more than `update.json` says |
| A wrong field | The whole file is refused |
| Data | Every byte counts in the data totals |

`update.json` comes from the latest release, and the APK from the release of the version that it names.
A release that is published between the two requests can then never mix two versions.
The version name becomes a part of that address, so it holds only digits and dots.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/update/UpdateManifest.kt`
- Create: `app/src/main/kotlin/app/quranradio/update/UpdateApi.kt`
- Test: `app/src/test/kotlin/app/quranradio/update/UpdateManifestTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/update/UpdateApiTest.kt`

**Interfaces:**

- Consumes: Nothing.
- Produces:

```kotlin
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val size: Long,
    val sha256: String,
    val notesEnglish: String,
    val notesArabic: String,
)
fun parseManifest(text: String): UpdateManifest   // throws IOException
interface UpdateSource {                          // both throw IOException
    fun manifest(open: (URL) -> URLConnection): String
    fun apk(into: File, found: UpdateManifest, open: (URL) -> URLConnection, progress: (Long) -> Unit)
}
class UpdateApi(releases: String, addBytes: (Long) -> Unit) : UpdateSource {
    companion object { const val MAX_APK_BYTES: Long; fun releasesOf(repository: String): String }
}
// Test helper: manifestText(): String
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/update/UpdateManifestTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal val SHA = "ab".repeat(32)

internal fun manifestText(code: String = "12", name: String = "1.2", size: String = "6100000", sha: String = SHA) =
    """{"versionCode":$code,"versionName":"$name","minSdk":28,"size":$size,"sha256":"$sha",
        "notes":{"en":"Better","ar":"أفضل"}}"""

@RunWith(RobolectricTestRunner::class) // org.json is Android's
@Config(sdk = [28], application = android.app.Application::class)
class UpdateManifestTest {
    private fun refused(text: String) {
        assertThrows(text, IOException::class.java) { parseManifest(text) }
    }

    @Test fun aGoodFileIsRead() = assertEquals(
        UpdateManifest(12, "1.2", 28, 6_100_000, SHA, "Better", "أفضل"), parseManifest(manifestText(sha = SHA.uppercase())),
    )

    /** The name becomes a part of the download's address. */
    @Test fun aVersionIsDigitsAndDots() = listOf("1", "1.0", "1.12.3").forEach {
        assertEquals(it, parseManifest(manifestText(name = it)).versionName)
    }

    @Test fun notesMayBeMissing() {
        val text = """{"versionCode":2,"versionName":"1.1","minSdk":28,"size":5,"sha256":"$SHA"}"""
        assertEquals("", parseManifest(text).notesArabic)
    }

    @Test fun aMissingFieldRefusesAll() {
        listOf("versionCode", "versionName", "minSdk", "size", "sha256").forEach {
            refused(manifestText().replace("\"$it\"", "\"other\""))
        }
        listOf("", "not json", "[]").forEach(::refused)
    }

    @Test fun aWrongOrOversizedFieldRefusesAll() {
        listOf("0", "-1", "3000000000", "\"x\"").forEach { refused(manifestText(code = it)) }
        listOf("", "1.2 beta", "1.2-rc1", "1..2", "1.", ".1", "v1.2", "1/2", "..", "1.2\\n", "9".repeat(21), "../x", "١.٢").forEach { refused(manifestText(name = it)) }
        listOf("0", "20000001").forEach { refused(manifestText(size = it)) }
        listOf("", "ab", "zz".repeat(32)).forEach { refused(manifestText(sha = it)) }
        refused(manifestText().replace("Better", "x".repeat(501)))
    }
}
```

Create `app/src/test/kotlin/app/quranradio/update/UpdateApiTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Talks to a small server on this computer, never to GitHub. */
class UpdateApiTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val requests = CopyOnWriteArrayList<String>()
    private var bytes = 0L
    private val base = "http://127.0.0.1:${server.localPort}"
    private val api = UpdateApi("$base/releases", { bytes += it }) { it.port == server.localPort }

    /** One answer after another. */
    private fun answer(vararg answers: Pair<String, ByteArray>) = Thread {
        for ((head, body) in answers) {
            try {
                server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    requests += generateSequence { input.readLine().takeIf { it.isNotEmpty() } }.toList().first()
                    socket.getOutputStream().write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray() + body)
                }
            } catch (_: IOException) { // the app stops reading an answer that is too large
            }
        }
    }.start()

    @After fun close() = server.close()

    private fun fails(message: String, work: () -> Unit) =
        assertEquals(message, assertThrows(IOException::class.java) { work() }.message)

    @Test fun onlyGitHubOverHttpsIsAllowed() {
        listOf(
            "https://github.com/a/b/releases/latest/download/update.json",
            "https://release-assets.githubusercontent.com/x?y=z",
        ).forEach { assertTrue(it, fromGitHub(URL(it))) }
        listOf(
            "http://github.com/a", "https://github.com:8443/a", "https://github.com.example.org/a",
            "https://github.com@example.org/a", "https://notgithubusercontent.com/a", "https://api.github.com/a",
        ).forEach { assertFalse(it, fromGitHub(URL(it))) }
        assertEquals("https://github.com/a/b/releases", UpdateApi.releasesOf("a/b"))
    }

    @Test fun redirectsAreFollowedAndBytesCounted() {
        answer("302 Found\r\nLocation: /tag" to ByteArray(0), "302 Found\r\nLocation: $base/file" to ByteArray(0), "200 OK" to "{}".toByteArray())
        assertEquals("{}", api.manifest())
        assertEquals(listOf("GET /releases/latest/download/update.json HTTP/1.1", "GET /tag HTTP/1.1", "GET /file HTTP/1.1"), requests)
        assertEquals(2, bytes)
    }

    @Test fun everyStepUsesTheNetworkThatItWasGiven() {
        answer("302 Found\r\nLocation: /tag" to ByteArray(0), "200 OK" to "{}".toByteArray())
        val opened = mutableListOf<String>()
        api.manifest { url -> url.openConnection().also { opened += url.path } }
        assertEquals(listOf("/releases/latest/download/update.json", "/tag"), opened)
    }

    @Test fun aRedirectToAForeignHostIsRefused() {
        answer("302 Found\r\nLocation: http://127.0.0.1:1/evil" to ByteArray(0))
        fails("a foreign address") { api.manifest() }
        assertEquals(1, requests.size)
    }

    @Test fun aCircleOfRedirectsEnds() {
        answer(*Array(5) { "302 Found\r\nLocation: /again" to ByteArray(0) })
        fails("too many redirects") { api.manifest() }
    }

    @Test fun noReleaseIsAFailure() {
        answer("404 Not Found" to ByteArray(0))
        fails("status 404") { api.manifest() }
    }

    @Test fun atMost16KilobytesAreReadForACheck() {
        answer("200 OK" to ByteArray(100_000))
        fails("larger than allowed") { api.manifest() }
        assertTrue("$bytes", bytes <= 2 * 16_384)
    }

    private fun release(size: Long) = UpdateManifest(12, "1.2", 28, size, SHA, "", "")

    /** A newer release may come between the check and the tap. The file must still fit the manifest that was read. */
    @Test fun theFileComesFromTheReleaseThatWasFound() {
        answer("200 OK" to ByteArray(5))
        api.apk(File(folder.root, "a.apk"), release(5)) {}
        assertEquals(listOf("GET /releases/download/v1.2/quran-radio.apk HTTP/1.1"), requests)
    }

    @Test fun theFileMustHaveTheSizeOfItsManifest() {
        val file = File(folder.root, "a.apk")
        val seen = mutableListOf<Long>()
        answer("200 OK" to ByteArray(40_000))
        api.apk(file, release(40_000)) { seen += it }
        assertEquals(40_000, file.length())
        assertEquals(40_000L, seen.last())
        answer("200 OK" to ByteArray(40_000))
        fails("the file ended early") { api.apk(file, release(40_001)) {} }
        answer("200 OK" to ByteArray(40_000))
        fails("larger than allowed") { api.apk(file, release(39_999)) {} }
        assertTrue(file.length() <= 39_999)
    }
}
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.update.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'UpdateApi'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/update/UpdateManifest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.IOException
import org.json.JSONException
import org.json.JSONObject

/** One release, as its update.json describes it. */
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val size: Long,
    val sha256: String,
    val notesEnglish: String,
    val notesArabic: String,
)

/** The file comes from the internet, so every field has a limit. One wrong field refuses all of it. */
@Throws(IOException::class)
fun parseManifest(text: String): UpdateManifest = try {
    val json = JSONObject(text)
    val notes = json.optJSONObject("notes") ?: JSONObject()
    val manifest = UpdateManifest(
        versionCode = json.getLong("versionCode"),
        versionName = json.getString("versionName"),
        minSdk = json.getInt("minSdk"),
        size = json.getLong("size"),
        sha256 = json.getString("sha256").lowercase(),
        notesEnglish = notes.optString("en"),
        notesArabic = notes.optString("ar"),
    )
    val good = manifest.versionCode in 1..Int.MAX_VALUE &&
        manifest.versionName.matches(VERSION) &&
        manifest.minSdk in 1..1_000 &&
        manifest.size in 1..UpdateApi.MAX_APK_BYTES &&
        manifest.sha256.matches(Regex("[0-9a-f]{64}")) &&
        manifest.notesEnglish.length <= MAX_NOTES && manifest.notesArabic.length <= MAX_NOTES
    if (!good) throw IOException("a wrong field in update.json")
    manifest
} catch (e: JSONException) {
    throw IOException("update.json cannot be read", e)
}

/** Digits and dots, because the name becomes a part of the download's address. */
private val VERSION = Regex("[0-9]{1,4}([.][0-9]{1,4}){0,3}")
private const val MAX_NOTES = 500
```

Create `app/src/main/kotlin/app/quranradio/update/UpdateApi.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection

/** The two files of a release. `open` can bind a request to one network, or keep its connection to close it. */
interface UpdateSource {
    /** Of the newest release. */
    @Throws(IOException::class)
    fun manifest(open: (URL) -> URLConnection = URL::openConnection): String

    /** Writes the APK of exactly this release into the file, and says how many bytes have arrived. */
    @Throws(IOException::class)
    fun apk(
        into: File, found: UpdateManifest, open: (URL) -> URLConnection = URL::openConnection, progress: (Long) -> Unit,
    )
}

/** Only GitHub itself and the hosts that keep its files, and only over HTTPS. */
internal fun fromGitHub(url: URL): Boolean =
    url.protocol == "https" && (url.port == -1 || url.port == 443) &&
        (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))

/**
 * Reads the plain links of the releases. GitHub's REST API is not used: it allows 60 requests an hour for one
 * internet address, which a phone can share with many people. Call it from a worker thread.
 */
class UpdateApi(
    private val releases: String,
    private val addBytes: (Long) -> Unit,
    private val allowed: (URL) -> Boolean = ::fromGitHub,
) : UpdateSource {
    override fun manifest(open: (URL) -> URLConnection): String {
        val body = ByteArrayOutputStream()
        read(URL("$releases/latest/download/update.json"), body, MAX_MANIFEST_BYTES, Deadline(MAX_CHECK_MS), open) {}
        return body.toString("UTF-8")
    }

    override fun apk(
        into: File, found: UpdateManifest, open: (URL) -> URLConnection, progress: (Long) -> Unit,
    ) {
        // Not "latest": a newer release may have come since the check, and its file would not fit this manifest.
        val address = URL("$releases/download/v${found.versionName}/quran-radio.apk")
        into.outputStream().use { read(address, it, minOf(found.size, MAX_APK_BYTES), null, open, progress) }
        if (into.length() != found.size) throw IOException("the file ended early")
    }

    private fun read(
        start: URL, into: OutputStream, limit: Long, deadline: Deadline?, open: (URL) -> URLConnection,
        progress: (Long) -> Unit,
    ) {
        val connection = follow(start, deadline, open)
        try {
            if (connection.contentLengthLong > limit) throw IOException(TOO_LARGE)
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            connection.inputStream.use { input ->
                while (true) {
                    if (Thread.interrupted()) throw InterruptedIOException() // cancelled
                    deadline?.leftMs()
                    val count = input.read(buffer)
                    if (count < 0) break
                    addBytes(count.toLong())
                    total += count
                    if (total > limit) throw IOException(TOO_LARGE)
                    into.write(buffer, 0, count)
                    progress(total)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Follows the redirects itself, because each of them must stay with GitHub. */
    private fun follow(start: URL, deadline: Deadline?, open: (URL) -> URLConnection): HttpURLConnection {
        var url = start
        repeat(MAX_STEPS) {
            if (!allowed(url)) throw IOException("a foreign address")
            val connection = open(url) as HttpURLConnection
            // Half of what is left for connecting, and half for the answer.
            val timeout = deadline?.let { (it.leftMs() / 2).coerceAtLeast(1) } ?: TIMEOUT_MS
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "QuranRadio/1.0")
            val status = try {
                connection.responseCode
            } catch (e: IOException) {
                connection.disconnect()
                throw e
            }
            if (status == HttpURLConnection.HTTP_OK) return connection
            val next = connection.getHeaderField("Location")
            connection.disconnect()
            if (status !in REDIRECTS || next == null) throw IOException("status $status")
            url = URL(url, next)
        }
        throw IOException("too many redirects")
    }

    /** A check may keep the car awake for 20 seconds and no longer. */
    private class Deadline(allMs: Int) {
        private val end = System.nanoTime() + allMs * 1_000_000L
        fun leftMs(): Int {
            val left = (end - System.nanoTime()) / 1_000_000
            if (left <= 0) throw IOException("too slow")
            return left.toInt()
        }
    }

    companion object {
        const val MAX_APK_BYTES = 20_000_000L
        private const val MAX_MANIFEST_BYTES = 16_384L
        private const val TIMEOUT_MS = 15_000
        private const val MAX_CHECK_MS = 20_000
        private const val MAX_STEPS = 5
        private const val TOO_LARGE = "larger than allowed"
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)

        fun releasesOf(repository: String) = "https://github.com/$repository/releases"
    }
}
```

- [ ] **Step 4: Run them to see them pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.update.*"
```

Expected: `BUILD SUCCESSFUL`, 14 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/update/UpdateManifestTest.kt \
  app/src/test/kotlin/app/quranradio/update/UpdateApiTest.kt \
  app/src/main/kotlin/app/quranradio/update/UpdateManifest.kt \
  app/src/main/kotlin/app/quranradio/update/UpdateApi.kt
git commit -m "Read the latest release"
```

### Task 33: The rules of an update

One class holds the state that the About page shows, and one class checks the file.
Android checks the signature again before it installs anything.

| Rule | Value |
|---|---|
| A check by itself | Not within 15 minutes after the last good one. The time since the boot counts, and a new boot clears it |
| "Check now" | Ignores this rule and works on any connection |
| At one time | One thing only: a check, a download or an installation |
| A tap during a check by itself | The tap wins: the quiet check ends, and what the driver asked for begins |
| Download | Only after a tap, and it can be cancelled. The connection is closed at once |
| Cancel of an installation | Only while Android asks. While the file is still copied to Android there is no button |
| A file that was refused | "Check now", because a new release may be the reason |
| Before the installation | Size, SHA-256, package name, a higher version, and the same signing certificate as the installed app |
| Radio | It comes back after the update only if it was on, only once, and only within 10 minutes |

On Android 9 `getPackageArchiveInfo` reads the certificates of a file only if the older flag `GET_SIGNATURES` is set too.
With `GET_SIGNING_CERTIFICATES` alone it finds none, and every update would be refused.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/update/ApkInstaller.kt`
- Create: `app/src/main/kotlin/app/quranradio/update/ApkCheck.kt`
- Create: `app/src/main/kotlin/app/quranradio/update/Updates.kt`
- Test: `app/src/test/kotlin/app/quranradio/update/ApkCheckTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/update/UpdatesTest.kt`

**Interfaces:**

- Consumes: `UpdateSource`, `UpdateManifest` (Task 32), saved values and `EventLog` (4).
- Produces:

```kotlin
enum class InstallResult { INSTALLED, CANCELLED, BLOCKED, NO_SPACE, FAILED }
interface ApkInstaller { val allowed: Boolean; fun install(file: File); fun abandon() }   // install throws only IOException
class ApkCheck(context: Context) { fun isRight(file: File, manifest: UpdateManifest): Boolean }
enum class UpdateStep { NEVER_CHECKED, CURRENT, CHECKING, AVAILABLE, DOWNLOADING, READY, INSTALLING }
enum class UpdateProblem { NO_ANSWER, DOWNLOAD_BROKE, WRONG_FILE, NOT_ALLOWED, NO_SPACE, NOT_INSTALLED }
data class UpdateState(val step: UpdateStep = UpdateStep.NEVER_CHECKED, val found: UpdateManifest? = null, val bytes: Long = 0, val problem: UpdateProblem? = null, val androidAsks: Boolean = false)
class Updates(
    source: UpdateSource,
    folder: File,
    saved: DataStore<Preferences>,
    scope: CoroutineScope,
    installedVersion: Long,
    now: () -> Instant,
    elapsedMs: () -> Long,
    bootCount: () -> Int?,
    radioIsOn: () -> Boolean,
    isRight: (File, UpdateManifest) -> Boolean,
    installer: ApkInstaller,
    log: EventLog,
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    val state: StateFlow<UpdateState>
    suspend fun load()
    fun checkedSinceBoot(): Boolean
    fun checkByItself(open: (URL) -> URLConnection): Job?   // null when nothing is due
    fun checkNow(); fun download(); fun cancel(); fun install()
    fun onInstallResult(result: InstallResult)
    suspend fun onReplaced(): Boolean                       // true when the radio goes on
}
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/update/ApkCheckTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import app.quranradio.testContext
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The answers of Android about a file are put in by hand, because a test cannot sign an APK. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ApkCheckTest {
    private val context = testContext()
    private val manager = shadowOf(context.packageManager)
    private val file = File(context.cacheDir, "a.apk").also { it.writeText("apk") }
    // The SHA-256 of the three letters "apk".
    private val hash = java.security.MessageDigest.getInstance("SHA-256").digest("apk".toByteArray())
        .joinToString("") { "%02x".format(it) }
    private val manifest = UpdateManifest(12, "1.2", 28, 3, hash, "", "")
    private val ours = Signature("0a0b")

    private fun info(code: Long, name: String = context.packageName, key: Signature = ours) = PackageInfo().apply {
        packageName = name
        longVersionCode = code
        signingInfo = SigningInfo()
        shadowOf(signingInfo).setSignatures(arrayOf(key))
    }

    private fun check(found: PackageInfo?, manifest: UpdateManifest = this.manifest): Boolean {
        if (found != null) manager.setPackageArchiveInfo(file.path, found)
        return ApkCheck(context).isRight(file, manifest)
    }

    @Before fun install() {
        val installed = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_ACTIVITIES)
        installed.longVersionCode = 11
        installed.signingInfo = info(11).signingInfo
        manager.installPackage(installed)
    }

    @Test fun theRightFileIsAccepted() = assertTrue(check(info(12)))

    @Test fun aWrongSizeOrHashIsRefused() {
        assertFalse(check(info(12), manifest.copy(size = 4)))
        assertFalse(check(info(12), manifest.copy(sha256 = "0".repeat(64))))
    }

    @Test fun anotherAppIsRefused() = assertFalse(check(info(12, name = "example.other")))

    @Test fun anotherVersionThanTheManifestSaysIsRefused() = assertFalse(check(info(13)))

    @Test fun anOlderOrTheSameVersionIsRefused() {
        assertFalse(check(info(11), manifest.copy(versionCode = 11)))
        assertFalse(check(info(10), manifest.copy(versionCode = 10)))
    }

    @Test fun anotherCertificateIsRefused() {
        assertFalse(check(info(12, key = Signature("0c0d"))))
        assertFalse("none at all", check(info(12).apply { signingInfo = null }))
    }

    @Test fun aFileThatIsNoAppIsRefused() = assertFalse(check(null))
}
```

Create `app/src/test/kotlin/app/quranradio/update/UpdatesTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import app.quranradio.FakeLog
import app.quranradio.MemoryValues
import app.quranradio.eventually
import app.quranradio.mainScope
import app.quranradio.onMain
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class UpdatesTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "update") }
    private val file by lazy { File(folder, "quran-radio.apk") }
    private var now = Instant.parse("2026-12-24T10:00:00Z")
    private var elapsed = 60_000L
    private var boot: Int? = 7
    private var radioIsOn = true
    private var right = true
    private val calls = CopyOnWriteArrayList<String>()
    private val values = MemoryValues()

    private var manifest: () -> String = { manifestText() }
    private var opened: ((URL) -> URLConnection)? = null
    private var apk: (File) -> Unit = { it.writeText("apk") }
    private val source = object : UpdateSource {
        override fun manifest(open: (URL) -> URLConnection): String {
            calls += "check"
            return manifest.invoke()
        }
        override fun apk(
            into: File, found: UpdateManifest, open: (URL) -> URLConnection, progress: (Long) -> Unit,
        ) {
            opened = open
            calls += "download"
            progress(3_700_000)
            apk.invoke(into)
        }
    }
    private val installer = object : ApkInstaller {
        override var allowed = true
        var failure: IOException? = null
        var copying: () -> Unit = {}
        override fun install(file: File) {
            copying()
            failure?.let { throw it }
            calls += "install ${file.name}"
        }
        override fun abandon() { calls += "abandon" }
    }

    private fun updates(installed: Long = 11, io: CoroutineDispatcher = Dispatchers.Unconfined) = Updates(
        source, folder, values, mainScope, installed, { now }, { elapsed }, { boot }, { radioIsOn },
        { file, _ -> file.exists() && right }, installer, FakeLog(), io,
    ).also { onMain { it.load() } }

    private val updates by lazy { updates() }
    private val state get() = updates.state.value

    @Test fun aNewerVersionIsFoundAndKept() {
        assertEquals(UpdateStep.NEVER_CHECKED, state.step)
        updates.checkNow()
        assertEquals(UpdateStep.AVAILABLE, state.step)
        assertEquals("1.2", state.found!!.versionName)
        assertEquals("after a restart", UpdateStep.AVAILABLE, updates().state.value.step)
        assertEquals("the update is installed", UpdateStep.CURRENT, updates(installed = 12).state.value.step)
    }

    @Test fun theSameAnOlderAndATooModernVersionAreNoUpdate() {
        listOf(manifestText("11"), manifestText("10"), manifestText().replace("\"minSdk\":28", "\"minSdk\":29")).forEach {
            manifest = { it }
            updates.checkNow()
            assertEquals(UpdateState(UpdateStep.CURRENT), state)
        }
    }

    private fun byItself() = updates.checkByItself(URL::openConnection)

    @Test fun aWifiThatComesAndGoesDoesNotAskAgain() {
        byItself()
        elapsed += 15 * 60_000 - 1
        byItself()
        updates().checkByItself(URL::openConnection) // also after a restart of the process
        assertEquals(listOf("check"), calls)
        elapsed += 1
        byItself()
        assertEquals(2, calls.size)
    }

    @Test fun aNewCarStartAsksAtOnce() {
        elapsed = 100_000
        byItself()
        assertTrue(updates.checkedSinceBoot())
        boot = 8
        elapsed = 100_001
        assertFalse(updates.checkedSinceBoot())
        byItself()
        assertEquals(2, calls.size)
    }

    @Test fun withoutABootCountTheTimeAloneCannotBlockACheck() {
        boot = null
        byItself()
        byItself()
        assertEquals(2, calls.size)
    }

    @Test fun theDriversOwnCheckIgnoresTheFifteenMinutes() {
        byItself()
        updates.checkNow()
        assertEquals(2, calls.size)
    }

    /** The new Wi-Fi, the job and the opened app can come together. */
    @Test fun onlyOneCheckRunsAtATime() {
        val answer = CountDownLatch(1)
        manifest = {
            answer.await()
            manifestText()
        }
        val updates = updates(io = Dispatchers.IO)
        val first = updates.checkByItself(URL::openConnection)!!
        assertNull(updates.checkByItself(URL::openConnection))
        answer.countDown()
        onMain { first.join() }
        assertEquals(listOf("check"), calls)
        assertEquals(UpdateStep.AVAILABLE, updates.state.value.step)
    }

    /** A check that waits for its answer, on another thread. */
    private fun slowCheck(updates: Updates, answer: CountDownLatch, text: () -> String = { manifestText() }): Job {
        manifest = {
            answer.await()
            text()
        }
        elapsed += 15 * 60_000
        return updates.checkByItself(URL::openConnection)!!.also { eventually { calls.lastOrNull() == "check" } }
    }

    @Test fun aTapOnCheckNowShowsTheCheckThatAlreadyRuns() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        val check = slowCheck(updates, answer)
        assertEquals("the driver does not see it", UpdateStep.NEVER_CHECKED, updates.state.value.step)
        updates.checkNow()
        assertEquals(UpdateStep.CHECKING, updates.state.value.step)
        updates.checkNow()
        answer.countDown()
        onMain { check.join() }
        assertEquals(listOf("check"), calls)
        assertEquals(UpdateStep.AVAILABLE, updates.state.value.step)
    }

    @Test fun aCheckThatTheDriverSeesAlsoShowsItsFailure() {
        val updates = updates(io = Dispatchers.IO)
        val answer = CountDownLatch(1)
        val check = slowCheck(updates, answer) { throw IOException() }
        updates.checkNow()
        answer.countDown()
        onMain { check.join() }
        assertEquals(UpdateState(problem = UpdateProblem.NO_ANSWER), updates.state.value)
    }

    @Test fun aTapOnDownloadOrInstallEndsAQuietCheck() {
        updates.checkNow()
        val updates = updates(io = Dispatchers.IO)
        val never = CountDownLatch(1)
        var check = slowCheck(updates, never)
        updates.download()
        eventually { updates.state.value.step == UpdateStep.READY }
        assertTrue(check.isCancelled)
        check = slowCheck(updates, never)
        updates.install()
        eventually { updates.state.value.androidAsks }
        assertTrue(check.isCancelled)
        assertEquals("install quran-radio.apk", calls.last())
    }

    @Test fun aQuietFailureKeepsTheOldResultAndDoesNotCount() {
        updates.checkNow()
        elapsed += 15 * 60_000
        manifest = { throw IOException() }
        byItself()
        assertEquals(UpdateState(UpdateStep.AVAILABLE, state.found), state)
        byItself()
        assertEquals("the next Wi-Fi may try at once", 3, calls.size)
        updates.checkNow()
        assertEquals(UpdateProblem.NO_ANSWER, state.problem)
        manifest = { "nonsense" }
        updates.checkNow()
        assertEquals(UpdateProblem.NO_ANSWER, state.problem)
    }

    @Test fun aCheckDoesNotDisturbAReadyUpdate() {
        ready()
        elapsed += 15 * 60_000
        byItself()
        assertEquals(listOf("check"), calls)
        assertEquals(UpdateStep.READY, state.step)
    }

    private fun ready() {
        updates.checkNow()
        updates.download()
        assertEquals(UpdateStep.READY, state.step)
        calls.clear()
    }

    @Test fun nothingIsDownloadedOrInstalledWithoutATap() {
        byItself()
        assertEquals(listOf("check"), calls)
        updates.download()
        assertEquals(listOf("check", "download"), calls)
        assertTrue(file.exists())
    }

    @Test fun aFileFromAnEarlierDriveIsNotLoadedAgain() {
        ready()
        val later = updates()
        later.download()
        assertEquals(UpdateStep.READY, later.state.value.step)
        assertTrue(calls.isEmpty())
    }

    @Test fun aWrongFileIsDeleted() {
        updates.checkNow()
        right = false
        updates.download()
        assertEquals(UpdateStep.AVAILABLE, state.step)
        assertEquals(UpdateProblem.WRONG_FILE, state.problem)
        assertEquals(0, folder.list()!!.size)
    }

    @Test fun aFileThatChangedAfterTheDownloadIsNotInstalled() {
        ready()
        right = false
        updates.install()
        assertEquals(UpdateProblem.WRONG_FILE, state.problem)
        assertTrue(calls.isEmpty())
        assertFalse(file.exists())
    }

    @Test fun aBrokenDownloadCanBeTriedAgain() {
        updates.checkNow()
        apk = { throw IOException() }
        updates.download()
        assertEquals(UpdateProblem.DOWNLOAD_BROKE, state.problem)
        apk = { it.writeText("apk") }
        updates.download()
        assertEquals(UpdateStep.READY, state.step)
    }

    /** The old request may still hang in the network. It must neither hold back the next tap nor change what is shown. */
    @Test fun aCancelledDownloadIsNoFailureAndTheNextTapWorksAtOnce() {
        val hangs = CountDownLatch(1)
        val updates = updates(io = Dispatchers.IO).also { it.checkNow() }
        eventually { updates.state.value.step == UpdateStep.AVAILABLE }
        val found = updates.state.value.found
        val ended = CountDownLatch(1)
        apk = {
            while (hangs.count > 0) try { hangs.await() } catch (_: InterruptedException) { } // as a socket does
            ended.countDown()
            throw IOException("closed")
        }
        updates.download()
        eventually { calls.last() == "download" }
        updates.cancel()
        assertEquals(UpdateState(UpdateStep.AVAILABLE, found), updates.state.value)
        apk = { it.writeText("apk") }
        updates.download()
        eventually { updates.state.value.step == UpdateStep.READY }
        hangs.countDown()
        ended.await()
        repeat(20) { // the old request ends on its own thread, and may tell the main thread
            Thread.sleep(5)
            onMain { }
        }
        assertEquals(listOf(file.name), folder.list()!!.toList())
        assertEquals(UpdateState(UpdateStep.READY, found), updates.state.value)
    }

    @Test fun cancelClosesTheConnection() {
        val updates = updates(io = Dispatchers.IO).also { it.checkNow() }
        eventually { updates.state.value.step == UpdateStep.AVAILABLE }
        val closed = CountDownLatch(1)
        val address = URL(null, "https://example.org/", object : URLStreamHandler() {
            override fun openConnection(url: URL) = object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun usingProxy() = false
                override fun disconnect() = closed.countDown()
            }
        })
        apk = {
            opened!!(address)
            while (closed.count > 0) try { closed.await() } catch (_: InterruptedException) { }
            throw IOException("closed")
        }
        updates.download()
        eventually { calls.last() == "download" }
        updates.cancel()
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        repeat(20) {
            Thread.sleep(5)
            onMain { }
        }
        assertNull(updates.state.value.problem)
    }

    @Test fun aCancelledInstallationLeavesTheFileReady() {
        ready()
        updates.install()
        assertEquals(UpdateState(UpdateStep.INSTALLING, state.found, androidAsks = true), state)
        assertEquals(listOf("install quran-radio.apk"), calls)
        updates.onInstallResult(InstallResult.CANCELLED)
        assertEquals(UpdateState(UpdateStep.READY, state.found), state)
        assertFalse("nothing was replaced", updates.let { onMain { it.onReplaced() } })
    }

    @Test fun cancelTakesTheInstallationBack() {
        ready()
        updates.install()
        updates.cancel()
        onMain { }
        assertEquals(UpdateStep.READY, state.step)
        assertNull(state.problem)
        val until = System.nanoTime() + 5_000_000_000
        while ("abandon" !in calls && System.nanoTime() < until) Thread.sleep(5)
        assertTrue("abandon" in calls)
    }

    /** Taking a session back while its file is still written would make Android refuse the rest. */
    @Test fun duringTheCopyThereIsNothingToCancel() {
        ready()
        val copied = CountDownLatch(1)
        installer.copying = { copied.await() }
        val updates = updates(io = Dispatchers.IO)
        updates.download()
        eventually { updates.state.value.step == UpdateStep.READY }
        updates.install()
        updates.cancel()
        assertEquals(UpdateState(UpdateStep.INSTALLING, updates.state.value.found), updates.state.value)
        copied.countDown()
        eventually { updates.state.value.androidAsks }
        assertEquals(listOf("install quran-radio.apk"), calls)
    }

    /** Android's answer can be faster than the end of our own call. */
    @Test fun anAnswerDuringTheCopyIsNotOverwritten() {
        ready()
        installer.copying = { updates.onInstallResult(InstallResult.FAILED) }
        updates.install()
        assertEquals(UpdateState(UpdateStep.READY, state.found, problem = UpdateProblem.NOT_INSTALLED), state)
    }

    @Test fun everyRefusalHasItsReason() {
        ready()
        installer.allowed = false
        updates.install()
        assertEquals(UpdateProblem.NOT_ALLOWED, state.problem)
        assertTrue(calls.isEmpty())
        installer.allowed = true
        mapOf(
            InstallResult.BLOCKED to UpdateProblem.NOT_ALLOWED, InstallResult.NO_SPACE to UpdateProblem.NO_SPACE,
            InstallResult.FAILED to UpdateProblem.NOT_INSTALLED,
        ).forEach { (result, problem) ->
            updates.install()
            updates.onInstallResult(result)
            assertEquals(UpdateState(UpdateStep.READY, state.found, problem = problem), state)
        }
        installer.failure = IOException()
        updates.install()
        assertEquals(UpdateProblem.NOT_INSTALLED, state.problem)
    }

    @Test fun theRadioGoesOnOnceAfterTheUpdate() {
        ready()
        updates.install()
        now = now.plusSeconds(60)
        val newVersion = updates(installed = 12)
        assertTrue(onMain { newVersion.onReplaced() })
        assertFalse(folder.exists())
        assertFalse("once only", onMain { newVersion.onReplaced() })
    }

    @Test fun aStoppedRadioStaysStopped() {
        ready()
        radioIsOn = false
        updates.install()
        assertFalse(updates(installed = 12).let { onMain { it.onReplaced() } })
    }

    @Test fun afterTenMinutesNobodyExpectsTheRadioAnyMore() {
        ready()
        updates.install()
        now = now.plusSeconds(600)
        assertFalse(updates(installed = 12).let { onMain { it.onReplaced() } })
    }
}
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.update.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'ApkCheck'` among the errors.

- [ ] **Step 3: Write the implementation**

Create `app/src/main/kotlin/app/quranradio/update/ApkInstaller.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import java.io.File
import java.io.IOException

enum class InstallResult { INSTALLED, CANCELLED, BLOCKED, NO_SPACE, FAILED }

interface ApkInstaller {
    /** False until the driver allows this app to install others. */
    val allowed: Boolean

    /** Hands the file to Android, which then asks the driver. Any refusal is an IOException. For a worker thread. */
    @Throws(IOException::class)
    fun install(file: File)

    fun abandon()
}
```

Create `app/src/main/kotlin/app/quranradio/update/ApkCheck.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Everything that must be true before a downloaded file may be installed. Android checks the signature again. */
class ApkCheck(private val context: Context) {
    /** Reads the whole file, so call it from a worker thread. */
    fun isRight(file: File, manifest: UpdateManifest): Boolean {
        if (file.length() != manifest.size || sha256(file) != manifest.sha256) return false
        // Android 9 reads the certificate of a file only when the older flag is there too.
        @Suppress("DEPRECATION")
        val found = context.packageManager.getPackageArchiveInfo(
            file.path, PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
        ) ?: return false
        val installed = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        return found.packageName == context.packageName &&
            found.longVersionCode == manifest.versionCode &&
            found.longVersionCode > installed.longVersionCode &&
            signers(found).let { it.isNotEmpty() && it == signers(installed) }
    }

    private fun signers(info: PackageInfo) = info.signingInfo?.apkContentsSigners.orEmpty().toSet()

    private fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: IOException) {
        null
    }
}
```

Create `app/src/main/kotlin/app/quranradio/update/Updates.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quranradio.log.EventLog
import app.quranradio.storage.load
import app.quranradio.storage.save
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

enum class UpdateStep { NEVER_CHECKED, CURRENT, CHECKING, AVAILABLE, DOWNLOADING, READY, INSTALLING }

enum class UpdateProblem { NO_ANSWER, DOWNLOAD_BROKE, WRONG_FILE, NOT_ALLOWED, NO_SPACE, NOT_INSTALLED }

/** `found` is there from AVAILABLE on. A problem says why the last tap did not work. */
data class UpdateState(
    val step: UpdateStep = UpdateStep.NEVER_CHECKED,
    val found: UpdateManifest? = null,
    val bytes: Long = 0,
    val problem: UpdateProblem? = null,
    val androidAsks: Boolean = false, // while installing: the file is handed over, and the driver can take it back
)

/** Looks for a newer release, and installs it when the driver asks for it. Only the small check runs by itself. */
class Updates(
    private val source: UpdateSource,
    private val folder: File,
    private val saved: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val installedVersion: Long,
    private val now: () -> Instant,
    private val elapsedMs: () -> Long,
    private val bootCount: () -> Int?,
    private val radioIsOn: () -> Boolean,
    private val isRight: (File, UpdateManifest) -> Boolean,
    private val installer: ApkInstaller,
    private val log: EventLog,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val current = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = current

    /** When and in which boot the last good check was, by the clock that runs since the boot. */
    private var checkedMs: Long? = null
    private var checkedBoot: Int? = null
    private var work: Job? = null
    private var quietCheck: Job? = null // the work, while it is a check that the driver does not see
    private var beforeCheck: UpdateState? = null // what was shown before the check that the driver sees
    private val file = File(folder, "quran-radio.apk")

    suspend fun load() {
        val values = saved.load()
        checkedMs = values[CHECKED_MS] ?: return
        checkedBoot = values[CHECKED_BOOT]
        val found = try {
            values[FOUND]?.let(::parseManifest)
        } catch (_: IOException) {
            null
        }
        current.value = afterCheck(found)
    }

    private fun afterCheck(found: UpdateManifest?): UpdateState =
        if (found != null && found.versionCode > installedVersion && found.minSdk <= Build.VERSION.SDK_INT) {
            UpdateState(UpdateStep.AVAILABLE, found)
        } else {
            UpdateState(UpdateStep.CURRENT)
        }

    /** Whether this car start already had a good check. The car's date is not used: it can be wrong for a while. */
    fun checkedSinceBoot(): Boolean {
        val at = checkedMs ?: return false
        return checkedBoot != null && checkedBoot == bootCount() && at <= elapsedMs()
    }

    /**
     * For a new Wi-Fi, for the job, and when the app opens. Nothing happens within 15 minutes after a good check,
     * so a Wi-Fi that comes and goes does not ask again. The driver hears nothing of a failure.
     */
    fun checkByItself(open: (URL) -> URLConnection): Job? {
        if (checkedSinceBoot() && elapsedMs() - checkedMs!! < QUIET_MS) return null
        if (work?.isActive == true) return null
        return start { check(open) }.also { quietCheck = it }
    }

    private suspend fun check(open: (URL) -> URLConnection) {
        val found = ask(open)
        val shown = beforeCheck
        beforeCheck = null
        if (shown != null) {
            current.value = found ?: shown.copy(problem = UpdateProblem.NO_ANSWER)
        } else if (found != null && current.value.step <= UpdateStep.AVAILABLE) {
            current.value = found // an update that the driver already downloaded stays as it is
        }
    }

    /** The driver's own check, on any connection. One that already runs unseen becomes the driver's. */
    fun checkNow() {
        val runs = quietCheck?.isActive == true
        if (!runs && work?.isActive == true) return
        val before = current.value.copy(problem = null)
        beforeCheck = before
        current.value = before.copy(step = UpdateStep.CHECKING)
        quietCheck = null
        if (!runs) start { check(URL::openConnection) }
    }

    private suspend fun ask(open: (URL) -> URLConnection): UpdateState? = try {
        val text = request(open) { source.manifest(it) }
        val found = afterCheck(parseManifest(text))
        val at = elapsedMs()
        val boot = bootCount()
        checkedMs = at
        checkedBoot = boot
        saved.save {
            it[CHECKED_MS] = at
            if (boot != null) it[CHECKED_BOOT] = boot else it.remove(CHECKED_BOOT)
            if (found.found != null) it[FOUND] = text else it.remove(FOUND)
        }
        log.add("Update check: ${found.found?.versionName ?: "nothing newer"}")
        found
    } catch (e: IOException) {
        log.add("Update check failed: ${e.javaClass.simpleName}")
        null
    }

    /** A thread that waits for the network does not hear of a cancellation, so its connection is closed as well. */
    private suspend fun <T> request(
        open: (URL) -> URLConnection = URL::openConnection, work: ((URL) -> URLConnection) -> T,
    ): T = coroutineScope {
        val connection = AtomicReference<HttpURLConnection>()
        val closer = launch(io, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.get()?.disconnect()
            }
        }
        try {
            runInterruptible(io) {
                work { url ->
                    open(url).also {
                        connection.set(it as? HttpURLConnection)
                        if (!closer.isActive) throw InterruptedIOException()
                    }
                }
            }
        } finally {
            closer.cancel()
        }
    }

    fun download() {
        val found = current.value.found ?: return
        if (!takeOver()) return
        current.value = UpdateState(UpdateStep.DOWNLOADING, found)
        start {
            val job = currentCoroutineContext().job
            try {
                val right = request { open -> fetch(found, open, job) }
                current.value = if (right) UpdateState(UpdateStep.READY, found) else refused(found)
            } catch (e: IOException) {
                log.add("Update download failed: ${e.javaClass.simpleName}")
                val full = folder.usableSpace < found.size
                val problem = if (full) UpdateProblem.NO_SPACE else UpdateProblem.DOWNLOAD_BROKE
                current.value = UpdateState(UpdateStep.AVAILABLE, found, problem = problem)
            }
        }
    }

    /** A file from an earlier drive is used again if it is still right. */
    private fun fetch(found: UpdateManifest, open: (URL) -> URLConnection, job: Job): Boolean {
        if (isRight(file, found)) return true
        folder.deleteRecursively()
        folder.mkdirs()
        // Its own name each time: a cancelled download may still be ending while the next one runs.
        val fresh = File.createTempFile("new", ".tmp", folder)
        try {
            source.apk(fresh, found, open) { bytes ->
                current.update {
                    // Whole steps of 100 KB are enough for the screen.
                    if (job.isActive && bytes / STEP != it.bytes / STEP) it.copy(bytes = bytes) else it
                }
            }
            return isRight(fresh, found) && job.isActive && fresh.renameTo(file)
        } finally {
            fresh.delete()
        }
    }

    private fun refused(found: UpdateManifest): UpdateState {
        log.add("Update refused: wrong file")
        return UpdateState(UpdateStep.AVAILABLE, found, problem = UpdateProblem.WRONG_FILE)
    }

    /** Stops the download, or takes an installation back that Android still asks about. */
    fun cancel() {
        val now = current.value
        if (now.step == UpdateStep.DOWNLOADING) {
            work?.cancel()
            current.value = UpdateState(UpdateStep.AVAILABLE, now.found)
        } else if (now.androidAsks) {
            scope.launch(io) { installer.abandon() }
            onInstallResult(InstallResult.CANCELLED)
        }
    }

    fun install() {
        val found = current.value.found ?: return
        if (!takeOver()) return
        if (!installer.allowed) {
            current.value = UpdateState(UpdateStep.READY, found, problem = UpdateProblem.NOT_ALLOWED)
            return
        }
        current.value = UpdateState(UpdateStep.INSTALLING, found)
        start {
            // On the disk first: the installation ends this process.
            val on = radioIsOn()
            val at = now().toEpochMilli()
            saved.save {
                it[INSTALL_AT] = at
                it[RADIO_WAS_ON] = on
            }
            try {
                val right = runInterruptible(io) {
                    isRight(file, found).also { if (it) installer.install(file) else folder.deleteRecursively() }
                }
                if (!right) {
                    forgetInstall()
                    current.value = refused(found)
                }
                // Android's answer may have been faster than this line.
                current.update { if (it.step == UpdateStep.INSTALLING) it.copy(androidAsks = true) else it }
            } catch (e: IOException) {
                log.add("Update installation failed: ${e.javaClass.simpleName}")
                val full = folder.usableSpace < found.size
                onInstallResult(if (full) InstallResult.NO_SPACE else InstallResult.FAILED)
            }
        }
    }

    fun onInstallResult(result: InstallResult) {
        log.add("Update installation: $result")
        if (result == InstallResult.INSTALLED) return // the new version goes on from here
        scope.launch { forgetInstall() }
        val found = current.value.found ?: return
        current.value = UpdateState(
            UpdateStep.READY, found,
            problem = when (result) {
                InstallResult.BLOCKED -> UpdateProblem.NOT_ALLOWED
                InstallResult.NO_SPACE -> UpdateProblem.NO_SPACE
                InstallResult.FAILED -> UpdateProblem.NOT_INSTALLED
                else -> null
            },
        )
    }

    private suspend fun forgetInstall() = saved.save {
        it.remove(INSTALL_AT)
        it.remove(RADIO_WAS_ON)
    }

    /** Called once by the new version. True when the radio was on at the start of the installation. */
    suspend fun onReplaced(): Boolean {
        val values = saved.load()
        forgetInstall() // used once, even if this start fails
        runInterruptible(io) { folder.deleteRecursively() }
        val at = values[INSTALL_AT]?.let(Instant::ofEpochMilli) ?: return false
        val fresh = now() >= at && Duration.between(at, now()) < MARK_IS_GOOD_FOR
        return fresh && values[RADIO_WAS_ON] == true
    }

    /** One thing at a time. A tap ends a check that the driver does not see, but nothing that the driver started. */
    private fun takeOver(): Boolean {
        if (work?.isActive != true) return true
        if (quietCheck?.isActive != true) return false
        quietCheck?.cancel()
        return true
    }

    private fun start(block: suspend () -> Unit): Job = scope.launch { block() }.also { work = it }

    private companion object {
        const val QUIET_MS = 15 * 60_000L
        val MARK_IS_GOOD_FOR: Duration = Duration.ofMinutes(10)
        const val STEP = 100_000L
        val CHECKED_MS = longPreferencesKey("checkedMs")
        val CHECKED_BOOT = intPreferencesKey("checkedBoot")
        val FOUND = stringPreferencesKey("found")
        val INSTALL_AT = longPreferencesKey("installAt")
        val RADIO_WAS_ON = booleanPreferencesKey("radioWasOn")
    }
}
```

- [ ] **Step 4: Run them to see them pass**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.update.*"
```

Expected: `BUILD SUCCESSFUL`, 48 tests passed.

- [ ] **Step 5: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/update/ApkCheckTest.kt \
  app/src/test/kotlin/app/quranradio/update/UpdatesTest.kt \
  app/src/main/kotlin/app/quranradio/update/ApkInstaller.kt \
  app/src/main/kotlin/app/quranradio/update/ApkCheck.kt \
  app/src/main/kotlin/app/quranradio/update/Updates.kt
git commit -m "Add the rules of an update"
```

### Task 34: Installing, and a check at each Wi-Fi

Android installs, and always asks the driver first.
There is no silent installation, and this app does not try one.

| Moment | Who checks |
|---|---|
| The radio runs and the car gets a Wi-Fi | The radio's own network callback, at once and again when Android finds internet behind it |
| The app opens on a Wi-Fi | The app |
| The car starts and the radio does not | One job that Android holds until there is a Wi-Fi with internet. It is set even if a Wi-Fi is already there |
| The radio stops and this car start had no good check yet | The same one job |

The job is not periodic, does not survive a restart, and never sets itself again.
A failed job is therefore over: the next Wi-Fi with a running radio, the next opening of the app or the next car start tries again.
A check never uses mobile data, never downloads the app, and never delays or starts the radio.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/update/SessionInstaller.kt`
- Create: `app/src/main/kotlin/app/quranradio/update/UpdateJob.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/kotlin/app/quranradio/AppGraph.kt`
- Test: `app/src/test/kotlin/app/quranradio/update/InstallTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/update/UpdateJobTest.kt`
- Test: `app/src/test/kotlin/app/quranradio/TestApp.kt`
- Test: `app/src/test/kotlin/app/quranradio/ManifestTest.kt`

**Interfaces:**

- Consumes: `Updates`, `ApkCheck`, `ApkInstaller` (Task 33), the callback of `AndroidNetworkWatch` (7), `BootStart.withoutRadio` (14), the graph (26).
- Produces:

```kotlin
class SessionInstaller(context: Context) : ApkInstaller
class InstallReceiver : BroadcastReceiver()    // Android's answers
class ReplacedReceiver : BroadcastReceiver()   // the first start of a new version
class UpdateSchedule(context: Context) { fun once(); fun cancel() }
class UpdateJob : JobService()
class AppGraph(
    context: Context,
    testPlayer: StreamPlayer? = null,
    testSchedule: ScheduleSource? = null,
    testPictures: PictureSource? = null,
    updateRepository: String = BuildConfig.UPDATE_REPOSITORY,
)
// Added to AppGraph: updates: Updates? (null without a repository); suspend onAppReplaced()
```

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/kotlin/app/quranradio/update/InstallTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.app.job.JobScheduler
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import app.quranradio.boot.BootTrigger
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.testContext
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPackageInstaller

@Implements(PackageInstaller::class)
class ForbiddingInstaller : ShadowPackageInstaller() {
    @Implementation override fun createSession(params: PackageInstaller.SessionParams): Int =
        throw SecurityException("User restriction prevents installing")
}

@Implements(PackageInstaller::class)
class FullInstaller : ShadowPackageInstaller() {
    @Implementation override fun createSession(params: PackageInstaller.SessionParams): Int =
        throw IllegalStateException("Too many active sessions")
}

@Implements(PackageInstaller.Session::class)
class TakenBackSession : ShadowPackageInstaller.ShadowSession() {
    @Implementation override fun commit(statusReceiver: IntentSender) =
        throw SecurityException("commit not allowed after destruction")
}

/** The real app as it is now: no repository is set. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class InstallTest {
    private val context = testContext()
    private val app = shadowOf(context as Application)

    @Before fun goOffline() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
    }

    @Test fun withoutARepositoryThereIsNoUpdateAndNoJob() {
        assertNull(context.graph.updates)
        onMain {
            context.graph.load()
            context.graph.settings.update { it.copy(startWithCar = false) }
            context.graph.bootStart.onTrigger(BootTrigger.BOOT_COMPLETED)
        }
        assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
    }

    @Test fun androidsQuestionIsShownToTheDriver() {
        val question = Intent("example.QUESTION")
        InstallReceiver().onReceive(
            context,
            Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
                .putExtra(Intent.EXTRA_INTENT, question),
        )
        assertEquals("example.QUESTION", app.nextStartedActivity.action)
    }

    @Test fun androidsAnswersAreUnderstood() {
        assertEquals(
            listOf(
                InstallResult.INSTALLED, InstallResult.FAILED, InstallResult.BLOCKED, InstallResult.CANCELLED,
                InstallResult.FAILED, InstallResult.FAILED, InstallResult.NO_SPACE, InstallResult.FAILED,
            ),
            (0..7).map(InstallReceiver::resultOf),
        )
    }

    @Test fun theFileIsHandedToAndroidOnce() {
        val installer = SessionInstaller(context)
        val file = File(context.cacheDir, "a.apk").also { it.writeText("apk") }
        installer.install(file)
        installer.install(file) // the first session is given back
        assertEquals(1, context.packageManager.packageInstaller.mySessions.size)
        installer.abandon()
        assertTrue(context.packageManager.packageInstaller.mySessions.isEmpty())
    }

    private fun refused(): Throwable? {
        val file = File(context.cacheDir, "a.apk").also { it.writeText("apk") }
        return assertThrows(IOException::class.java) { SessionInstaller(context).install(file) }.cause
    }

    /** Android 9 answers both cases with an exception that would end the app and the radio with it. */
    @Test @Config(shadows = [ForbiddingInstaller::class])
    fun aCarThatForbidsInstallingIsAnOrdinaryFailure() = assertTrue(refused() is SecurityException)

    @Test @Config(shadows = [FullInstaller::class])
    fun tooManySessionsAreAnOrdinaryFailure() = assertTrue(refused() is IllegalStateException)

    @Test @Config(shadows = [TakenBackSession::class])
    fun aSessionThatIsTakenBackDuringTheCopyIsAnOrdinaryFailure() {
        assertTrue(refused() is SecurityException)
        assertTrue("nothing stays behind", context.packageManager.packageInstaller.mySessions.isEmpty())
    }

    @Test fun theNewVersionStartsNothingByItself() {
        ReplacedReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        onMain { context.graph.redrawWidgets().join() }
        assertTrue("App replaced" in onMain { context.graph.log.read() })
        assertNull(app.nextStartedService)
    }
}
```

Create `app/src/test/kotlin/app/quranradio/update/UpdateJobTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.Application
import android.app.job.JobScheduler
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo.DetailedState
import android.os.Looper
import app.quranradio.TestApp
import app.quranradio.boot.BootTrigger
import app.quranradio.graph
import app.quranradio.onMain
import app.quranradio.radio.RadioEvent
import app.quranradio.radio.StartKind
import app.quranradio.testContext
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

/** The app as it will be with a repository. No test reaches it: the car is offline. */
class UpdatingApp : TestApp() {
    override fun newGraph() = graph(updateRepository = "example/example")
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = UpdatingApp::class)
class UpdateJobTest {
    private val context = testContext()
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    @Before fun goOffline() {
        val connectivity = shadowOf(context.getSystemService(ConnectivityManager::class.java))
        connectivity.setDefaultNetworkActive(false)
        connectivity.setActiveNetworkInfo(null)
        onMain { context.graph.load() }
    }

    private fun jobs() = scheduler.allPendingJobs

    @Test fun aCarStartWithoutTheRadioLeavesOneJobThatNeedsWifi() {
        context.graph.settings.update { it.copy(startWithCar = false) }
        BootTrigger.entries.forEach { trigger -> onMain { context.graph.bootStart.onTrigger(trigger) } }
        val job = jobs().single()
        val network = job.requiredNetwork!!
        assertTrue(network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
        listOf(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .forEach { assertTrue(network.hasCapability(it)) }
        assertFalse("it ends with this car start", job.isPersisted)
        assertFalse("it cannot go round in circles", job.isPeriodic)
    }

    @Test fun theRunningRadioNeedsNoJobAndAStoppedOneLeavesIt() {
        onMain { context.graph.controller.play(StartKind.AUTOMATIC) }
        assertTrue(jobs().isEmpty())
        context.graph.controller.stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, jobs().size)
        onMain { context.graph.controller.play(StartKind.DRIVER) }
        assertTrue("the radio listens itself again", jobs().isEmpty())
        context.graph.controller.stop()
    }

    /** Android starts the job at once then. Without it, nobody would check in this car start. */
    @Test fun aWifiThatIsAlreadyThereNeedsTheJobToo() {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(connectivity).setDefaultNetworkActive(true)
        shadowOf(connectivity).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, true))
        val wifi = ShadowNetworkCapabilities.newInstance()
        shadowOf(wifi).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, wifi)
        context.graph.settings.update { it.copy(startWithCar = false) }
        onMain { context.graph.bootStart.onTrigger(BootTrigger.BOOT_COMPLETED) }
        assertEquals(1, jobs().size)
    }

    /** Without a network the job can only fail, which is what this test needs. */
    @Test fun theJobStartsNoServiceAndIsNotRepeated() {
        val app = shadowOf(context as Application)
        app.clearStartedServices()
        val service = Robolectric.buildService(UpdateJob::class.java).create()
        val params = org.robolectric.util.ReflectionHelpers.newInstance(android.app.job.JobParameters::class.java)
        assertTrue("it goes on in the background", service.get().onStartJob(params))
        onMain { context.graph.load() }
        val finished = shadowOf(service.get())
        assertTrue(finished.isJobFinished && !finished.isRescheduleNeeded)
        assertNull(app.nextStartedService)
        assertNull(app.nextStartedActivity)
        assertTrue(jobs().isEmpty())
    }

    /** Sound comes first: a check that never ends does not hold the radio back. */
    @Test fun theRadioStartsWithoutWaitingForACheck() {
        onMain { context.graph.controller.play(StartKind.AUTOMATIC) }
        context.graph.updates!!.checkByItself { Thread.sleep(60_000); throw IOException() }
        context.graph.controller.dispatch(RadioEvent.NetworkAvailable)
        assertEquals(listOf("connect"), (context as UpdatingApp).player.calls)
        context.graph.controller.stop()
    }
}
```

In `app/src/test/kotlin/app/quranradio/TestApp.kt` replace

```kotlin
    override fun newGraph() =
        AppGraph(this, player, { throw IOException("no internet") }, { throw IOException("no internet") })
```

with

```kotlin
    protected fun graph(updateRepository: String) = AppGraph(
        this, player, { throw IOException("no internet") }, { throw IOException("no internet") }, updateRepository,
    )

    override fun newGraph() = graph(updateRepository = "")
```

In `app/src/test/kotlin/app/quranradio/ManifestTest.kt` replace

```kotlin
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
```

with

```kotlin
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.REQUEST_INSTALL_PACKAGES,
```

- [ ] **Step 2: Run them to see them fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.update.*"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'SessionInstaller'` among the errors.

- [ ] **Step 3: Write the installer and the job**

Create `app/src/main/kotlin/app/quranradio/update/SessionInstaller.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import app.quranradio.graph
import app.quranradio.holdWhile
import java.io.File
import java.io.IOException

/** Android always asks the driver. There is no silent installation, and this app does not try one. */
class SessionInstaller(private val context: Context) : ApkInstaller {
    private val installer = context.packageManager.packageInstaller

    override val allowed get() = context.packageManager.canRequestPackageInstalls()

    override fun install(file: File) = try {
        abandon()
        handOver(file)
    } catch (e: SecurityException) { // installing is forbidden, or the session ended in the meantime
        throw IOException("Android refused the session", e)
    } catch (e: IllegalStateException) { // too many sessions, or one that is not ready
        throw IOException("Android refused the session", e)
    }

    private fun handOver(file: File) {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        val id = installer.createSession(params)
        var asked = false
        try {
            installer.openSession(id).use { session ->
                session.openWrite("quran-radio.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                session.commit(answer(id).intentSender)
                asked = true
            }
        } finally {
            if (!asked) abandon() // a half copy would keep its space
        }
    }

    override fun abandon() = installer.mySessions.forEach {
        try {
            installer.abandonSession(it.sessionId)
        } catch (_: SecurityException) { // it ended in the meantime
        }
    }

    /** Android writes its answer into this intent, so it must be mutable. It can reach only our own receiver. */
    private fun answer(id: Int) = PendingIntent.getBroadcast(
        context, id, Intent(context, InstallReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
    )
}

/** Android's answers about an installation. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        holdWhile(context.graph) { updates?.onInstallResult(resultOf(status)) }
    }

    internal companion object {
        fun resultOf(status: Int) = when (status) {
            PackageInstaller.STATUS_SUCCESS -> InstallResult.INSTALLED
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallResult.CANCELLED
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallResult.BLOCKED
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallResult.NO_SPACE
            else -> InstallResult.FAILED // a conflict, a wrong file, or a file for another car
        }
    }
}

/** Runs once in the new version. The widgets still show what the old one drew. */
class ReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) holdWhile(context.graph) { onAppReplaced() }
    }
}
```

Create `app/src/main/kotlin/app/quranradio/update/UpdateJob.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import app.quranradio.graph
import kotlinx.coroutines.Job

/**
 * One check for a car start in which the radio does not run. Android waits for the Wi-Fi, not this app.
 * The job is not repeated and does not survive a restart of the car, so it can never go round in circles.
 */
class UpdateSchedule(private val context: Context) {
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    fun once() {
        if (scheduler.getPendingJob(ID) != null) return
        val wifi = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        scheduler.schedule(
            JobInfo.Builder(ID, ComponentName(context, UpdateJob::class.java)).setRequiredNetwork(wifi).build()
        )
    }

    fun cancel() = scheduler.cancel(ID)

    companion object {
        const val ID = 1
    }
}

/** Reads update.json on the Wi-Fi that Android gives it, and ends. It never touches the radio. */
class UpdateJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val graph = applicationContext.graph
        val updates = graph.updates ?: return false
        work = graph.whenLoaded {
            params.network?.let { wifi -> updates.checkByItself { wifi.openConnection(it) }?.join() }
            jobFinished(params, false) // also after a failure: the next Wi-Fi or the next car start tries again
        }
        return true
    }

    /** The Wi-Fi went away in the middle, so this one check is still owed. */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}
```

- [ ] **Step 4: Add the permission, the service and the two receivers**

In `app/src/main/AndroidManifest.xml` replace

```xml
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
```

with

```xml
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <!-- For updates, which the driver starts and Android confirms. -->
    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
```

In `app/src/main/AndroidManifest.xml` replace

```xml
        </receiver>
    </application>
```

with

```xml
        </receiver>

        <!-- The check for updates, which Android starts on Wi-Fi. -->
        <service
            android:name=".update.UpdateJob"
            android:exported="true"
            android:permission="android.permission.BIND_JOB_SERVICE" />

        <!-- What Android says about an installation. -->
        <receiver
            android:name=".update.InstallReceiver"
            android:exported="false" />

        <receiver
            android:name=".update.ReplacedReceiver"
            android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>
    </application>
```

- [ ] **Step 5: Connect them in the graph**

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
import android.net.ConnectivityManager
```

with

```kotlin
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
import app.quranradio.text.RadioTexts
```

with

```kotlin
import app.quranradio.text.RadioTexts
import app.quranradio.update.ApkCheck
import app.quranradio.update.SessionInstaller
import app.quranradio.update.UpdateApi
import app.quranradio.update.UpdateSchedule
import app.quranradio.update.Updates
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
    testPictures: PictureSource? = null,
```

with

```kotlin
    testPictures: PictureSource? = null,
    updateRepository: String = BuildConfig.UPDATE_REPOSITORY,
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
        network = AndroidNetworkWatch(connectivity, handler, onWifi = {}, ::emit),
```

with

```kotlin
        network = AndroidNetworkWatch(connectivity, handler, ::checkForUpdate, ::emit),
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
        withoutRadio = {},
        startRadio = { RadioService.play(context, StartKind.AUTOMATIC) },
    )
```

with

```kotlin
        withoutRadio = ::checkOnceOnWifi,
        startRadio = { RadioService.play(context, StartKind.AUTOMATIC) },
    )

    /** Null while no repository is set in gradle.properties. */
    val updates: Updates? = updateRepository.ifEmpty { null }?.let { repository ->
        Updates(
            source = UpdateApi(UpdateApi.releasesOf(repository), usage::addBytes),
            folder = File(cache, "update"),
            saved = savedValues(context, "update"),
            scope = scope,
            installedVersion = BuildConfig.VERSION_CODE.toLong(),
            now = clocks.now,
            elapsedMs = clocks.elapsedMs,
            bootCount = { RadioStore.bootCount(context.contentResolver) },
            radioIsOn = { controller.state.value.wanted },
            isRight = ApkCheck(context)::isRight,
            installer = SessionInstaller(context),
            log = log,
        )
    }

    private val updateSchedule = UpdateSchedule(context)

    /** On this Wi-Fi and on nothing else. */
    private fun checkForUpdate(wifi: Network) {
        updates?.checkByItself { wifi.openConnection(it) }
    }

    private fun currentWifi(): Network? = connectivity.activeNetwork?.takeIf {
        connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    /** While the radio does not run, nobody here hears of Wi-Fi, so Android runs the job: at once if it is there. */
    private fun checkOnceOnWifi() {
        if (updates != null && !updates.checkedSinceBoot()) updateSchedule.once()
    }
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin

    fun redrawWidgets(): Job = whenLoaded { widgets.redraw() }
```

with

```kotlin

    /** A new version runs for the first time. The radio goes on if it was on. */
    suspend fun onAppReplaced() {
        log.add("App replaced, version ${BuildConfig.VERSION_NAME}")
        widgets.redraw()
        if (updates?.onReplaced() == true) RadioService.play(context, StartKind.AUTOMATIC)
    }

    fun redrawWidgets(): Job = whenLoaded { widgets.redraw() }
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
            launch { position.load() }
```

with

```kotlin
            launch { position.load() }
            updates?.let { launch { it.load() } }
```

In `app/src/main/kotlin/app/quranradio/AppGraph.kt` replace

```kotlin
            controller.state.map { it.wanted }.distinctUntilChanged().collect { if (it) position.readLast() }
```

with

```kotlin
            controller.state.map { it.wanted }.distinctUntilChanged().collect { if (it) position.readLast() }
        }
        scope.launch { screenOpen.collect { open -> if (open) currentWifi()?.let(::checkForUpdate) } }
        scope.launch {
            // The running radio hears of each Wi-Fi itself. When it ends, the job takes over.
            controller.state.map { it.wanted }.distinctUntilChanged().drop(1)
                .collect { on -> if (on) updateSchedule.cancel() else checkOnceOnWifi() }
```

- [ ] **Step 6: Run all tests to see them pass**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, 526 tests passed.

- [ ] **Step 7: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/update/InstallTest.kt \
  app/src/test/kotlin/app/quranradio/update/UpdateJobTest.kt \
  app/src/test/kotlin/app/quranradio/TestApp.kt \
  app/src/test/kotlin/app/quranradio/ManifestTest.kt \
  app/src/main/kotlin/app/quranradio/update/SessionInstaller.kt \
  app/src/main/kotlin/app/quranradio/update/UpdateJob.kt \
  app/src/main/AndroidManifest.xml \
  app/src/main/kotlin/app/quranradio/AppGraph.kt
git commit -m "Check for updates on Wi-Fi and install them"
```

### Task 35: The update on the About page

One card and one button, by state.
Nothing pops up: the settings row "About" says "Update available", and that is all.

**Files:**

- Create: `app/src/main/kotlin/app/quranradio/ui/UpdateModel.kt`
- Modify: `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt`
- Test: `app/src/test/kotlin/app/quranradio/ui/UpdateModelTest.kt`

**Interfaces:**

- Consumes: `UpdateState` (Task 33), `UpdateCard`, `AboutScreen` (30), `AppGraph.updates` (34).
- Produces:

```kotlin
fun updateCard(state: UpdateState?, version: String, texts: RadioTexts): UpdateCard   // null: only the version
class UpdateViewModel(updates: Updates?) : ViewModel()
```

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/app/quranradio/ui/UpdateModelTest.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import android.app.Application
import app.quranradio.settings.AppLanguage
import app.quranradio.testContext
import app.quranradio.text.RadioTexts
import app.quranradio.update.UpdateManifest
import app.quranradio.update.UpdateProblem
import app.quranradio.update.UpdateState
import app.quranradio.update.UpdateStep
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class UpdateModelTest {
    private val found = UpdateManifest(12, "1.2", 28, 6_100_000, "", "Better sound", "صوت أفضل")

    private fun texts(language: AppLanguage) = RadioTexts.of(testContext(), language, ZoneId.of("Asia/Riyadh"))

    private fun card(step: UpdateStep, problem: UpdateProblem? = null, language: AppLanguage = AppLanguage.ENGLISH) =
        updateCard(UpdateState(step, found, 3_700_000, problem), "1.1", texts(language))

    @Test fun theCardFollowsTheState() {
        mapOf(
            UpdateStep.CURRENT to listOf("Up to date", "Version 1.1", UpdateTap.CHECK),
            UpdateStep.AVAILABLE to listOf("Update 1.2 available", "6 MB from GitHub", UpdateTap.DOWNLOAD),
            UpdateStep.DOWNLOADING to listOf("Downloading 1.2", "3.7 of 6 MB", UpdateTap.CANCEL),
            UpdateStep.READY to listOf("Version 1.2 is ready", "Install when parked", UpdateTap.INSTALL),
            UpdateStep.INSTALLING to listOf("Installing 1.2", null, null),
        ).forEach { (step, words) -> assertEquals(words, card(step).let { listOf(it.title, it.line, it.tap) }) }
        assertEquals(0.6f, card(UpdateStep.DOWNLOADING).progress!!, 0.01f)
        assertNull("nothing to tap while it checks", card(UpdateStep.CHECKING).tap)
    }

    /** While the file is handed over there is nothing to take back yet. */
    @Test fun anInstallationCanBeCancelledOnceAndroidAsks() {
        val card = updateCard(UpdateState(UpdateStep.INSTALLING, found, androidAsks = true), "1.1", texts(AppLanguage.ENGLISH))
        assertEquals("Confirm on the car's screen", card.line)
        assertEquals(UpdateTap.CANCEL, card.tap)
    }

    /** The same file would be wrong again, so the only way on is a new manifest. */
    @Test fun afterAWrongFileTheDriverChecksAgain() =
        assertEquals(UpdateTap.CHECK, card(UpdateStep.AVAILABLE, UpdateProblem.WRONG_FILE).tap)

    @Test fun theArabicWordsAreThoseOfTheDrawing() {
        fun words(step: UpdateStep) = card(step, language = AppLanguage.ARABIC).let { listOf(it.title, it.line) }
        assertEquals(listOf("التطبيق محدّث", "الإصدار 1.1"), words(UpdateStep.CURRENT))
        assertEquals(listOf("يتوفر تحديث 1.2", "6 م.ب من GitHub"), words(UpdateStep.AVAILABLE))
        assertEquals(listOf("جارٍ تنزيل 1.2", "3.7 من 6 م.ب"), words(UpdateStep.DOWNLOADING))
        assertEquals(listOf("الإصدار 1.2 جاهز", "ثبّت التحديث والسيارة متوقفة"), words(UpdateStep.READY))
        assertEquals("صوت أفضل", card(UpdateStep.READY, language = AppLanguage.ARABIC).notes)
    }

    @Test fun withoutARepositoryOnlyTheVersionIsShown() {
        val card = updateCard(null, "1.1", texts(AppLanguage.ENGLISH))
        assertEquals("Version 1.1", card.title)
        assertNull(card.line)
        assertNull(card.tap)
    }

    @Test fun everyProblemIsSaidInWords() {
        fun line(step: UpdateStep, problem: UpdateProblem) = card(step, problem).line
        assertEquals("Check the internet connection", line(UpdateStep.CURRENT, UpdateProblem.NO_ANSWER))
        assertEquals("The download did not finish", line(UpdateStep.AVAILABLE, UpdateProblem.DOWNLOAD_BROKE))
        assertEquals("The file was not right and was deleted", line(UpdateStep.AVAILABLE, UpdateProblem.WRONG_FILE))
        assertEquals("Not enough space in the car", line(UpdateStep.READY, UpdateProblem.NO_SPACE))
        assertEquals("The car refused the file", line(UpdateStep.READY, UpdateProblem.NOT_INSTALLED))
        assertTrue("with the way to allow it", card(UpdateStep.READY, UpdateProblem.NOT_ALLOWED).showHelp)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

```shell
./gradlew :app:testDebugUnitTest --tests "app.quranradio.ui.UpdateModelTest"
```

Expected: FAILED at `:app:compileDebugUnitTestKotlin`, with `Unresolved reference 'updateCard'` among the errors.

- [ ] **Step 3: Write the model**

Create `app/src/main/kotlin/app/quranradio/ui/UpdateModel.kt`:

```kotlin
// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.lifecycle.ViewModel
import app.quranradio.R
import app.quranradio.text.RadioTexts
import app.quranradio.update.UpdateProblem
import app.quranradio.update.UpdateState
import app.quranradio.update.UpdateStep
import app.quranradio.update.Updates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Without a repository `state` is null, and the card shows only the version. */
fun updateCard(state: UpdateState?, version: String, texts: RadioTexts): UpdateCard {
    val installed = texts.format(R.string.version, version)
    val new = state?.found?.versionName.orEmpty()
    val problem = state?.problem
    fun card(title: String, line: String?, tap: UpdateTap?, strong: Boolean = false, progress: Float? = null) = UpdateCard(
        title, line,
        notes = state?.found?.let { if (texts.rightToLeft) it.notesArabic else it.notesEnglish }?.ifBlank { null },
        progress = progress, tap = tap, strong = strong, showHelp = problem == UpdateProblem.NOT_ALLOWED,
    )
    if (problem == UpdateProblem.NO_ANSWER) {
        return card(texts[R.string.check_failed], texts[R.string.check_internet], UpdateTap.CHECK)
    }
    return when (state?.step) {
        null -> card(installed, null, null)
        UpdateStep.NEVER_CHECKED -> card(installed, texts[R.string.never_checked], UpdateTap.CHECK)
        UpdateStep.CURRENT -> card(texts[R.string.up_to_date], installed, UpdateTap.CHECK)
        UpdateStep.CHECKING -> card(texts[R.string.checking], installed, null)
        UpdateStep.AVAILABLE -> card(
            texts.format(if (problem == UpdateProblem.WRONG_FILE) R.string.file_refused else R.string.update_to, new),
            when (problem) {
                UpdateProblem.DOWNLOAD_BROKE -> texts[R.string.download_broke]
                UpdateProblem.WRONG_FILE -> texts[R.string.file_deleted]
                UpdateProblem.NO_SPACE -> texts[R.string.no_space]
                else -> texts.format(R.string.from_github, texts.data(state.found!!.size))
            },
            // The same file would be wrong again. A new check may find a corrected release.
            if (problem == UpdateProblem.WRONG_FILE) UpdateTap.CHECK else UpdateTap.DOWNLOAD,
            strong = problem != UpdateProblem.WRONG_FILE,
        )
        UpdateStep.DOWNLOADING -> card(
            texts.format(R.string.downloading, new), texts.progress(state.bytes, state.found!!.size), UpdateTap.CANCEL,
            progress = state.bytes.toFloat() / state.found.size,
        )
        UpdateStep.READY -> card(
            texts.format(if (problem == null) R.string.update_ready else R.string.not_installed, new),
            texts[
                when (problem) {
                    UpdateProblem.NOT_ALLOWED -> R.string.car_blocks_installing
                    UpdateProblem.NO_SPACE -> R.string.no_space
                    UpdateProblem.NOT_INSTALLED -> R.string.car_refused
                    else -> R.string.install_when_parked
                }
            ],
            UpdateTap.INSTALL, strong = true,
        )
        UpdateStep.INSTALLING -> card(
            texts.format(R.string.installing, new), texts[R.string.confirm_on_screen].takeIf { state.androidAsks },
            UpdateTap.CANCEL.takeIf { state.androidAsks },
        )
    }
}

/** `updates` is null while no repository is set. */
class UpdateViewModel(private val updates: Updates?) : ViewModel() {
    val uiState: StateFlow<UpdateState?> = updates?.state ?: MutableStateFlow(null)

    fun onTap(tap: UpdateTap) {
        when (tap) {
            UpdateTap.CHECK -> updates?.checkNow()
            UpdateTap.DOWNLOAD -> updates?.download()
            UpdateTap.CANCEL -> updates?.cancel()
            UpdateTap.INSTALL -> updates?.install()
        }
    }
}
```

- [ ] **Step 4: Connect it in the activity**

In `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt` replace

```kotlin
import app.quranradio.BuildConfig
import app.quranradio.R
```

with

```kotlin
import app.quranradio.BuildConfig
```

In `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt` replace

```kotlin
import kotlinx.coroutines.flow.flowOf
```

with

```kotlin
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
```

In `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt` replace

```kotlin
                updateAvailable = flowOf(false),
```

with

```kotlin
                updateAvailable = graph.updates?.state?.map { it.found != null } ?: flowOf(false),
```

In `app/src/main/kotlin/app/quranradio/ui/MainActivity.kt` replace

```kotlin
        model: AboutViewModel = viewModel { AboutViewModel(graph.position.position, graph.log, graph::openLicence) },
    ) {
        val lastPosition = model.position.collectAsStateWithLifecycle().value?.at
        val texts = LocalTexts.current
        val card = remember(texts) {
            val version = texts.format(R.string.version, BuildConfig.VERSION_NAME)
            UpdateCard(version, null, null, null, tap = null, strong = false, showHelp = false)
        }
        val actions = AboutActions(
            tapUpdate = {},
```

with

```kotlin
        model: AboutViewModel = viewModel { AboutViewModel(graph.position.position, graph.log, graph::openLicence) },
        update: UpdateViewModel = viewModel { UpdateViewModel(graph.updates) },
    ) {
        val lastPosition = model.position.collectAsStateWithLifecycle().value?.at
        val state = update.uiState.collectAsStateWithLifecycle().value
        val texts = LocalTexts.current
        val card = remember(state, texts) { updateCard(state, BuildConfig.VERSION_NAME, texts) }
        val actions = AboutActions(
            tapUpdate = update::onTap,
```

- [ ] **Step 5: Run all tests to see them pass**

```shell
./gradlew :app:testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, 532 tests passed.

- [ ] **Step 6: Commit**

```shell
git add \
  app/src/test/kotlin/app/quranradio/ui/UpdateModelTest.kt \
  app/src/main/kotlin/app/quranradio/ui/UpdateModel.kt \
  app/src/main/kotlin/app/quranradio/ui/MainActivity.kt
git commit -m "Show updates on the About page"
```

## Phase 9: checks

At the end the app is checked in the car and ready for the user to accept.

### Task 36: Checks before the car

Every check here runs on this computer.

**Files:**

- None

**Interfaces:**

- Consumes: The whole app.
- Produces:

```text
// A signed app that passed every automatic check
```

- [ ] **Step 1: Run every test, the pictures, Android's own code check, and the release build**

```shell
./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintDebug :app:assembleRelease
```

Expected: `BUILD SUCCESSFUL`, 532 tests passed, no message that a test tried to reach the internet, and the size of the APK in bytes, about 3.9 million.
Lint reports no error and 14 warnings:

| Warning | Why it stays |
|---|---|
| `setExact` needs a right | Only on newer Android versions. Android 9 needs none |
| A constant of API 29, `targetCellWidth` and `targetCellHeight` | Android 9 ignores them |
| Language packs of the Play Store, `allowBackup` | The app is in no store and has no backup |
| A receiver for protected broadcasts | `PrayerReceiver` is not exported |
| Free space, a shorter form from the KTX library | A matter of taste |

- [ ] **Step 2: Check that the source holds only the known addresses**

The addresses that the streams lead to carry tokens and must never be written down.

```shell
grep -rhoE 'https?://[a-zA-Z0-9./_-]+' app/src/main/kotlin | sort -u
```

Expected: Four lines: the schedule service, GitHub, the relay and the official stream.
The addresses of the pictures come from the schedule and are not in the source.

- [ ] **Step 3: Check that nothing keeps the screen on or polls, and that there is one alarm and one job only**

```shell
grep -rnE 'AlarmManager|JobScheduler|WorkManager|FLAG_KEEP_SCREEN_ON|keepScreenOn|newWakeLock|SYSTEM_ALERT_WINDOW' app/src/main | cut -d: -f1 | sort -u
grep -rnE 'RTC_WAKEUP|ELAPSED_REALTIME|setPeriodic|setPersisted' app/src/main || echo 'none' 
```

Expected: Two files, `app/src/main/kotlin/app/quranradio/update/UpdateJob.kt` and `app/src/main/kotlin/app/quranradio/widget/PrayerAlarm.kt`, and then `none`.

- [ ] **Step 4: Check that nothing came in from DiPlay**

Nothing in this app is copied from DiPlay.
The names of its three builds are observed facts, and the only trace of it.

```shell
grep -rnE 'shilapi|xcertplay|shihab' app/src
```

Expected: Four lines and no more: the set `DIPLAY` in `SessionWatch.kt`, and the three names in `SessionWatchTest.kt`.

- [ ] **Step 5: Check that every source file names its licence**

```shell
git ls-files | grep -E '\.(kt|kts|xml|toml|properties|sh|py)$' | grep -v '^gradle/wrapper/' | xargs grep -L 'SPDX-License-Identifier: GPL-3.0-only' || true
```

Expected: No output.

### Task 37: Second car check

**Needs the user's go-ahead.**
**Another session owns the car.**
Ask the user first, and agree with that session who runs ADB.
Do checks 4 to 13 and 16 to 18 while parked.
Checks 14 and 15 are ordinary drives, and check 21 needs the car switched off, with a passenger or afterwards by reading the log.

**Files:**

- Modify: `docs/car-checks.md`

**Interfaces:**

- Consumes: The signed app from Task 36.
- Produces:

```text
docs/car-checks.md   // the remaining results
```

- [ ] **Step 1: Install the app over the first one**

The settings and the access stay.

```shell
adb install -r app/build/outputs/apk/release/app-release.apk
```

Expected: `Success`.
`INSTALL_FAILED_UPDATE_INCOMPATIBLE` means another key was used: stop and tell the user.

- [ ] **Step 2: Check 4, prompts**

Start directions on the iPhone with the radio on.
The log shows `Voices: call or assistant false, guidance true` at the prompt and `guidance false` shortly after it.
If `false` comes only after 30 s or never, the stream stays open: note it, the 30 s rule covers it.

- [ ] **Step 3: Check 5, calls and Siri**

Ask Siri something, then take a call.
The radio is silent for both, and comes back.
Then let the phone ring for more than 30 s before the call is taken, once with directions running on the iPhone.
The radio must stay silent all the time.
A ringtone that arrives with the usage of a navigation voice is taken as directions, and those are ignored after 30 s.
The log tells which it was: `Voices:` lines, and `Sound:` lines with the audio mode.
Do it with DiPlay's KX11 call mode on and off.
During the call read the audio mode as well.

```shell
adb shell dumpsys audio | grep -iE 'mode|usage=' | head -20
```

If the car reports a mode other than normal when no call runs, the radio would wait for ever after a tap: note it and tell the user, see [Decisions](#decisions-where-the-spec-left-room), row 3.

- [ ] **Step 4: Check 6, pausing CarPlay**

Play CarPlay music, then tap Play in the app.
The music stops within 3 s and the radio starts.
If the app says "Pause CarPlay music first", a second tap must start the radio.

- [ ] **Step 5: Check 7, coming back**

With the radio on, start CarPlay music, let two songs change by themselves, then pause.
The radio stays silent between the songs and comes back 5 s after the pause.
Repeat with a call during the music: the radio must not start during the call.
Then do these three, each after CarPlay music was paused, and read the newest `Sound:` line in the log each time.

| Try | What should happen |
|---|---|
| Wait 30 s with everything quiet | `music false`, and the radio plays. If it says `music true` while nobody plays, CarPlay sends silent sound all the time, and the radio would wait for ever |
| Start the car's own FM radio within the 5 s | `music true`, and the radio waits. If it says `music false`, the FM radio goes past Android's mixer and the two play together |
| Start another music app on the car within the 5 s | `music true` or `other app playing true`, and the radio waits |

- [ ] **Step 6: Check 11, widgets**

Place all three widgets, resize them, and use Play and Stop.
The countdown of "Prayer times" runs in seconds, and the next prayer takes its place when it reaches zero, also with the radio stopped.
Note which digits it uses: the home screen writes them in the car's language.
Leave it over midnight once, and look at the date and the times in the morning.
Check "Waiting for CarPlay music to end" with Play.
Then restart the car and see whether `Boot trigger WIDGET_UPDATE` appears.

- [ ] **Step 7: Check 12, sizes**

Read the text from the driver's seat and tap every button.
Read the density with these commands.

```shell
adb shell wm size
adb shell wm density
```

- [ ] **Step 8: Check 13, position and dates**

Tap "Show prayer times" under the open sky and allow the location.
Times appear within 60 s.
The Hijri date matches the broadcaster's site, or differs by one day at most.

- [ ] **Step 9: Check 15, day and night**

Drive through a tunnel with the radio playing, once with the app open and once on the home screen with the widgets.

| Where | What should happen |
|---|---|
| App open, setting "Same as the car" | The colours change at once, on the same page, and the sound goes on without a gap |
| App in the background | The new colours are there when it is opened again |
| Home screen, radio playing | The widgets change with the car |
| Home screen, radio stopped for a while | The widgets change, or do so at their next update: note which |

Look at it at night as well: there is no white flash when the app opens.
With a fixed "Light" or "Dark" the first moment can still have the car's colour.

- [ ] **Step 10: Check 16, picture**

The main screen shows the picture of the programme on the car's internet, and the text moves over when there is none.
Tap "Today" and "Settings": it is on neither.

- [ ] **Step 11: Check 17, what the app costs**

These commands only read.
Run them in each of the four states: stopped for 5 minutes, playing with the screen closed, playing with the main screen open, and waiting for CarPlay music.

```shell
adb shell dumpsys meminfo app.quranradio | grep -E 'TOTAL|App Summary' -A 1
adb shell top -b -n 6 -d 10 | grep app.quranradio
adb shell dumpsys activity services app.quranradio
adb shell dumpsys alarm | grep -A 3 app.quranradio
adb shell dumpsys jobscheduler app.quranradio
adb shell dumpsys power | grep -iE 'quran|exoplayer'
```

`top` counts one core as 100 %.
The first start is measured after the process ended by itself or after a restart of the car.

```shell
adb shell am start -W -n app.quranradio/.ui.MainActivity
```

| State | Budget |
|---|---|
| Stopped | No service, no wake lock, no process work. At most the one alarm of the prayer widget and the one job |
| Playing, screen closed | At most 3 % of one core, at most 80 MB of memory (PSS) |
| Playing, screen open | At most 6 % between two refreshes |
| Waiting | No player, no wake lock of the player |
| First start | `TotalTime` at most 1,500 ms |

Then let the radio play for an hour and read `dumpsys meminfo` every 10 minutes.
The number may go up and down, but it does not grow steadily.
Write every number into the results, also the bad ones.

- [ ] **Step 12: Check 21, the car is off and its computer stays on**

Nobody knows yet whether the car's computer goes on for a while after the car is switched off.
A radio that plays then costs battery and data, and nobody hears it.
Keep a Wi-Fi in reach, and connect to the car over it before it is switched off.
Do it twice: once with the radio playing, and once while it waits for CarPlay music.
Switch the car off, close it, wait 10 minutes, and read this from outside.

```shell
adb shell dumpsys power | grep -iE 'mWakefulness=|quran|exoplayer'
adb shell dumpsys activity services app.quranradio
adb shell dumpsys media.audio_flinger | grep -i standby
adb shell cat /proc/uptime
```

Then read the event log for the same 10 minutes.

| What is seen | What follows |
|---|---|
| No answer, and later `/proc/uptime` or the log shows a gap | The computer slept or went off. Nothing to do |
| It answers, and the log has `Still playing` for each minute | The radio plays for nobody. Tell the user the numbers and what the car reports at that moment. The reaction is decided then, not before |
| It answers, the radio waits, and only its service is there | It costs next to nothing. Note how long the computer stays on |
| It answers, the radio waits, and `ExoPlayer` holds a lock | A fault of the app: find it before anything else |

Do not build a reaction on a guess.
Note everything that changes when the car is switched off: the network, the screen, the audio mode, the session of CarPlay.

- [ ] **Step 13: Check 18, the screen comes to the front**

Turn the car off and on with "Start with the car" switched on.
The radio starts, and at the latest 12 s later its main screen is in front.

- [ ] **Step 14: Check 14, a long drive**

Drive for at least an hour.
The event log has a line `Still playing` for each minute.
If the screen freezes, note the time, read the event log for that minute and look for missing lines, then switch off "Start with the car" and compare the next drives.

- [ ] **Step 15: Repeat any check from Task 17 that was not done**

Write all results into `docs/car-checks.md`.

- [ ] **Step 16: Act on a failed check only as this table says**

| Failed check | What to change |
|---|---|
| 4 | Nothing. The 30 s rule covers it. |
| 5 | Find what `dumpsys audio` reports during the call, and add that usage to `AndroidVoiceWatch.read` with a test in `VoiceWatchTest`. |
| 5, the radio plays over a phone that rings longer than 30 s | Tell the user. If the log shows mode 1 while it rings, let that mode count as a call during directions too, with a test. If the mode stays 0, a ringtone cannot be told from directions: the choice is then a longer `GUIDANCE_LIMIT_MS`. |
| 6 | Nothing. The driver sees the message, and the second tap wins. |
| 7, it returns between songs | Raise `COME_BACK_MS` in `RadioMachine.kt`, and the times in `YieldTest`. |
| 7, `music true` without any sound | Tell the user. The radio then needs a tap after CarPlay music. A rule for silent sound is written only from what the log shows. |
| 7, it plays over the car's FM radio | Nothing in the code can hear it. Stop the radio before switching to FM. |
| 7, it returns during a call | Switch "Resume after CarPlay music" off in the car, then add a rule as for check 5. |
| 11 | Change the constants that end in `_FROM_DP` in `WidgetPublisher.kt`, or the sizes in `widget_styles.xml`. |
| 12 | Change the sizes in `HomeSizes.kt` and `HomeScreen.kt`. `HomeScreenTest` and `HomeSizesTest` must still pass, and the pictures are saved again. |
| 13 | Nothing. The detail stays hidden. |
| 15, the app does not follow the car | Nothing. The driver chooses "Light" or "Dark" in the settings. |
| 15, the widgets follow late | Nothing. The next update brings the colours, or the driver chooses a fixed look. |
| 16 | Nothing. The space stays free for the text. |
| 17, only the first start is slow | Do Task 38. |
| 17, another number is too high | Tell the user the number, and look for the cause before changing anything. |

- [ ] **Step 17: Commit**

```shell
git add \
  docs/car-checks.md
git commit -m "Record the second car check"
```

- [ ] **Step 18: Ask the user before merging**

The merge goes into `main`, always with `--no-ff`, from the main checkout.
Do not push: the first push is a step of [Task 39](#task-39-release-tools).

```shell
git merge --no-ff radio-app -m "Add the Quran Radio app"
```

### Task 38: Optional: a start profile of our own

**Do this only if check 17 measured more than 1.5 s for the first start.**
The libraries already bring their profiles, and `ProfileInstaller` installs them.
A profile of our own lets Android prepare our start as well.
It needs a phone or an emulator with Android 13 or later, or a rooted one from Android 9, and never the car.

**Files:**

- None

**Interfaces:**

- Consumes: The app from Task 36.
- Produces:

```text
app/src/main/baseline-prof.txt   // the classes and methods of the first start, which the build puts into the APK
```

- [ ] **Step 1: Read the current guide first**

The plugin and its versions change often, so none is fixed here: [Create Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/create-baselineprofile).
Add its generator module on this branch only, and keep it out of `:app`.

- [ ] **Step 2: Record one journey: open the app and wait for the main screen**

Take only this journey, so the profile stays small.

- [ ] **Step 3: Compare before and after in the car**

Use `adb shell am start -W` as in check 17, five times each, with a restart between them.
Keep the profile only if the middle value is at least 0.2 s better.
Otherwise remove everything from this task.

## Phase 10: releases

At the end the first version is public, and the car can update itself from it.

**This phase needs the public repository `amryadam/quran-radio`.**

| Part of it | What is in it |
|---|---|
| Code | Everything, under GPL-3.0. A tag for each version |
| Releases | One for each tag, with only `quran-radio.apk` and `update.json` |

The plan first had a second repository for the app alone, from the time when the code was going to be private.
The user decided on 24 December 2026 for one.

### Task 39: Release tools

One script builds and packs, and never publishes.
A second one publishes, and only a person runs it.

A public tag cannot be taken back, so everything that can fail comes before it:

1. `tools/release.sh build` checks, tests and builds this commit.
2. The user tags that commit, which is already the tip of `main` on GitHub, and pushes only the tag.
3. `tools/release.sh pack` checks that the public tag is on the commit of that build, and packs exactly that build.
4. `tools/publish.sh` publishes it.

| `build` and `pack` refuse when | Why |
|---|---|
| `githubRepository` is empty or not `OWNER/REPOSITORY` | The app must find its updates, and its users the source |
| `versionName` is not three numbers with dots | It becomes a part of the download address, and the checks of the branches see only such tags |
| `versionCode` is not higher than the published one | No car would take the file. The published `update.json` is read for this |
| Nothing is published yet, and `--first-release` is missing | A repository that does not answer must not look like a first release |
| Something is not committed | GPL-3.0: every APK leads to exactly its source |

| Only `build` refuses when | Why |
|---|---|
| The commit is not the tip of `main` on GitHub | Only checked and merged code is released |
| The tag is already public on another commit | A public tag never moves |
| `tools/check-public.sh` finds something private | A pushed secret cannot be taken back |
| A test, a picture, lint or the size limit fails, or the code changes during the build | |
| The APK is not signed with the key of `tools/signer.sha256` | No car could ever install an update again |

| Only `pack` refuses when | Why |
|---|---|
| The build came from another commit, or its files were changed | What was tested is what goes out |
| The public code has no tag of this version on this commit | GPL-3.0 again |

**Files:**

- Create: `tools/release.sh`
- Create: `tools/update_json.py`
- Create: `tools/publish.sh`
- Create: `tools/release-test.sh`
- Create: `release-notes/0.1.0.en.txt`
- Create: `release-notes/0.1.0.ar.txt`

**Interfaces:**

- Consumes: The project from Task 1, the key and its fingerprint from Task 16.
- Produces:

```text
tools/release.sh build [--first-release]   // tests and builds, keeps the APK with its commit in build/built
tools/release.sh pack [--first-release]    // writes build/release/{quran-radio.apk, update.json, notes.md}, publishes nothing
tools/publish.sh   // asks, makes a draft with both files, checks it, publishes it
```

- [ ] **Step 1: Write the scripts and the notes of the first version**

Create `tools/release.sh`:

```shell
#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Makes one release in build/release. It tags, pushes and publishes nothing.
#   tools/release.sh build    checks, tests and builds the commit at the tip of main on GitHub
#   (then the owner tags that commit and pushes only the tag, as the script says)
#   tools/release.sh pack     checks that the public tag is on the commit of that build, and packs it
#   (then a person runs tools/publish.sh)
# Only for the very first release, add --first-release to both.
set -eu
cd "$(dirname "$0")/.."
stop() { echo "STOP: $1" >&2; exit 1; }
# remote_commit REMOTE REF...: the commit of the last REF that the remote has, or nothing
remote_commit() {
    git ls-remote "$@" > "$work/refs" || stop "$1 could not be read"
    tail -n 1 "$work/refs" | cut -f 1
}

step=${1:-}
first=${2:-}
case "$step" in build | pack) ;; *) stop 'say "build" or "pack"' ;; esac
case "$first" in '' | --first-release) ;; *) stop "unknown: $first" ;; esac

version=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
code=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' app/build.gradle.kts)
tag="v$version"
repository=$(sed -n 's/^githubRepository=//p' gradle.properties)
source=https://github.com/$repository
built=build/built
out=build/release

# The app takes only digits and dots. The checks of the branches see only tags with exactly three numbers.
printf '%s\n' "$version" | grep -Eq '^[0-9]{1,4}(\.[0-9]{1,4}){2}$' ||
    stop "versionName must be three numbers with dots, like 1.0.0, and not \"$version\""
[ -n "$repository" ] || stop 'githubRepository is empty in gradle.properties'
printf '%s\n' "$repository" | grep -Eq '^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$' ||
    stop 'githubRepository must be OWNER/REPOSITORY'
case "$repository" in *.git) stop 'githubRepository must not end with .git' ;; esac
for language in en ar; do
    [ -s "release-notes/$version.$language.txt" ] || stop "release-notes/$version.$language.txt is missing"
done
[ -z "$(git status --porcelain)" ] || stop 'there are changes that are not committed'
commit=$(git rev-parse HEAD)

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

if [ "$step" = build ]; then
    # Only main is released. The tag goes to origin, and pack looks for it in githubRepository, so both must agree.
    for remote in origin "$source"; do
        tip=$(remote_commit "$remote" refs/heads/main)
        [ "$tip" = "$commit" ] || stop "this commit is not the tip of main at $remote"
    done
    tagged=$(remote_commit "$source" "refs/tags/$tag" "refs/tags/$tag^{}")
    [ -z "$tagged" ] || [ "$tagged" = "$commit" ] || stop "$tag is already public on another commit"

    tools="${ANDROID_HOME:-}/build-tools/$(sed -n 's/^ *buildToolsVersion = "\(.*\)"$/\1/p' app/build.gradle.kts)"
    for tool in apksigner aapt2; do
        [ -x "$tools/$tool" ] || stop 'ANDROID_HOME has no build tools of this version'
    done
fi

# No car would take a version that is not newer than the one it has.
status=$(curl -sSL --proto '=https' --proto-redir '=https' -o "$work/update.json" -w '%{http_code}' \
    "https://github.com/$repository/releases/latest/download/update.json") || stop 'the published version could not be read'
case "$status" in
    200)
        [ -z "$first" ] || stop 'this is not the first release'
        published=$(python3 -I -c 'import json, sys; print(int(json.load(open(sys.argv[1]))["versionCode"]))' "$work/update.json") ||
            stop 'the published update.json cannot be read'
        [ "$code" -gt "$published" ] || stop "versionCode $code is not higher than the published $published"
        ;;
    404) [ -n "$first" ] || stop 'nothing is published yet. If this is the first release, add --first-release' ;;
    *) stop "the published version could not be read: status $status" ;;
esac

if [ "$step" = build ]; then
    # Everything that can fail comes before the tag, because a public tag cannot be taken back.
    tools/check-public.sh || stop 'something private may be in the repository'
    ./gradlew :app:clean :app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintDebug :app:assembleRelease ||
        stop 'the tests or the build failed'
    [ "$(git rev-parse HEAD) $(git status --porcelain)" = "$commit " ] || stop 'the code changed during the build'

    [ -f app/build/outputs/apk/release/app-release.apk ] || stop 'the APK is not signed'
    rm -rf "$built" "$out"
    mkdir -p "$built"
    cp app/build/outputs/apk/release/app-release.apk "$built/quran-radio.apk"
    "$tools/apksigner" verify --print-certs "$built/quran-radio.apk" > "$work/signer" || stop 'the signature is wrong'
    signer=$(sed -n 's/^.*Signer.* certificate SHA-256 digest: //p' "$work/signer" | sort -u)
    # A car refuses an update with another key, so another key must never come this far.
    [ -s tools/signer.sha256 ] || stop "tools/signer.sha256 is missing. This APK is signed with $signer"
    [ "$signer" = "$(cat tools/signer.sha256)" ] || stop "this is not the release key: $signer"
    "$tools/aapt2" dump badging "$built/quran-radio.apk" > "$built/badging.txt" || stop 'the APK cannot be read'
    (cd "$built" && shasum -a 256 quran-radio.apk badging.txt > sums.txt)
    echo "$commit" > "$built/commit.txt"
    echo "Built $tag from $commit, the tip of main."
    echo 'Now the owner tags this commit and pushes only the tag:'
    echo "  git tag $tag $commit"
    echo "  git push origin refs/tags/$tag"
    echo "Then: tools/release.sh pack${first:+ $first}"
    exit 0
fi

# GPL-3.0: whoever gets the APK must be able to get exactly its source.
[ -f "$built/commit.txt" ] || stop 'nothing is built. Run tools/release.sh build'
[ "$(cat "$built/commit.txt")" = "$commit" ] || stop 'the build came from another commit'
(cd "$built" && shasum -a 256 -c sums.txt > /dev/null 2>&1) || stop 'the build was changed'
public=$(remote_commit "$source" "refs/tags/$tag" "refs/tags/$tag^{}")
[ "$public" = "$commit" ] || stop "$source has no tag $tag on this commit"

rm -rf "$out"
mkdir -p "$out"
cp "$built/quran-radio.apk" "$out/"
# Everything in update.json is read from the real APK.
python3 -I tools/update_json.py "$out" "$version" < "$built/badging.txt"
{
    cat "release-notes/$version.en.txt"
    echo
    cat "release-notes/$version.ar.txt"
    echo
    echo "Source code of this version: $source/tree/$tag"
} > "$out/notes.md"
echo "Ready in $out. Nothing is published. A person publishes it with tools/publish.sh"
```

Create `tools/update_json.py`:

```python
# SPDX-License-Identifier: GPL-3.0-only
"""Writes update.json for the APK in a folder. Reads what aapt2 says about the APK."""
import hashlib
import json
import pathlib
import re
import sys

folder, version = pathlib.Path(sys.argv[1]), sys.argv[2]
badging = sys.stdin.read()
apk = (folder / "quran-radio.apk").read_bytes()
package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M)
min_sdk = re.search(r"^(?:minSdkVersion|sdkVersion):'(\d+)'", badging, re.M)
if not package or not min_sdk or package[1] != "app.quranradio" or package[3] != version:
    sys.exit("STOP: this is another app or another version")
notes = {}
for language in ("en", "ar"):
    notes[language] = pathlib.Path(f"release-notes/{version}.{language}.txt").read_text("utf-8").strip()
    if len(notes[language]) > 500:
        sys.exit(f"STOP: the notes ({language}) are longer than 500 characters")
manifest = {
    "versionCode": int(package[2]),
    "versionName": version,
    "minSdk": int(min_sdk[1]),
    "size": len(apk),
    "sha256": hashlib.sha256(apk).hexdigest(),
    "notes": notes,
}
(folder / "update.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", "utf-8")
print(f"{len(apk)} bytes, sha256 {manifest['sha256']}")
```

Create `tools/publish.sh`:

```shell
#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Publishes what tools/release.sh made. Only a person runs this, never the build.
set -eu
cd "$(dirname "$0")/.."
stop() { echo "STOP: $1" >&2; exit 1; }
out=build/release
repository=$(sed -n 's/^githubRepository=//p' gradle.properties)
[ -n "$repository" ] || stop 'githubRepository is empty in gradle.properties'
# shellcheck disable=SC2012
[ "$(ls -A "$out" 2>/dev/null | sort | tr '\n' ' ')" = 'notes.md quran-radio.apk update.json ' ] ||
    stop "$out does not hold exactly the files of one release"
tag="v$(sed -n 's/^  "versionName": "\(.*\)",$/\1/p' "$out/update.json")"
sum=$(shasum -a 256 "$out/quran-radio.apk" | cut -d ' ' -f 1)
grep -q "\"sha256\": \"$sum\"" "$out/update.json" || stop 'update.json belongs to another APK'
if grep -nE '/(Users|home)/|[?&](token|sig|expires)=|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[a-z]' "$out/notes.md" "$out/update.json"; then
    stop 'the notes hold something private'
fi

cat "$out/notes.md"
printf 'Every car with this app will be offered %s from %s. Type the version to publish it: ' "$tag" "$repository"
read -r answer
[ "$answer" = "$tag" ] || stop 'nothing was published'

# A draft first: with immutable releases nothing can be added or corrected later.
gh release create "$tag" --repo "$repository" --verify-tag --draft --title "$tag" --notes-file "$out/notes.md" \
    "$out/quran-radio.apk" "$out/update.json"
uploaded=$(gh release view "$tag" --repo "$repository" --json assets --jq '.assets[].name' | sort | tr '\n' ' ')
[ "$uploaded" = 'quran-radio.apk update.json ' ] || stop "the draft holds other files: $uploaded"
gh release edit "$tag" --repo "$repository" --draft=false --latest
echo "Published. Check it: https://github.com/$repository/releases/latest"
```

Create `tools/release-test.sh`.
It tries each refusal of the two scripts once, and the good way, in throwaway repositories with stand-ins for Gradle, `curl` and `gh`.
The file in the repository is the reference, so it is not repeated here.

Create `release-notes/0.1.0.en.txt`:

```text
The first version. It has not been tried in a car yet.
```

Create `release-notes/0.1.0.ar.txt`:

```text
الإصدار الأول. لم يُجرَّب في سيارة بعد.
```

```shell
chmod +x tools/release.sh tools/publish.sh tools/release-test.sh
```

`update.json` then looks like this.
The numbers are those of the trial build of this plan.

```json
{
  "versionCode": 1,
  "versionName": "0.1.0",
  "minSdk": 28,
  "size": 3890316,
  "sha256": "6079086f05ed4dea4bb47e0e3c0f84d0233e95109ea33b6e0f1ffddb2fc5f8f1",
  "notes": {
    "en": "The first version. It has not been tried in a car yet.",
    "ar": "الإصدار الأول. لم يُجرَّب في سيارة بعد."
  }
}
```

- [ ] **Step 2: See that nothing can be released yet**

```shell
tools/release.sh build; tools/publish.sh
```

Expected: `STOP: githubRepository is empty in gradle.properties` twice, while it is empty.

```shell
tools/release-test.sh
```

Expected: `All 53 cases passed.`

- [ ] **Step 3: Commit**

```shell
git add \
  tools/release.sh \
  tools/update_json.py \
  tools/publish.sh \
  tools/release-test.sh \
  release-notes/0.1.0.en.txt \
  release-notes/0.1.0.ar.txt
git commit -m "Add the release tools"
```

- [x] **Step 4: Begin the public history with a clean first commit**

The branches of the design hold old commits with folders of one computer.
So the project began again in a new repository without them.
The old history stays on this computer and is never pushed.

### Task 40: First release and first update

**Needs the user's yes for the upload of the repository and for each release.**
The last steps are car checks, so they also need the user's go-ahead for the car.

Two open points belong to the user before the first push:

- The app plays the broadcaster's stream and shows its schedule and pictures. Ask the broadcaster for permission before many people use it.
- "Quran Radio" is also what others call their stations. Decide whether the public name should be more distinct.

**Files:**

- None

**Interfaces:**

- Consumes: The tools from Task 39.
- Produces:

```text
// Version 0.1.0 on GitHub, and a car that updated itself to 0.2.0
```

- [ ] **Step 1: Name the repository**

```properties
# gradle.properties
githubRepository=amryadam/quran-radio
```

```shell
git add gradle.properties
git commit -m "Keep the app and its code in one repository"
```

- [ ] **Step 2: Upload the repository, after the user's yes**

Show the user what becomes public before anything leaves this computer, and wait for a clear yes.
Then the work goes the usual way: the feature branch into `dev` with `--no-ff`, and `dev` into `main` with a pull request and a merge commit.
The user switches on "Immutable releases" in the settings, so that a published file can never be exchanged ([about immutable releases](https://docs.github.com/en/code-security/supply-chain-security/understanding-your-software-supply-chain/immutable-releases)).
GitHub adds "Source code" archives to each release by itself.
They hold the source code of its tag.

- [ ] **Step 3: Test and build the release from the tip of `main`**

```shell
git fetch origin
git switch --detach origin/main
tools/release.sh build --first-release
```

Expected: `Built v0.1.0 from` and the commit, and then the two commands for the tag.
No tag is public yet, so a failure here costs nothing: correct it, merge it into `main`, and run the script again.

- [ ] **Step 4: The user tags that commit and pushes only the tag**

The script printed these lines with the real commit.

```shell
git tag v0.1.0 COMMIT
git push origin refs/tags/v0.1.0
```

- [ ] **Step 5: Pack the release**

```shell
tools/release.sh pack --first-release
```

Expected: `Ready in build/release. Nothing is published.`, and who publishes it.

- [ ] **Step 6: Install this version in the car and look at "About"**

```shell
adb install -r build/release/quran-radio.apk
```

Expected: "Not checked for updates yet", or "Up to date" after a check.
Until a release is published, a check ends with "Could not check for updates".

- [ ] **Step 7: The user publishes it**

```shell
tools/publish.sh
```

Expected: `Published.`
Open the release page: two files, and a link to the source code of `v0.1.0`.

- [ ] **Step 8: Make a second version to try the update**

In `app/build.gradle.kts` set `versionCode = 2` and `versionName = "0.2.0"`, and write `release-notes/0.2.0.en.txt` and `release-notes/0.2.0.ar.txt`.
Merge it into `main` as before, and repeat Steps 3, 4, 5 and 7 for it, without `--first-release`.
The script reads the published version 1 and accepts 2.

- [ ] **Step 9: Check 19, the update in the car**

Do it while parked, with the radio playing.

| Step | What should happen |
|---|---|
| Connect the car to a Wi-Fi with the radio on | Within a minute the log says `Update check: 0.2.0`. The settings row "About" says "Update available" |
| Tap "Download" | The size grows, and "Cancel" works |
| Tap "Install" | For a moment there is no button. Then Android asks whether to install, and "Cancel" is there. If the car does not allow it, the card says how |
| Confirm | The app is replaced, and the radio comes back by itself |
| Look at the home screen and the settings | The widgets still work, the settings are the same, and notification access is still on |

It is not known whether this car lets an app install another one.
If its page is missing, allow it once with this command.

```shell
adb shell appops set app.quranradio REQUEST_INSTALL_PACKAGES allow
```

- [ ] **Step 10: Check 20, the check without the radio**

Switch "Start with the car" off, restart the car without Wi-Fi, and read the job.
Then connect the Wi-Fi.

```shell
adb shell dumpsys jobscheduler app.quranradio
```

Expected: One job that needs a network, and no job after the Wi-Fi is there.
The log says `Update check`.

| What is seen | What it means |
|---|---|
| The job never runs | The car does not mark its Wi-Fi as checked, because it cannot reach Google, or it blocks background jobs. Then only the running radio, the open app and "Check now" look for updates. Tell the user |
| The car only slept | A sleep is no new start, so there is no new job. This is a known limit |
