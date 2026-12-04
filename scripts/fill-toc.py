#!/usr/bin/env python
"""Extract heading page numbers from the rendered PDF and write .tmp-report/toc-pages.json.

Usage:
    python scripts/fill-toc.py <report.pdf>          # write mapping
    python scripts/fill-toc.py <report.pdf> --check  # compare with existing mapping
"""
import json
import os
import re
import sys

from pypdf import PdfReader

PROJECT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BUILD = os.path.join(PROJECT, "scripts", "build-course-report.py")
TOC_JSON = os.path.join(PROJECT, ".tmp-report", "toc-pages.json")


def toc_items():
    text = open(BUILD, encoding="utf-8").read()
    block = text.split("TOC_ITEMS = [", 1)[1].split("]", 1)[0]
    items = []
    for m in re.finditer(r'\("([^"]+)",\s*([12])\)', block):
        items.append((m.group(1), int(m.group(2))))
    return items


def norm(s):
    return re.sub(r"\s+", "", s)


def main():
    pdf = sys.argv[1]
    check = "--check" in sys.argv
    items = toc_items()
    reader = PdfReader(pdf)
    pages = []
    for page in reader.pages:
        txt = page.extract_text() or ""
        pages.append([norm(line) for line in txt.splitlines() if line.strip()])
    found = {}
    missing = []
    for text, _level in items:
        target = norm(text)
        hit = None
        # TOC occupies pages 2-3; body headings start at page 3 (1-based index 2).
        for idx in range(2, len(pages)):
            lines = pages[idx]
            if any(line == target for line in lines):
                hit = idx + 1
                break
        if hit is None:
            missing.append(text)
        else:
            found[text] = hit
    if check:
        old = json.load(open(TOC_JSON, encoding="utf-8"))
        diff = {k: (old.get(k), v) for k, v in found.items() if old.get(k) != v}
        print("checked", len(found), "headings; mismatches:", diff or "none")
        return
    os.makedirs(os.path.dirname(TOC_JSON), exist_ok=True)
    json.dump(found, open(TOC_JSON, "w", encoding="utf-8"),
              ensure_ascii=False, indent=2)
    print("wrote", TOC_JSON, "with", len(found), "entries")
    if missing:
        print("missing:", missing)


if __name__ == "__main__":
    main()