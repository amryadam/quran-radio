# Testing

What must pass before work is done, how to run the tests, what the check before a push does, and what GitHub checks.

## Definition of done

Before merging a work branch into `dev` or claiming a task is complete:

- Run `scripts/verify` and confirm that it passes.
- Run the self-tests of the comment scanner, and the scanner itself:

```bash
python3 scripts/test/comment_standards_test.py
python3 scripts/comment-standards-check.py
```

- Run the git flow check on your branch, and `shellcheck` on every shell script you changed:

```bash
bash scripts/flow-check
```

- After a change of a tool in `tools/`, run its test, as shown under [Tests of the tools](#tests-of-the-tools).
- Update every living document under `docs/` that the change made wrong, in the same commit.

## Run the tests

The tests need JDK 21 and the Android SDK, as described in [development.md](development.md#prerequisites).
They run on the computer, without a device or an emulator.

| Command | What it does |
| --- | --- |
| `./gradlew :app:testDebugUnitTest` | Runs all unit tests |
| `./gradlew :app:testDebugUnitTest --tests '*UpdatesTest'` | Runs one test class |
| `./gradlew :app:verifyRoborazziDebug` | Compares the pages with the saved pictures in `app/src/test/screens` |
| `./gradlew :app:recordRoborazziDebug` | Saves new pictures after a wanted change of a page |
| `./gradlew :app:lintDebug` | Runs Android lint |

- Look at every changed picture before you commit it.
- No test uses the internet.
  The build refuses every such connection of a test, and the run then fails and names the address.
- Real sound, the focus between two apps, the home screen of the car and the installation of an update can only be checked in the car.

## The check before a push

`.githooks/pre-push` runs `scripts/verify` before every push to `dev`, and stops the push if it fails.
It stops at the first failure:

1. `tools/check-public.sh` looks for private things in the whole history: keys, passwords, GitHub tokens, home folders, private network addresses, addresses with tokens, and email addresses.
   It looks at every branch and tag of this computer, not only at the one you push.
   It reads the messages and every file, also pictures and other binary files.
   Allowed are email addresses that GitHub hides, its own `noreply@github.com`, and invented domains such as `example.com`.
   The names and addresses that commits and tags carry as author, committer and tagger are public by choice, so they are not checked.
2. All unit tests run.
3. The pages are compared with the saved pictures.
4. Android lint runs.

A push of another branch runs only `scripts/flow-check`.
Run `tools/check-public.sh` yourself before you push a work branch, because a pushed secret cannot be taken back.

## Tests of the tools

| Command | What it tries |
| --- | --- |
| `tools/check-public-test.sh` | The search for private things, in throwaway repositories |
| `tools/release-test.sh` | Every refusal of the release tools and the good way, in throwaway repositories |

They need no internet and no key.
`tools/release-test.sh` replaces GitHub, Gradle and the tools of the SDK with small stand-ins, so it does not prove that the real ones behave the same.

## What GitHub checks

`.github/workflows/flow.yml` runs one job, called `checks` on a pull request and `branch-checks` on a push:

- The git flow rules, with `scripts/flow-check`.
- The comment standards, and that their list of old exceptions does not grow.
- `shellcheck` for the scripts in `scripts/`, `tools/` and `.githooks/`.
- `scripts/lint.sh`, which compiles the app and its unit tests with JDK 21, and runs none of them.

### What GitHub does not check

- It runs no unit test, no picture check and no Android lint.
- It does not look for private things.
- It does not build, shrink, measure or sign the release APK.
- It does not try the release tools or an update.

A green check on GitHub therefore means that the code compiles, not that it works.
Only `scripts/verify` and `tools/release.sh build` on a computer show the rest.

## Manual test runs

Store reports of checks in the car under `docs/dev/test-runs/`, with names of the form `YYYY-MM-DD-HHMM-<topic>.md`.
Leave out positions, addresses with tokens and everything else that is private, because the repository is public.
