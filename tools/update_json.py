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
