#!/usr/bin/env python3
"""Builds app/src/main/res/raw/emoji_en.tsv, the keyboard's emoji list.

Sources (Unicode License v3, Unicode, Inc.): emoji-test.txt 17.0 for the emoji, their order and groups, and the
CLDR English annotations for search words ("lol", "love", "fire"...). Each output line is

    emoji<TAB>tone<TAB>name<TAB>search words

where tone is 1 when the emoji takes a skin tone by inserting the modifier after its first code point (the
keyboard applies the chosen tone at run time) and 0 otherwise. Skin-tone variants themselves are not listed.
Run from the repository root:

    python3 tools/build-emoji-list.py

The pinned sources are downloaded and their SHA-256 checked.
"""

import hashlib
import json
import sys
import urllib.request

EMOJI_TEST_URL = (
    "https://raw.githubusercontent.com/unicode-org/unicodetools/main/unicodetools/data/emoji/17.0/emoji-test.txt"
)
EMOJI_TEST_SHA256 = "1d8a944f88d7952f7ef7c5167fef3c67995bcae24543949710231b03a201acda"
ANNOTATIONS_URL = (
    "https://raw.githubusercontent.com/unicode-org/cldr-json/main/cldr-json/cldr-annotations-full/"
    "annotations/en/annotations.json"
)
ANNOTATIONS_SHA256 = "6b6b6e0e5f211bc31cf3fa39f385d80dea6cd19ee19bbc6db9071fce3ae5d360"
OUTPUT = "app/src/main/res/raw/emoji_en.tsv"
TONES = {chr(c) for c in range(0x1F3FB, 0x1F400)}
VS16 = "️"


def fetch(url, sha):
    with urllib.request.urlopen(url) as r:  # noqa: S310 (fixed https URL)
        data = r.read()
    digest = hashlib.sha256(data).hexdigest()
    if digest != sha:
        sys.exit(f"checksum mismatch for {url}: {digest}")
    return data.decode("utf-8")


def keywords_for(glyph, annotations):
    entry = annotations.get(glyph) or annotations.get(glyph.replace(VS16, "")) or {}
    return entry.get("default", [])


def parse_test_line(line):
    """(emoji, name) for a fully-qualified line of emoji-test.txt, else None."""
    code, sep, rest = line.partition(";")
    status, hash_sign, comment = rest.partition("#")
    if not sep or not hash_sign or status.strip() != "fully-qualified":
        return None
    # The comment is "<emoji> E<version> <name>".
    parts = comment.strip().split(" ", 2)
    if len(parts) < 3:
        return None
    glyph = "".join(chr(int(cp, 16)) for cp in code.split())
    return glyph, parts[2].strip()


def read_emoji(test):
    """(rows, all_glyphs): rows are (emoji, name, group, subgroup) without skin-tone variants or components."""
    group = subgroup = ""
    rows = []
    all_glyphs = set()
    for line in test.splitlines():
        if line.startswith("# group:"):
            group = line.split(":", 1)[1].strip()
        elif line.startswith("# subgroup:"):
            subgroup = line.split(":", 1)[1].strip()
        else:
            parsed = parse_test_line(line)
            if parsed:
                glyph, name = parsed
                all_glyphs.add(glyph)
                if group != "Component" and not any(ch in TONES for ch in glyph):
                    rows.append((glyph, name, group, subgroup))
    return rows, all_glyphs


def takes_tone(glyph, all_glyphs):
    rest = glyph[1:]
    if rest.startswith(VS16):
        rest = rest[1:]
    return glyph[0] + "\U0001F3FD" + rest in all_glyphs


def main():
    test = fetch(EMOJI_TEST_URL, EMOJI_TEST_SHA256)
    annotations = json.loads(fetch(ANNOTATIONS_URL, ANNOTATIONS_SHA256))["annotations"]["annotations"]
    rows, all_glyphs = read_emoji(test)
    toned = 0
    with open(OUTPUT, "w", encoding="utf-8", newline="\n") as out:
        for glyph, name, grp, sub in rows:
            tone = 1 if takes_tone(glyph, all_glyphs) else 0
            toned += tone
            words = [name, *keywords_for(glyph, annotations), grp.replace("&", "and"), sub.replace("-", " ")]
            search = " ".join(dict.fromkeys(w.lower().replace("\t", " ") for w in words if w))
            out.write(f"{glyph}\t{tone}\t{name}\t{search}\n")
    print(f"{OUTPUT}: {len(rows)} emoji, {toned} take a skin tone")


if __name__ == "__main__":
    main()
