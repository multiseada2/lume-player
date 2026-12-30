#!/usr/bin/env python3
"""Measure rendered frames of Lume on a connected Android device."""
import argparse
import re
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("action", choices=("reset", "capture"))
parser.add_argument("--serial", help="ADB device serial when multiple devices are connected")
parser.add_argument("--output", type=Path, help="Save the raw gfxinfo capture")
args = parser.parse_args()
adb = ["adb"] + (["-s", args.serial] if args.serial else [])
command = adb + ["shell", "dumpsys", "gfxinfo", "com.joao.lume.square"]
if args.action == "reset":
    subprocess.run(command + ["reset"], check=True)
else:
    data = subprocess.check_output(command + ["framestats"], text=True)
    if args.output:
        args.output.write_text(data, encoding="utf-8")
    for label in (
        "Total frames rendered",
        "Janky frames",
        "50th percentile",
        "95th percentile",
        "99th percentile",
    ):
        match = re.search(r"^" + re.escape(label) + r":\s*(.+)$", data, re.MULTILINE)
        if not match:
            parser.exit(1, f"Métrica ausente no gfxinfo: {label}\n")
        print(f"{label}: {match[1]}")
        if label == "Total frames rendered" and int(match[1]) == 0:
            parser.exit(1, "Nenhum quadro medido. Abra o Lume e execute os gestos antes de capturar.\n")
