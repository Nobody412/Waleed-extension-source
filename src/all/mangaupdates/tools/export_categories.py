#!/usr/bin/env python3
"""
Downloads every MangaUpdates category (tag) so you can sort them into groups.

Usage (needs Python 3, nothing to install):
    python export_categories.py

It writes categories.txt next to this script: one tag per line, most used first.
Open it, then copy tags under the right [Group] heading in CategoryAssignments.kt.
Add "--usage" to also write the number of series using each tag (as "Tag Name<TAB>1234").
"""
import json
import sys
import time
import urllib.request
from pathlib import Path

URL = "https://api.mangaupdates.com/v1/categories/search"
PER_PAGE = 50
MAX_PAGES = 200  # safety limit; the loop stops by itself at the last page


def fetch_page(page):
    body = json.dumps({"perpage": PER_PAGE, "orderby": "usage", "page": page}).encode()
    request = urllib.request.Request(
        URL,
        data=body,
        headers={"Content-Type": "application/json", "User-Agent": "mangaupdates-tag-export"},
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def collect(fetch=fetch_page, pause=0.4):
    seen = {}
    for page in range(1, MAX_PAGES + 1):
        results = fetch(page).get("results", [])
        added = 0
        for item in results:
            record = item["record"]
            key = record["category"].strip().lower()
            if key and key not in seen:
                seen[key] = (record["category"].strip(), record.get("usage"))
                added += 1
        print(f"page {page}: {len(results)} tags, {added} new, {len(seen)} total")
        if not results or added == 0:
            break
        time.sleep(pause)
    return list(seen.values())


def main():
    with_usage = "--usage" in sys.argv
    tags = collect()
    if not tags:
        sys.exit("No tags came back; check your connection and try again.")
    lines = [f"{name}\t{usage}" if with_usage else name for name, usage in tags]
    out = Path(__file__).with_name("categories.txt")
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Wrote {len(tags)} tags to {out}")


if __name__ == "__main__":
    main()
