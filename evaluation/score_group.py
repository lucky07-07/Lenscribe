"""Score the fixed synthetic panel. Script coverage and word error are separate."""
from pathlib import Path
import re
import sys
import unicodedata


def words(text):
    return "".join(c if unicodedata.category(c)[0] in "LMN" else " " for c in text.casefold()).split()


def edits(a, b):
    d = list(range(len(b) + 1))
    for x in a:
        row = [d[0] + 1]
        for j, y in enumerate(b):
            row.append(min(d[j + 1] + 1, row[j] + 1, d[j] + (x != y)))
        d = row
    return d[-1]


def language(text):
    hindi = bool(re.search(r"[\u0900-\u097f]", text))
    english = bool(re.search("[a-zA-Z]", text))
    return ("mix" if english else "hi") if hindi else ("en" if english else "empty")


def score(label, hypotheses, refs):
    if len(hypotheses) != len(refs):
        raise ValueError(f"{label} has {len(hypotheses)} rows for {len(refs)} references. Check alignment.")
    for lang in ("en", "hi", "mix", "all"):
        pairs = [(text, ref, code) for text, (_, code, ref) in zip(hypotheses, refs)
                 if code == lang or lang == "all"]
        correct = sum(language(text) == code for text, _, code in pairs)
        error = sum(edits(words(ref), words(text)) for text, ref, _ in pairs)
        total = sum(len(words(ref)) for _, ref, _ in pairs)
        print(f"{label:10} {lang:4} script {correct}/{len(pairs)}    edits {error}/{total}")


def main(log):
    truth = [row.split("\t") for row in Path("tests/meeting.tsv").read_text(encoding="utf8").splitlines()
             if row.split("\t")[1] != "roman"]
    body = Path(log).read_text(encoding="utf-8-sig")
    # The 5.0 default run appends a separate paced, single-speaker replay.
    if "Route @" in body:
        body = body.split("Mixed route ", 1)[0]
    streaming = re.findall(r"^Streaming @(\d+) \S+ (.*)$", body, re.M)
    saved = re.findall(r"^Synthetic (\d+) @(\d+) S\d+ (.*)$", body, re.M)
    cleaned = re.findall(r"^Original-language view \S+ (.*)$", body, re.M)
    if [int(i) for i, _, _ in saved] != list(range(1, len(truth)+1)):
        raise ValueError("Unexpected number or order of saved segments")
    if streaming:
        if [at for at, _ in streaming] != [at for _, at, _ in saved]:
            raise ValueError("Streaming and saved turn start times differ")
        score("streaming", [text for _, text in streaming], truth)
    score("saved", cleaned, truth)
    if "Route @" in body:
        routes = re.findall(r"^Route @(\d+) (\w+)$", body, re.M)
        if [t for t, _ in routes] != [at for _, at, _ in saved]:
            raise ValueError("Speech routes and saved intervals differ")
        if {route for _, route in routes} != {"ENGLISH", "HINDI", "HINGLISH"}:
            raise ValueError("The replay did not exercise all three speech models")
        specialists = [i for i, (_, route) in enumerate(routes) if route == "ENGLISH"]
        clipped = [i + 1 for i in specialists if words(cleaned[i])[:2] != words(truth[i][2])[:2]]
        if clipped:
            raise ValueError(f"Unexpected opening words in English specialist turns {clipped}")
        print(f"PASS all three speech routes and {len(specialists)} English specialist openings")


if __name__ == "__main__":
    main(sys.argv[1])
