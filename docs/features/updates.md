# Updates

How the app finds, checks and installs a newer version of itself from GitHub.
How a release is made is in [release.md](../release.md).

## Invariants

- Nothing is downloaded or installed without a tap.
  Only the small check runs by itself.
- A check by itself uses Wi-Fi only, and it never starts, stops or delays the radio.
- A file is handed to Android only if every check of `ApkCheck` is right.
- Only HTTPS, `github.com` and `*.githubusercontent.com` are asked, at every redirect.
- There is no token in the app.
- Android always asks the driver before an installation.
  The app does not try a silent one.
- A failed check by itself says nothing and is not repeated by a timer.
- An automatic check that comes while another check runs is not lost.
  The newest one is kept, and it runs once if the running check fails.
  It stays on its own Wi-Fi, and each request runs at most once, so this cannot go round in circles.
- Only an answer to the current installation counts.
  Android numbers every installation, and it answers for an abandoned one too, often when the next one already runs.
- The job runs once and never sets itself again.
- Only one thing is done at a time.
  A tap on Download or Install ends a check that runs by itself, but nothing that the driver started.
  A tap on "Check now" takes the running check over.
- Without a repository in `gradle.properties` all of this is off.
  A debug build has none, because its key would not fit.

## Two files

A second public repository holds only releases.
Each release has `update.json` and `quran-radio.apk`.

```http
GET /OWNER/REPOSITORY/releases/latest/download/update.json
GET /OWNER/REPOSITORY/releases/download/v1.2/quran-radio.apk
```

- The APK comes from the release of exactly the announced version.
  Two files of different releases can then never be mixed.
- GitHub's API is not used, because it allows 60 requests an hour for one internet address.
- The version name becomes part of an address, so it may hold only digits and dots.

## When it checks

| Moment | How |
| --- | --- |
| A new Wi-Fi while the radio runs, and again when Android finds internet behind it | At once |
| The app is opened on Wi-Fi | At once |
| The car starts without the radio, or the radio ends | One job, if this boot had no good check yet |
| "Check now" | At once, on any connection |

- After a good check, no other one runs by itself for 15 minutes in the same boot.
  The time since the boot is used, because the car's date can be wrong for a while.
- Android holds the job until there is a Wi-Fi with validated internet.
  A car without Google services may never report that, and then only the other moments remain.
- When the radio starts, the job is removed, because the running radio hears of each Wi-Fi itself.

## Steps

```text
 check --> CHECKING --> CURRENT
                    \-> AVAILABLE
                            |  tap on Download
                            v
                        DOWNLOADING -- cancelled, broke,
                            |          wrong ------> AVAILABLE
                            v
                          READY
                            |  tap on Install
                            v
                        INSTALLING --- cancelled,
                            |          refused ----> READY
                            v
                      the new version
```

- Before the first good check the step is `NEVER_CHECKED`.
- A check that runs by itself does not show `CHECKING`.
- A file that is found wrong right before the installation leads back to `AVAILABLE`.
- An update that is already downloaded is not replaced by a check that runs by itself.
- "Cancel" closes the connection at once.
- While the file is copied to Android there is no "Cancel".
  It is there again when Android asks the driver.

## What is checked

| Check | Limit |
| --- | --- |
| `update.json` | 16 KB, 20 s in all, a limit for every field, notes of 500 characters |
| Redirects | At most 5 requests, each to an allowed host |
| Size | At most 20 MB, and exactly as announced |
| SHA-256 | As announced |
| Package | The same as the installed app |
| Version | As announced, and higher than the installed one |
| Android version | Not higher than the car's |
| Certificate | The same as the installed app |

A wrong file is deleted, and the button then says "Check now".
There is no way back to an older version.

## Installation

1. The file is checked again, and Android's `PackageInstaller` opens a session with its own number.
   Every earlier session of this app is taken back.
2. `Updates` saves this number, the time, and whether the radio is on.
   Waiting for CarPlay music counts as on.
   Only then does Android get the file.
   Because the number is saved, the answer is also understood if the app's process ended in between.
3. Android asks the driver, and then ends the old app.
4. The new version gets `MY_PACKAGE_REPLACED`, deletes the file and draws the widgets.
5. It starts the radio if it was on and the note is younger than 10 minutes.
   The note works once.

A car may have no page to confirm an installation, or may not let the app open it.
Then the session is taken back, and the About page shows the same help as for a car that does not allow installing.

The driver must allow this app once to install others.
If the car does not allow it, the About page opens the setting and shows the ADB command.
