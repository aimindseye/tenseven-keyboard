# Third-party notices

## Tabler Icons (MIT)

The launcher icon glyph (`cursor-text`) is from Tabler Icons, https://github.com/tabler/tabler-icons,
Copyright (c) 2020-2026 Paweł Kuna, MIT License.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
persons to whom the Software is furnished to do so, subject to the following conditions: The above copyright notice and
this permission notice shall be included in all copies or substantial portions of the Software. THE SOFTWARE IS
PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED.

## AOSP LatinIME word lists (Apache License 2.0)

`app/src/main/res/raw/words_en.tsv`, `words_en_gb.tsv`, `words_es.tsv`, `words_fr.tsv` and `words_de.tsv` are derived
from `dictionaries/en_US_wordlist.combined.gz`, `en_GB_wordlist.combined.gz`, `es_wordlist.combined.gz`, `fr_wordlist.combined.gz` and
`de_wordlist.combined.gz` of the Android Open Source Project's LatinIME keyboard (as kept by LineageOS, branch
`lineage-22.1`), Copyright (c) 2008 The Android Open Source Project, Apache License 2.0 (see LICENSE). Changes: the
50,000 (English) or 30,000 (others) most frequent entries kept, entries marked
possibly offensive or not a word removed, British spellings ranked above US ones in the UK list, reformatted as `word<TAB>frequency`. Regenerate with
`tools/build-word-list.py`, which pins the source by SHA-256.

## Unicode emoji data and CLDR annotations (Unicode License v3)

`app/src/main/res/raw/emoji_en.tsv` is derived from Unicode's `emoji-test.txt` 17.0 and the CLDR English emoji
annotations (`cldr-json`, `cldr-annotations-full/annotations/en`). Regenerate with `tools/build-emoji-list.py`.

Copyright © 1991-2026 Unicode, Inc. Distributed under the Unicode License v3 (https://www.unicode.org/license.txt):
permission is granted, free of charge, to any person obtaining a copy of the data files and associated documentation
to deal in them without restriction, including the rights to use, copy, modify, merge, publish, distribute, and/or
sell copies, provided that this copyright and permission notice appear with all copies or substantial portions of the
data files, and that associated documentation states that the data have been modified. The data files are provided
"as is", without warranty of any kind.
