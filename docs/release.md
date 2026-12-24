# Releases

How a version of the app is made, how it reaches the car, and what must never be lost.

## One public repository

| Part of this repository | What is in it |
| --- | --- |
| Code | Everything, with a `v*` tag for each released version |
| Releases | One release for each tag, with exactly two files: `quran-radio.apk` and `update.json` |

`gradle.properties` names it in `githubRepository`.
The app looks there for updates and shows the address on the About page.
While it is empty, no release can be made.

Every car reads the release that GitHub calls the latest one.
So never make a release here that is not a version of the app: without `update.json` in it, no car finds an update.

## The signing key

**A lost signing key ends all updates.**
Android installs an update only if it is signed with the same key as the installed app.
Nobody can make this key again, also not GitHub or Google.
Without it, every user must remove the app and install a new one by hand, and loses the settings and permissions.

- `tools/make-key.sh` makes it once.
  It saves a random password beside the key, and never replaces a key that exists.
  So the folder alone is enough to sign, and must stay private.
- The key and its passwords are in the folder `.quran-radio` of the owner's home folder, outside every repository.
- Keep a backup of that folder in a second safe place.
- The key never goes to GitHub, also not as a secret of a workflow.
- A stolen key is as bad as a lost one, because another person could then sign an app that the car accepts as an update.
- `tools/signer.sha256` holds the fingerprint of the certificate.
  It is not secret, and `tools/release.sh build` refuses an APK with another one.

## Versions and tags

| Value | Rule |
| --- | --- |
| `versionName` in `app/build.gradle.kts` | Exactly three numbers with dots, such as `1.0.0` |
| `versionCode` in the same file | A whole number, higher than in every version before |
| Tag | `v` and the version name, such as `v1.0.0` |

- The app builds the download address from the version name, so it accepts only digits and dots.
  A suffix such as `-rc.1` is not possible.
- `scripts/flow-check` sees only tags with exactly three numbers.
  With `v1.0` it would let a hotfix start at the wrong commit.
- Only the owner makes, pushes or publishes a `v*` tag.
  `scripts/guard` refuses it to agents.
- A public tag never moves.
  If something is wrong after the tag is public, make a new version.

## Make a release

You need the signing key, and everything from [development.md](development.md#prerequisites).
Everything that can fail comes before the tag, because a public tag cannot be taken back.

### 1. Prepare the version

On a work branch:

- Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
- Write `release-notes/<version>.en.txt` and `release-notes/<version>.ar.txt`, each with at most 500 characters.

Merge the branch into `dev`, and `dev` into `main` with a pull request and a merge commit, as in [development.md](development.md#sequential-branching-workflow).

### 2. Build the tip of `main`

```bash
git fetch origin
git switch --detach origin/main
tools/release.sh build
```

Add `--first-release` to `build` and `pack` for the very first release only.
`build` pushes nothing, so a failure costs nothing.

| `build` refuses when | Why |
| --- | --- |
| The commit is not the tip of `main` on GitHub, or something is not committed | Only checked and merged code is released |
| The tag is already public on another commit | A public tag never moves |
| `versionName` does not have three numbers, or the notes are missing | See above |
| `versionCode` is not higher than the published one | No car would take the file |
| Nothing is published yet and `--first-release` is missing | A repository that does not answer must not look like a first release |
| `tools/check-public.sh` finds something private | A pushed secret cannot be taken back |
| A test, a picture, lint or the size limit of 8,000,000 bytes fails | |
| The APK is not signed with the key of `tools/signer.sha256` | No car could install it as an update |

### 3. The owner tags that commit

`build` prints the two commands with the real values:

```bash
git tag v<version> <commit>
git push origin refs/tags/v<version>
```

Push only the tag, and never use `git push --tags`.

### 4. Pack it

```bash
tools/release.sh pack
```

It refuses if the build came from another commit, if a file of the build was changed, or if the public code has no tag of this version on exactly that commit.
The GPL-3.0 asks for the last one: whoever gets the APK must be able to get its source.
The result is in `build/release`, and `update.json` is written from the real APK.
`main` may go on in the meantime, but stay on the commit of the build.

### 5. Try it in the car

```bash
adb install -r build/release/quran-radio.apk
```

### 6. A person publishes it

```bash
tools/publish.sh
```

It shows the notes and asks for the version.
Then it uploads both files as a draft, checks the draft and makes it public.
If it stops after the upload began, delete the draft on GitHub before you try again.
Go back to `dev` afterwards with `git switch dev`.

Switch on [immutable releases](https://docs.github.com/en/code-security/supply-chain-security/understanding-your-software-supply-chain/immutable-releases) in the settings of the repository, so that a published file can never be exchanged.

## How an update reaches the car

1. The app loads `update.json` of the latest release.
   It does this by itself only on a Wi-Fi.
2. If its `versionCode` is higher than the installed one, the settings say "Update available".
3. The driver taps "Download".
   The app loads the APK from the release `v<version>`, and checks its size, SHA-256, package, version and certificate.
4. The driver taps "Install", and Android asks once more.
5. The new version starts, and the radio comes back if it was on.

A published version is offered to every car, and there is no way back to an older one.
Correct a bad version with a new and higher one.
The details are in [features/updates.md](features/updates.md).

## A hotfix release

A hotfix is released from the tip of `main` too, never from its own branch.
Everything that is on `main` at that moment goes out with it.
So merge `dev` into `main` only when you want to release it.

1. Make the `hotfix/*` branch as in [development.md](development.md#5-hotfix-workflow), and raise the version there.
2. Merge it into `main` with a pull request.
3. Make the release as above.
4. Merge `origin/main` back into `dev`.

## What GitHub does not check

GitHub has no part in a release except to hold its files.

- No workflow builds, tests, signs or publishes a release.
- GitHub does not check that a tag belongs to a tested build, or that an APK belongs to its tag.
  Only `tools/release.sh` does.
- GitHub does not stop a person with write access from making a wrong tag or from uploading another file.
- The "Source code" archives that GitHub adds to a release are the files of its tag.
  They are the source of the app only because `tools/release.sh pack` checked the tag.
