#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Compiles the app and its unit tests, and runs none of them. GitHub does this for every push and pull request.
# It needs JDK 21 and an Android SDK. If the platform or the build tools are missing there, Gradle loads them.
set -eu
cd "$(dirname "$0")/.."
./gradlew --console=plain :app:compileDebugUnitTestSources
