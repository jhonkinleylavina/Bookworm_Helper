"""Builds the word lists: words_common.txt and words_rare.txt in app/src/main/assets/.

Usage: python tools/make_words.py enable1.txt scowl60.txt

enable1.txt: public-domain ENABLE list, https://github.com/dolph/dictionary
scowl60.txt: http://app.aspell.net/create?max_size=60&spelling=US&spelling=GBs&spelling=GBz&max_variant=1&diacritic=strip&download=wordlist&encoding=utf-8&format=inline

Every usable ENABLE word goes in exactly one list: "common" if SCOWL (size 60) also has it, else "rare".
Both are ordered longest first, then A-Z, which the app relies on for fast loading.
"""
import pathlib, sys

ASSETS = pathlib.Path(__file__).parent.parent / "app/src/main/assets"


def usable(w):
    # 17 letters: 16 tiles, one of which may be "Qu". The game has no plain Q tile.
    return w.isascii() and w.isalpha() and w.islower() and 3 <= len(w) <= 17 and "q" not in w.replace("qu", "")


enable = {w for w in pathlib.Path(sys.argv[1]).read_text().split() if usable(w)}
notice, _, body = pathlib.Path(sys.argv[2]).read_text(encoding="utf-8").partition("\n---\n")
assert body, "SCOWL header not found"
scowl = set(body.split())
for name, words in (("common", enable & scowl), ("rare", enable - scowl)):
    out = ASSETS / f"words_{name}.txt"
    out.write_text("\n".join(sorted(words, key=lambda w: (-len(w), w))) + "\n", newline="\n")
    print(name, len(words))
(ASSETS / "THIRD_PARTY_NOTICES.txt").write_text(
    "Words come from the public-domain ENABLE list. They are split into common and rare\n"
    "using a SCOWL / ESDB word list, whose notice follows.\n\n" + notice.strip() + "\n",
    encoding="utf-8", newline="\n")
