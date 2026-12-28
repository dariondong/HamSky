#!/usr/bin/env python3
"""Fail the smoke test when the combined satellite library regresses."""
import re
import sys

path = sys.argv[1] if len(sys.argv) > 1 else "screens/ui-catalog.xml"
xml = open(path, encoding="utf-8", errors="ignore").read()
match = re.search(r'text="(\d+) 颗"', xml)
count = int(match.group(1)) if match else 0
print(f"catalog satellite count: {count}")
if count < 110:
    print("satellite library looks incomplete", file=sys.stderr)
    raise SystemExit(1)
