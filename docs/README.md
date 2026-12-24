# Quran Radio documentation

Start with [CLAUDE.md](../CLAUDE.md) at the repository root for the short agent guide.

Each living reference document below has one job and one edit trigger.
A document that contradicts the code is a defect; update it in the same commit as the change that made it wrong.

| Document | Covers | Edit it when |
| --- | --- | --- |
| [architecture.md](architecture.md) | the parts and how they work together, threads, what is kept on the disk, what leaves the device, and the source tree | a part, boundary, thread, stored file, network address, or the source tree changes |
| [standards.md](standards.md) | engineering posture, Kotlin and Android conventions, code comments standard, and automated scanner checks | a coding convention, comment rule, or automated check changes |
| [testing.md](testing.md) | definition of done, why CI runs zero tests, local verification, `scripts/verify`, unit vs. integration split, and manual test-run reports | a test tier, runner, `scripts/verify` rule, or definition of done changes |
| [development.md](development.md) | local prerequisites, hook setup, `feature -> dev -> main` workflow, worktrees, hotfixes, reverts, guardrails, and GitHub Free limits | the local toolchain, setup steps, branching rules, or guardrails change |
| [release.md](release.md) | versions, tags, and how a release of the app is made | the release process, a release tool, or a tag rule changes |
| [issues.md](issues.md) | the four issue types, title rules, labels, lifecycle, and `scripts/labels.sh` | a label, issue form field, or lifecycle rule changes |

## Features

One document per feature or module with real code lives under `docs/features/`.

| Document | Covers | Code |
| --- | --- | --- |
| [radio.md](features/radio.md) | state machine, starts, audio focus, CarPlay music, streams, recovery, timers | `radio/` |
| [sound-watching.md](features/sound-watching.md) | media sessions, voices, looks at the sound, steady volume | `audio/` |
| [schedule-and-details.md](features/schedule-and-details.md) | Cairo time, the programme list, the picture, the details of the moment | `schedule/`, `picture/`, `details/` |
| [prayer-times-and-widgets.md](features/prayer-times-and-widgets.md) | prayer times, position, the three widgets, the alarm | `prayer/`, `widget/` |
| [screens.md](features/screens.md) | the four pages, the dial, texts and languages, day and night | `ui/`, `text/` |
| [start-with-the-car.md](features/start-with-the-car.md) | the triggers and the one start for each boot | `boot/` |
| [updates.md](features/updates.md) | check, download and installation of a new version | `update/` |
| [settings-and-storage.md](features/settings-and-storage.md) | choices, saved values, time and data, event log | `settings/`, `storage/`, `usage/`, `log/` |

Each feature document opens with `## Invariants` and is created in the commit that gives the module its first real code.
Read the relevant feature document before modifying a module's internals.

## Development docs

Point-in-time working documents (`specs/`, `plans/`, `test-runs/`, `adrs/`) live under [docs/dev/](dev/README.md) and are separate from living reference docs.
Never cite or link specific dated or numbered development files from source comments or living documentation.
