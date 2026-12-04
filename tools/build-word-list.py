#!/usr/bin/env python3
"""Builds app/src/main/res/raw/words_<language>.tsv, the keyboard's word lists.

Source: the AOSP LatinIME wordlists (Apache License 2.0, The Android Open Source Project), as kept by LineageOS.
Each output line is "word<TAB>frequency" (frequency 1-255, higher is more common), most common first. Words AOSP
marks possibly offensive or not a word are left out; so are entries with digits or symbols other than an apostrophe
or a hyphen inside a word. Run from the repository root:

    python3 tools/build-word-list.py            # every language
    python3 tools/build-word-list.py de en_gb   # only these

The pinned sources are downloaded and their SHA-256 checked.
"""

import gzip
import hashlib
import io
import sys
import urllib.request

SOURCE_BASE = (
    "https://raw.githubusercontent.com/LineageOS/android_packages_inputmethods_LatinIME/lineage-22.1/dictionaries/"
)
# language: (source file, SHA-256, words kept). English (US, or UK with British spelling) is the main list; the
# others add to it, so they are smaller.
SOURCES = {
    "en": ("en_US_wordlist.combined.gz", "0f78dd455b532be169a23f233227b811fabced4b5bd7fc9c40cc05839793bcbd", 50_000),
    "en_gb": ("en_GB_wordlist.combined.gz", "2d8555b0f1e256be9953a4575595f2fc76d559bffdf3fa4c9bd7f263185d9b58", 50_000),
    "es": ("es_wordlist.combined.gz", "889ad52bce2933e2a30a0560b8d5a76f5334500e776a7db7c7cb3e9e79fc2652", 30_000),
    "fr": ("fr_wordlist.combined.gz", "cc917a0a81acab0ea12089c2fb06b5c6be98c75f23a7605bfdbbeb698abfd65e", 30_000),
    "de": ("de_wordlist.combined.gz", "07ae553cd55f9901412065bad7617379908ed5f2a701d226ffde85a9b8ffd5c0", 30_000),
}
OUTPUT = "app/src/main/res/raw/words_{}.tsv"

# The UK list still has many US spellings, some ranked above the British ones ("color" over "colour"). For these
# endings, when both spellings are in the UK list, the British one takes the higher rank. Both stay in the list.
US_TO_UK_ENDINGS = (
    ("or", "our"), ("ors", "ours"), ("ored", "oured"), ("oring", "ouring"), ("orite", "ourite"),
    ("orites", "ourites"), ("orful", "ourful"), ("orable", "ourable"),
    ("ize", "ise"), ("izes", "ises"), ("ized", "ised"), ("izing", "ising"), ("ization", "isation"),
    ("izations", "isations"), ("izer", "iser"), ("izers", "isers"),
    ("yze", "yse"), ("yzed", "ysed"), ("yzes", "yses"), ("yzing", "ysing"),
    ("eled", "elled"), ("eling", "elling"), ("eler", "eller"), ("elers", "ellers"),
    ("og", "ogue"), ("ogs", "ogues"),
)
# Different words that only look like a US/UK pair.
NOT_SPELLING_PAIRS = frozenset(
    ("prize", "prizes", "prized", "prizing", "seize", "scored", "scoring", "pored", "poring", "shoer", "shoers")
)


def is_word(word):
    """Letters, with single apostrophes or hyphens only between letters ("don't", "well-known")."""
    parts = word.replace("'", "-").split("-")
    return all(part.isalpha() for part in parts)


def fields_of(line):
    """The comma-separated key=value fields of a wordlist line."""
    out = {}
    for item in line.strip().split(","):
        key, sep, value = item.partition("=")
        if sep:
            out[key] = value
    return out


def read_source(name, sha256):
    with urllib.request.urlopen(SOURCE_BASE + name) as r:  # noqa: S310 (fixed https URL)
        data = r.read()
    digest = hashlib.sha256(data).hexdigest()
    if digest != sha256:
        sys.exit(f"{name}: checksum mismatch: {digest}")
    return gzip.GzipFile(fileobj=io.BytesIO(data)).read().decode("utf-8")


def uk_spelling(word, entries):
    """The British spelling of [word] when it is a US spelling and both are in [entries], else None."""
    if len(word) < 5 or word in NOT_SPELLING_PAIRS:
        return None
    for us, uk in US_TO_UK_ENDINGS:
        if word.endswith(us):
            british = word[: -len(us)] + uk
            if british in entries:
                return british
    return None


def prefer_uk_spelling(entries):
    """Ranks each British spelling just above its US one."""
    # Only values of words already in the dict change, so iterating it directly is safe.
    for word in entries:
        british = uk_spelling(word, entries)
        if british:
            top = max(entries[word], entries[british])
            entries[british] = top
            entries[word] = max(1, min(entries[word], top - 1))


def build(language):
    name, sha256, max_words = SOURCES[language]
    entries = {}
    for line in read_source(name, sha256).splitlines():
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
    if language == "en_gb":
        prefer_uk_spelling(entries)
    ranked = sorted(entries.items(), key=lambda kv: (-kv[1], kv[0]))[:max_words]
    output = OUTPUT.format(language)
    with open(output, "w", encoding="utf-8", newline="\n") as out:
        out.write("".join(f"{w}\t{f}\n" for w, f in ranked))
    print(f"{output}: {len(ranked)} words")


def main(languages):
    unknown = [lang for lang in languages if lang not in SOURCES]
    if unknown:
        sys.exit(f"unknown language(s): {', '.join(unknown)}; known: {', '.join(SOURCES)}")
    for language in languages or SOURCES:
        build(language)


if __name__ == "__main__":
    main(sys.argv[1:])
