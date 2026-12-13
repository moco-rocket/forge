"""Compare variants against matched baseline games, never treating invalid games as losses."""
import argparse
import csv
import json
from pathlib import Path

def key(r):
    return (r["opponent"].removesuffix(".dck"), int(r["seed"]),
            int(r["baseline_seat"]), int(r["first_seat"]))

def score(r):
    if r["status"] != "ok":
        return None
    w = r["winner_seat"]
    return 0.5 if w is None or w == "" else int(int(w) == int(r["baseline_seat"]))

def compare(baseline, variant):
    controls = {key(r): r for r in baseline}
    if len(controls) != len(baseline) or len({key(r) for r in variant}) != len(variant):
        raise ValueError("duplicate comparison keys")
    results = {}
    for r in variant:
        o = key(r)[0]
        s = results.setdefault(o, dict(attempted=0, paired=0, invalid_or_missing=0,
            baseline_points=0, variant_points=0, improved=0, worsened=0, unchanged=0))
        s["attempted"] += 1
        c = controls.get(key(r))
        a, b = score(c) if c else None, score(r)
        if a is None or b is None:
            s["invalid_or_missing"] += 1
            continue
        s["paired"] += 1
        s["baseline_points"] += a
        s["variant_points"] += b
        s["improved"] += int(b > a)
        s["worsened"] += int(b < a)
        s["unchanged"] += int(b == a)
    return results

def main():
    p = argparse.ArgumentParser()
    p.add_argument("baseline", type=Path)
    p.add_argument("variants", nargs="+", type=Path)
    a = p.parse_args()
    with a.baseline.open() as f:
        baseline = list(csv.DictReader(f))
    for path in a.variants:
        print(path, json.dumps(compare(baseline, json.loads(path.read_text())["rows"]), sort_keys=True))

if __name__ == "__main__":
    main()
