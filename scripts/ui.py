#!/usr/bin/env python3
"""Small UIAutomator helper for the emulator smoke test.

Usage:
    ui.py SERIAL dump
    ui.py SERIAL assert SUBSTRING
    ui.py SERIAL tap-desc CONTENT_DESC
    ui.py SERIAL tap-text TEXT
    ui.py SERIAL tap-class CLASS
    ui.py SERIAL center-desc CONTENT_DESC

Coordinates are read from the live uiautomator bounds, so the script works on
both the 3-button-nav phone and the gesture-nav emulator without fixed points.
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


def adb(serial, *args, check=True):
    return subprocess.run(
        ["adb", "-s", serial, *args],
        check=check,
        text=True,
        capture_output=True,
    )


def dump(serial):
    adb(serial, "shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return adb(serial, "shell", "cat", "/sdcard/ui.xml").stdout


def center(node):
    match = BOUNDS.search(node.attrib.get("bounds", ""))
    if not match:
        return None
    x1, y1, x2, y2 = map(int, match.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(serial, attribute, value):
    for node in ET.fromstring(dump(serial)).iter("node"):
        if node.attrib.get(attribute) == value:
            point = center(node)
            if point:
                return point
    return None


def tap(serial, point, label):
    if point is None:
        print(f"target not found: {label}", file=sys.stderr)
        sys.exit(1)
    adb(serial, "shell", "input", "tap", str(point[0]), str(point[1]))


def main():
    serial = sys.argv[1]
    command = sys.argv[2] if len(sys.argv) > 2 else "dump"

    if command == "dump":
        print(dump(serial))
    elif command == "assert":
        needle = sys.argv[3]
        xml = dump(serial)
        if needle not in xml:
            print(f"assert failed: {needle}", file=sys.stderr)
            sys.exit(1)
        print("ok")
    elif command == "assert-absent":
        needle = sys.argv[3]
        xml = dump(serial)
        if needle in xml:
            print(f"assert-absent failed: {needle}", file=sys.stderr)
            sys.exit(1)
        print("ok")
    elif command == "tap-desc":
        desc = sys.argv[3]
        tap(serial, find(serial, "content-desc", desc), f"content-desc={desc}")
    elif command == "tap-text":
        text = sys.argv[3]
        tap(serial, find(serial, "text", text), f"text={text}")
    elif command == "tap-class":
        cls = sys.argv[3]
        tap(serial, find(serial, "class", cls), f"class={cls}")
    elif command == "center-desc":
        point = find(serial, "content-desc", sys.argv[3])
        if point is None:
            sys.exit(1)
        print(f"{point[0]} {point[1]}")
    else:
        print(f"unknown command: {command}", file=sys.stderr)
        sys.exit(2)


if __name__ == "__main__":
    main()
