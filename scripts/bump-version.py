#!/usr/bin/env python3
"""Increment the Android app version before each release.

Increments both the Android versionCode (by 1) and the semantic versionName
patch component in app/build.gradle.kts. The engine's own tsubasa version is
tracked separately in README and the native AAR.
"""
from pathlib import Path
import re
import sys

if len(sys.argv) > 1 and sys.argv[1] in ("-h", "--help"):
    print("Usage: python3 scripts/bump-version.py  (increments versionCode and patch versionName)")
    raise SystemExit(0)

path = Path(__file__).resolve().parent.parent / "app" / "build.gradle.kts"
text = path.read_text(encoding="utf-8")

code_match = re.search(r"versionCode\s*=\s*(\d+)", text)
name_match = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', text)
if not code_match or not name_match:
    sys.exit("Could not find versionCode/versionName in app/build.gradle.kts")

old_code = int(code_match.group(1))
major, minor, patch = (int(x) for x in name_match.groups())
new_code = old_code + 1
new_name = f"{major}.{minor}.{patch + 1}"

text = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {new_code}", text, count=1)
text = re.sub(r'versionName\s*=\s*"\d+\.\d+\.\d+"', f'versionName = "{new_name}"', text, count=1)
path.write_text(text, encoding="utf-8")
print(f"{old_code} / {major}.{minor}.{patch} -> {new_code} / {new_name}")
