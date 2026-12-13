"""Generate an explicit equal-size main-deck swap, preserving the sideboard."""
import argparse
from collections import Counter
from pathlib import Path

def parse_change(text):
    count, sep, name = text.partition(":")
    if not sep or not name.strip() or not count.isdigit() or int(count) <= 0:
        raise ValueError("use positive COUNT:CARD NAME")
    return int(count), name.strip()

def swap_cards(text, remove, add):
    lines = text.splitlines(keepends=True)
    starts = [i for i,l in enumerate(lines) if l.strip() == "[Main]"]
    if len(starts) != 1:
        raise ValueError("expected one [Main] section")
    start = starts[0]
    end = next((i for i in range(start+1,len(lines)) if lines[i].strip().startswith("[")),len(lines))
    cards = Counter()
    for line in lines[start+1:end]:
        if not line.strip():
            continue
        count, sep, name = line.strip().partition(" ")
        if not sep or not name or not count.isdigit() or int(count)<=0:
            raise ValueError("expected COUNT CARD NAME in [Main]")
        cards[name] += int(count)
    if sum(cards.values()) != 60:
        raise ValueError("expected exactly 60 main cards")
    removed = Counter()
    added = Counter()
    for n,c in remove:
        if n<=0: raise ValueError("nonpositive removal")
        removed[c] += n
    for n,c in add:
        if n<=0: raise ValueError("nonpositive addition")
        added[c] += n
    if not removed or sum(removed.values()) != sum(added.values()) or removed.keys() & added.keys():
        raise ValueError("require equal positive, disjoint additions and removals")
    for c,n in removed.items():
        if cards[c]<n: raise ValueError("not enough copies of "+c)
        cards[c] -= n
    cards.update(added)
    if sum(cards.values()) != 60:
        raise ValueError("main size changed")
    # Card legality and combined main/sideboard copy limits require format-aware validation.
    return "".join(lines[:start+1]) + "".join(f"{n} {c}\n" for c,n in cards.items() if n) + "".join(lines[end:])

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("source",type=Path)
    p.add_argument("output",type=Path)
    p.add_argument("--remove",action="append",required=True)
    p.add_argument("--add",action="append",required=True)
    a=p.parse_args()
    try:
        result=swap_cards(a.source.read_text(),[parse_change(s) for s in a.remove],[parse_change(s) for s in a.add])
        with a.output.open("x") as f: f.write(result)
    except (ValueError,OSError) as e:
        p.error(str(e))

if __name__=="__main__":
    main()
