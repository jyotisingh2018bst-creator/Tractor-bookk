"""Create the official updater metadata from the exact APK built by CI."""
from pathlib import Path
import hashlib
import json
import os
import re
import shutil
import subprocess

build = Path("app/build.gradle.kts").read_text()
code = int(re.search(r"\bversionCode\s*=\s*(\d+)", build).group(1))
name = re.search(r'\bversionName\s*=\s*"([^"]+)"', build).group(1)
pkg = re.search(r'\bapplicationId\s*=\s*"([^"]+)"', build).group(1)
assert pkg == "com.example"
assert 1 <= code <= 2100000000
out = Path("release-update")
out.mkdir(exist_ok=True)
apk = out / "TractorBook.apk"
shutil.copyfile("app/build/outputs/apk/debug/app-debug.apk", apk)
notes = subprocess.check_output(["git", "log", "-1", "--format=%s"], text=True).strip()
manifest = {
    "schema": 1, "packageName": pkg, "versionCode": code, "versionName": name,
    "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
    "sizeBytes": apk.stat().st_size, "notes": notes[:1000]
}
assert manifest["sizeBytes"] < 150 * 1024 * 1024
(out / "update.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")
with open(os.environ["GITHUB_OUTPUT"],"a") as output:
    output.write(f"tag=tractorbook-v{code}\nversion={name}\ncode={code}\n")
print(f"Prepared Tractor Book {name}, versionCode {code}, SHA-256 {manifest['sha256']}")
