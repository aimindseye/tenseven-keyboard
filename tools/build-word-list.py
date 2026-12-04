#!/usr/bin/env python3
"""Builds app/src/main/res/raw/words_en.tsv, the keyboard's English word list.

Source: the AOSP LatinIME English wordlist (Apache License 2.0, The Android Open Source Project), as kept by
LineageOS. Each output line is "word<TAB>frequency" (frequency 1-255, higher is more common), most common first.
Words AOSP marks possibly offensive or not a word are left out; so are entries with digits or symbols other than
an apostrophe or a hyphen inside a word. Run from the repository root:

    python3 tools/build-word-list.py

The pinned source is downloaded and its SHA-256 checked.
"""

import gzip
import hashlib
import io
import sys
import urllib.request

SOURCE_URL = (
    "https://raw.githubusercontent.com/LineageOS/android_packages_inputmethods_LatinIME/"
    "lineage-22.1/dictionaries/en_US_wordlist.combined.gz"
)
SOURCE_SHA256 = "0f78dd455b532be169a23f233227b811fabced4b5bd7fc9c40cc05839793bcbd"
OUTPUT = "app/src/main/res/raw/words_en.tsv"
MAX_WORDS = 50_000


def is_word(word):
    """Letters, with single apostrophes or hyphens only between letters ("don't", "well-known")."""
    parts = word.replace("'", "-").split("-")
    return all(part.isascii() and part.isalpha() for part in parts)


def fields_of(line):
    """The comma-separated key=value fields of a wordlist line."""
    out = {}
    for item in line.strip().split(","):
        key, sep, value = item.partition("=")
        if sep:
            out[key] = value
    return out


def read_source():
    with urllib.request.urlopen(SOURCE_URL) as r:  # noqa: S310 (fixed https URL)
        data = r.read()
    digest = hashlib.sha256(data).hexdigest()
    if digest != SOURCE_SHA256:
        sys.exit(f"source checksum mismatch: {digest}")
    return gzip.GzipFile(fileobj=io.BytesIO(data)).read().decode("utf-8")


def main():
    entries = {}
    for line in read_source().splitlines():
        if not line.startswith(" word="):
            continue
        fields = fields_of(line)
        word = fields.get("word", "")
        if fields.get("possibly_offensive") == "true" or fields.get("not_a_word") == "true":
            continue
        if not is_word(word) or (len(word) == 1 and word not in ("a", "I")):
            continue
        freq = int(fields.get("f", "0") or 0)
        if freq <= 0:
            continue
        entries[word] = max(freq, entries.get(word, 0))
    ranked = sorted(entries.items(), key=lambda kv: (-kv[1], kv[0]))[:MAX_WORDS]
    with open(OUTPUT, "w", encoding="utf-8", newline="\n") as out:
        out.write("".join(f"{w}\t{f}\n" for w, f in ranked))
    print(f"{OUTPUT}: {len(ranked)} words")


if __name__ == "__main__":
    main()
