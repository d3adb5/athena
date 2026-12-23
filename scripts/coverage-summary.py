#!/usr/bin/env python3
"""Markdown summary of JaCoCo XML reports: NAME=PATH ... -> totals per report, then the classes missing most lines."""
import sys
import xml.etree.ElementTree as ET


def counters(node):
    out = {}
    for c in node.findall("counter"):
        missed, covered = int(c.get("missed")), int(c.get("covered"))
        out[c.get("type")] = (covered, missed + covered)
    return out


def pct(counts, kind):
    covered, total = counts.get(kind, (0, 0))
    return f"{100 * covered / total:.1f} %" if total else "-"


def main(args):
    print("| Module | Lines | Branches |\n|---|---|---|")
    worst = []
    for arg in args:
        name, path = arg.split("=", 1)
        report = ET.parse(path).getroot()
        print(f"| {name} | {pct(counters(report), 'LINE')} | {pct(counters(report), 'BRANCH')} |")
        for cls in report.iter("class"):
            covered, total = counters(cls).get("LINE", (0, 0))
            if total > covered:
                worst.append((covered - total, total, f"{name}: {cls.get('name').rsplit('/', 1)[-1]}"))
    print("\nMost lines missed:\n")
    for missed, total, label in sorted(worst)[:15]:
        print(f"- {label}: {-missed} of {total}")


if __name__ == "__main__":
    main(sys.argv[1:])
