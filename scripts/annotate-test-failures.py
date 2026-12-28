#!/usr/bin/env python3
"""Prints each failed test as a GitHub annotation, so that the pull request shows it without opening the log."""

import glob
import xml.etree.ElementTree as ET

FOLDERS = ("*/build/test-results", "*/build/outputs/androidTest-results")


def escape(text):
    return text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")


count = 0
for folder in FOLDERS:
    for path in sorted(glob.glob(f"{folder}/**/*.xml", recursive=True)):
        for case in ET.parse(path).getroot().iter("testcase"):
            for fault in [*case.findall("failure"), *case.findall("error")]:
                count += 1
                name = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}"
                lines = (fault.text or fault.get("message") or "").strip().splitlines()[:12]
                title = escape(name).replace(":", "%3A").replace(",", "%2C")
                print(f"::error title={title}::" + escape("\n".join(lines) or "failed"))
print(f"{count} failed tests")
