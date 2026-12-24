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

## Privacy

- Prayer times are calculated in the app, and the car's position never leaves it.
- The app looks for a position only after you allow it to use the location.
- It then asks the GPS, and also `get.geojs.io` for the approximate place of the internet connection, because some cars have no GPS.
  That request says nothing about the car, but the service sees the internet address, as every server does.
- The other servers that the app asks see that address too: those of the streams, the schedule, the pictures and the updates.

## Download

The app is `quran-radio.apk` in the [latest release](https://github.com/amryadam/quran-radio/releases/latest), for Android 9 and newer.
It looks for newer versions by itself, and installs one only when you ask for it.

## Build

You need JDK 21 and the Android SDK with the platform 37.1 and the build tools 37.0.0.

```shell
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

No test uses the internet.
The design is in [docs/architecture.md](docs/architecture.md).

## Work on it

Run `bash scripts/install-hooks` once after cloning.
The rules of the project are in [CLAUDE.md](CLAUDE.md), and all documents in [docs/README.md](docs/README.md).

## Licence

Copyright (C) 2026 the authors of Quran Radio.

This program is free software under the GNU General Public License, version 3 only.
It comes with no warranty.
See [LICENSE](LICENSE), and [NOTICE](NOTICE) for the libraries and the font.
