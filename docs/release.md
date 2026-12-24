# Releases and container images

SemVer versioning, owner-only tagging, GHCR container builds (`image.yml`), and coordinated immutable releases (`release.yml`).

## Versioning

`quran-radio` uses Semantic Versioning tags of the form `vMAJOR.MINOR.PATCH`, plus optional pre-release suffixes (`vX.Y.Z-rc.N`).
Early releases increment the patch component (`v0.0.1`, `v0.0.2`, ...) until the repository owner raises the minor or major version.

- **Owner-only tagging:** agents never create, move, delete, or push `v*` tags (`scripts/guard` blocks all of those).
- **Immutable tags:** once published, a `v*` tag never moves to another commit or digest.
- **No bootstrap release:** the initial repository bootstrap commit cannot be tagged for release.

### Tagging a standard release (`dev -> main`)

After a `dev -> main` pull request is merged on GitHub and `image.yml` finishes building that merge commit on `main`, the owner explicitly tags `origin/main` (never bare `HEAD`, which is normally `dev`):

```bash
git fetch origin
git tag v0.0.N origin/main
git push origin v0.0.N
```

### Tagging a hotfix release (`hotfix/* -> main`)

After a `hotfix/* -> main` pull request is merged and `image.yml` finishes building the hotfix commit, the owner tags the **last commit of the hotfix branch** (`origin/main^2` right after merge, or the merged PR's head SHA) — never `main` itself, so unreleased commits already on `main` are not shipped accidentally:

```bash
git fetch origin
git tag v0.0.N <hotfix-head-sha>
git push origin v0.0.N
```

Then back-merge `origin/main` into `dev` with `--no-ff` as documented in [docs/development.md](development.md).

## Container builds (`image.yml`)

`.github/workflows/image.yml` runs on pushes to `dev`, `main`, and `hotfix/**` (and `workflow_dispatch`, refusing any other ref):

- **Platform and runner:** builds natively for `linux/arm64` on `ubuntu-24.04-arm` (no QEMU emulation) with `provenance: false` and `sbom: false` so each tag points to a single manifest.
- **Zero tests in `Dockerfile`:** container builds compile and package the runtime artifact without running test suites.
- **Fail-closed lookup:** before building, `image.yml` inspects `ghcr.io/amryadam/quran-radio:<commit-sha>`.
  If a valid `sha256:...` digest already exists, it skips the rebuild; if missing (`not found` / `manifest unknown` / `name unknown`), it builds and pushes `<commit-sha>`; on any other registry error, it fails closed.
- **Registry build cache:** shares `ghcr.io/amryadam/quran-radio:buildcache` (`mode=max`) across `dev`, `main`, and `hotfix/**` builds so `main` never rebuilds dependencies cold.
- **Floating branch tags:** on `dev` and `main`, `image.yml` checks with `git ls-remote` that the built commit is still the branch tip before updating `ghcr.io/amryadam/quran-radio:dev` or `:main` via `docker buildx imagetools create --prefer-index=false`.

All registry operations authenticate with the built-in `GITHUB_TOKEN`; no extra secrets are required.

## Coordinated release (`release.yml`)

`.github/workflows/release.yml` runs serialized (`group: release`, never cancelled) and checkout-free on `v*` tag pushes and manual reruns.

### Job 1: `promote-image`

1. Validates that the tag matches `^v[0-9]+\.[0-9]+\.[0-9]+(-[A-Za-z0-9.-]+)?$`.
2. Queries `commits/<sha>/pulls` and verifies the tagged commit is eligible:
   - the merge commit of a merged same-repo `dev -> main` pull request;
   - the merge commit of a merged same-repo `hotfix/* -> main` pull request;
   - the head commit of a merged same-repo `hotfix/* -> main` pull request.
   Any other commit (including commits only on `dev` and the bootstrap commit) is refused.
3. Looks up `ghcr.io/amryadam/quran-radio:<commit-sha>`.
   If the image is missing, it fails and instructs waiting for `image.yml` to finish and rerunning `release.yml`.
4. Fails if `ghcr.io/amryadam/quran-radio:<tag>` already points to a different digest; if it already points to the same digest, promotion proceeds idempotently.
5. Promotes `<commit-sha>` to `ghcr.io/amryadam/quran-radio:<tag>` digest-for-digest (`docker buildx imagetools create --prefer-index=false`) and verifies the resulting digest.
6. Updates `ghcr.io/amryadam/quran-radio:latest` only when `<tag>` is a stable release (no `-prerelease` suffix) and is the highest stable `v*` tag in the repository, so rerunning an older tag never moves `latest` backwards.

### Job 2: `github-release`

Runs only after `promote-image` succeeds (`needs: promote-image`):

1. Fetches `scripts/release-notes` at the tagged commit through the GitHub contents API and runs it with `TAG`, `DIGEST`, `IMAGE`, and optional `HOTFIX_PR` / `HOTFIX_BRANCH`.
2. Groups merge commits (`Merge branch '<type>/<name>' into dev` and `Merge pull request #<n> from <owner>/<type>/<name>`) into four changelog sections, excluding `dev -> main` promotion merges and `main -> dev` back-merges:

| Section | Included branches |
| --- | --- |
| `Features` | `feature/*` |
| `Bug Fixes` | `fix/*`, `hotfix/*` |
| `Documentation` | `docs/*` |
| `Maintenance` | `chore/*` |

3. For hotfix-tip tags (where `prev_tag..tag` has no merge commits), emits a `Bug Fixes` entry from the hotfix PR metadata plus the hotfix commit subjects.
4. On normal releases, deduplicates any `hotfix/*` merge commit whose second parent matches an earlier stable `v*` tag so a previously released hotfix is never listed twice.
5. Appends the verified immutable pull reference (`docker pull ghcr.io/amryadam/quran-radio:<tag>@<digest>`) and creates or updates the GitHub Release (`--verify-tag`, setting `--prerelease`, `--latest`, or `--latest=false` to match the image rules).
