"""Gives every prayer paragraph its nikud from public-domain and CC0 sources.

Each Hebrew word of a paragraph is aligned (by consonants, ignoring matres lectionis) with a word of a free
source: the public-domain Tanach with Nikkud, the CC0 Siddur Edot HaMizrach and Heidenheim machzor, and our
transcriptions of siddurim printed before 1931 (data/*.json.gz). The word takes that source's vocalization;
where the paragraph's own form is attested in a free source, that form is kept. The wording, markup and
punctuation of the paragraph, and the Divine name, stay as they are.

A word no free source has gets our own nikud (data/own_nikud.json, keyed by paragraph and word). Headings,
instructions and notes worded otherwise than in a free source, and not written in the build scripts
themselves, are replaced by our own wording (data/rewrites.json). The build fails if anything is left
without one of these.
"""
import difflib, gzip, hashlib, json, os, re
from collections import defaultdict, Counter

from . import shva

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data")
CANT = re.compile("[\u0591-\u05AF]")                   # cantillation; meteg (U+05BD) stays
MARKS = re.compile("[\u0591-\u05C7]")
LIGHT = re.compile("[\u0591-\u05AF\u05BD]")            # cantillation and meteg
NIKUD = re.compile("[\u05B0-\u05BB\u05C1\u05C2\u05C7]")  # vowels and shin/sin dots
FINALS = str.maketrans("ךםןףץ", "כמנפצ")
WC = "\u05D0-\u05EA\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7"
WORD = re.compile(f"[{WC}]+")
PREFER = {"siddur_sefard.json": {"tanach", "scan"},
          "siddur_ashkenaz.json": {"tanach", "heidenheim", "marcstober", "scan"},
          "siddur_mizrach.json": {"tanach", "edot", "scan"}}


def skel(w):
    return MARKS.sub("", w).translate(FINALS)


def key(w):
    """Matching key: consonants without matres, so כל = כול, and every spelling of the Name alike."""
    s = skel(w)
    if s in ("יהוה", "יי", "ה", "יהו") or s.endswith("יהוה") and len(s) <= 6:
        return "#" + s[: len(s) - 4] if s.endswith("יהוה") else "#"
    return re.sub(r"(?<=.)[וי]", "", s) or s


def words(text):
    text = text.replace("ה'", "יהוה").replace("ה׳", "יהוה")
    return [w for w in WORD.findall(text) if re.search("[א-ת]", w)]


class Doc:
    def __init__(self, name, ws):
        self.name, self.w = name, ws


def load_sources():
    docs = []
    for f in ("tanach.json.gz", "siddurim.json.gz"):
        with gzip.open(os.path.join(DATA, f), "rt", encoding="utf-8") as fh:
            docs += [Doc(d["n"], d["w"].split(" ") if d["w"] else []) for d in json.load(fh)]
    return docs


class Index:
    def __init__(self, docs):
        self.docs = docs
        self.keys = [[key(w) for w in d.w] for d in docs]
        self.grams, self.grams2 = defaultdict(list), defaultdict(list)
        self.lex, self.lexm = defaultdict(Counter), set()
        for d in docs:
            for w in d.w:
                self.lex[skel(w)][LIGHT.sub("", w)] += 1
                self.lexm.add(w)
                self.lexm.add(CANT.sub("", w))
        for di, ks in enumerate(self.keys):
            if not docs[di].name.startswith("tanach"):
                for i in range(len(ks) - 1):
                    self.grams2[tuple(ks[i:i + 2])].append((di, i))
            for i in range(len(ks) - 2):
                self.grams[tuple(ks[i:i + 3])].append((di, i))

    def lexicon(self, w):
        """The word's own form, if a free source has it with the same reading (cantillation and meteg aside)."""
        want = LIGHT.sub("", w)
        return want if want in self.lex.get(skel(w), ()) else None

    def attested(self, w):
        """The paragraph's own form of a word, if a free source has exactly that form."""
        bare = w.rstrip("'׳")
        tail = w[len(bare):]
        if bare in self.lexm:
            return w
        if CANT.sub("", bare) in self.lexm:
            return CANT.sub("", bare) + tail
        if LIGHT.sub("", bare) in self.lex.get(skel(bare), ()):
            return LIGHT.sub("", bare) + tail
        return None

    def exact(self, seq, prefer):
        for di, i in self.grams2.get(tuple(seq[:2]), ()):
            if self.docs[di].name.split(":")[0] in prefer and self.keys[di][i:i + len(seq)] == seq:
                return di, i
        return None

    def best(self, ks, free, prefer):
        votes = Counter()
        for i in range(len(ks) - 2):
            if not (free[i] and free[i + 1] and free[i + 2]):
                continue
            hits = self.grams.get(tuple(ks[i:i + 3]), ())
            if len(hits) > 400:                           # too common a phrase to place
                continue
            for di, p in hits:
                votes[(di, p - i)] += 1
        if not votes:
            return None
        (di, off), v = max(votes.items(), key=lambda kv: kv[1] + (
            0.5 if self.docs[kv[0][0]].name.split(":")[0] in prefer else 0))
        return (di, off) if v >= 2 else None


def align(index, own, html, prefer):
    """(new html, words left without a source) for one paragraph."""
    toks = re.split(f"(<[^>]+>|[{WC}]+(?:'|׳)?)", html)
    wi = [i for i, t in enumerate(toks) if t and not t.startswith("<") and re.search("[א-ת]", t)]
    app_w = [toks[i] for i in wi]
    ks = [key("יהוה") if w in ("ה'", "ה׳") else key(w) for w in app_w]
    n = len(ks)
    src, free = [None] * n, [True] * n
    for _ in range(40):
        b = index.best(ks, free, prefer)
        if not b:
            break
        di, off = b
        dk = index.keys[di]
        lo, hi = max(0, off - 3), min(len(dk), off + n + 3)
        got = 0
        for a, bb, size in difflib.SequenceMatcher(None, ks, dk[lo:hi], autojunk=False).get_matching_blocks():
            if size < 2 and not (size == 1 and n <= 3):
                continue
            for k in range(size):
                if free[a + k]:
                    src[a + k], free[a + k] = (di, lo + bb + k), False
                    got += 1
        if not got:
            break
    j = 0                                                 # short runs still missing: an exact sequence
    while j < n:
        if not free[j]:
            j += 1
            continue
        e = j
        while e < n and free[e]:
            e += 1
        if 2 <= e - j <= 3:
            hit = index.exact(ks[j:e], prefer)
            if hit:
                for k in range(e - j):
                    src[j + k], free[j + k] = (hit[0], hit[1] + k), False
        j = e
    pkey = hashlib.sha1(html.encode("utf-8")).hexdigest()[:16]
    missing = []

    def ours(j, w, fallback):
        form = own.get(f"{pkey}|{j}") or fallback(w)
        if form:
            return form
        missing.append((pkey, j, w))
        return w

    for j, i in enumerate(wi):
        w = app_w[j]
        if src[j] is None:
            if not ks[j].startswith("#") and MARKS.search(w):     # not the Name or an unpointed label
                toks[i] = ours(j, w, index.lexicon)
            continue
        sw = index.docs[src[j][0]].w[src[j][1]]
        if MARKS.search(w) and len(NIKUD.findall(sw)) < len(NIKUD.findall(w)) / 2:
            toks[i] = ours(j, w, index.attested)                  # the source has this word unpointed
            continue
        if ks[j].startswith("#"):
            continue                                              # the paragraph's spelling of the Name
        if skel(sw) != skel(w):
            toks[i] = ours(j, w, index.lexicon)                   # another spelling: keep the paragraph's
            continue
        toks[i] = sw + (w[len(w.rstrip("'׳")):] if w.endswith(("'", "׳")) else "")
        if toks[i] != w:
            a = index.attested(w)
            if a:
                toks[i] = a
    if "֒" in html:                                  # the style that marks sheva na: our own marks
        for k, i in enumerate(wi):
            if not ks[k].startswith("#"):
                toks[i] = shva.mark_word(toks[i].replace("֒", ""))
    return "".join(toks), missing


_INDEX = None
_TOOLS = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
_CODE = "".join(open(os.path.join(_TOOLS, f), encoding="utf-8").read()
                for f in sorted(os.listdir(_TOOLS)) if f.endswith(".py")).replace('\\"', '"')


def ours(html):
    """Our own wording: an instruction or note written in the build scripts themselves."""
    return re.sub(r"<[^>]+>", "", html).strip().rstrip(":.") in _CODE


def apply(siddur, name):
    """Gives siddur (the parsed assets file `name`) its public-domain nikud and our own instructions."""
    global _INDEX
    if _INDEX is None:
        _INDEX = Index(load_sources())
    own = json.load(open(os.path.join(DATA, "own_nikud.json"), encoding="utf-8"))
    rewrites = json.load(open(os.path.join(DATA, "rewrites.json"), encoding="utf-8"))
    cache, checked, missing, unwritten = {}, {}, [], []
    for sv in siddur["services"]:
        for p in sv["parts"]:
            for it in p["items"]:
                h = hashlib.sha1(it["t"].encode("utf-8")).hexdigest()[:16]
                if it["k"] != "p":
                    if h in rewrites:
                        it["t"] = rewrites[h]
                    elif len(words(re.sub(r"<[^>]+>", " ", it["t"]))) > 3 and not ours(it["t"]):
                        if it["t"] not in checked:
                            checked[it["t"]] = align(_INDEX, {}, it["t"], PREFER[name])[1]
                        if checked[it["t"]]:
                            unwritten.append((sv["id"], p["title"], it["t"]))
                    continue
                if it["t"] not in cache:
                    cache[it["t"]] = align(_INDEX, own, it["t"], PREFER[name])
                it["t"], m = cache[it["t"]]
                missing += m
    problems = [f"no free source or own nikud: {w} ({k}|{j})" for k, j, w in dict.fromkeys(missing)]
    problems += [f"instruction not rewritten ({s} / {p}): {re.sub(r'<[^>]+>', '', t)[:80]}" for s, p, t in unwritten]
    if problems:
        raise SystemExit(f"{name}: {len(problems)} problems\n" + "\n".join(problems[:200]))
