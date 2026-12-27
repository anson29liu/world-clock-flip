#!/usr/bin/env python3
"""Generate version.json for World Clock Flip online updates.

Usage:
  python3 make_version_json.py --apk ../your_files/WorldClockFlip.apk \
      --apk-url https://github.com/anson29liu/world-clock-flip/releases/download/v1.10/WorldClockFlip.apk \
      --notes "What changed" --out version.json

versionCode/versionName are read from the APK with aapt2 when found
(../toolchain/...), otherwise pass --version-code/--version-name.
sha256 is computed from the APK file. This script never reads the
signing keystore or any private data.
"""
import argparse, hashlib, json, os, re, subprocess, sys

def apk_version(apk):
    here = os.path.dirname(os.path.abspath(__file__))
    candidates = [
        os.path.join(here, "..", "toolchain", "android-sdk",
                     "build-tools", "android-14", "aapt2"),
        "aapt2",
    ]
    for aapt2 in candidates:
        try:
            out = subprocess.run([aapt2, "dump", "badging", apk],
                                 capture_output=True, text=True, timeout=30)
        except Exception:
            continue
        m = re.search(r"versionCode='(\d+)' versionName='([^']*)'", out.stdout)
        if m:
            return int(m.group(1)), m.group(2)
    return None, None

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", required=True)
    ap.add_argument("--apk-url", required=True,
                    help="public HTTPS URL of the APK (GitHub Release asset)")
    ap.add_argument("--notes", default="")
    ap.add_argument("--out", default="version.json")
    ap.add_argument("--version-code", type=int)
    ap.add_argument("--version-name")
    a = ap.parse_args()

    code, name = apk_version(a.apk)
    code = a.version_code or code
    name = a.version_name or name
    if code is None or name is None:
        sys.exit("could not read version from APK; pass --version-code/--version-name")

    h = hashlib.sha256()
    with open(a.apk, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)

    data = {
        "versionCode": code,
        "versionName": name,
        "apkUrl": a.apk_url,
        "sha256": h.hexdigest(),
        "releaseNotes": a.notes,
    }
    with open(a.out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(json.dumps(data, ensure_ascii=False, indent=2))
    print("written:", a.out)

if __name__ == "__main__":
    main()
