#!/usr/bin/env python3
"""Run reproducible Forge CLI comparisons; fail closed on incomplete logs."""
import argparse
import hashlib
import json
import re
import subprocess
from pathlib import Path

WIN = re.compile(r"^Game Result: Game (\d+) ended in (\d+) ms\. (Ai\((\d+)\)-.+) has won!\s*$")
DRAW = re.compile(r"^Game Result: Game (\d+) ended in a Draw! Took (\d+) ms\.\s*$")
START = re.compile(r"^Starting Player: Ai\((\d+)\)-.+\s*$")
FIRST = re.compile(r"^Turn: Turn 1 \(Ai\((\d+)\)-.+\)\s*$")
STACK = re.compile(r"^\s*(?:at |Caused by: |Suppressed: )")
TURN = re.compile(r"^Game Outcome: Turn (\d+)\s*$")

def parse(log, expected, require_first=False):
    records = []
    turn = None
    first = None
    timeout = False
    for line in log.splitlines():
        if STACK.match(line) and (line.lstrip().startswith(("Caused by:", "Suppressed:")) or re.match(r"^\s+at [\w.$]+\(", line)):
            raise ValueError("Java exception trace in Forge log")
        explicit = START.match(line)
        if explicit:
            first = int(explicit[1])
        starter = FIRST.match(line)
        if starter and first is None:
            first = int(starter[1])
        t = TURN.match(line)
        if t:
            turn = int(t[1])
        if "Stopping slow match as draw" in line:
            timeout = True
        m, d = WIN.match(line), DRAW.match(line)
        if m or d:
            match = m or d
            records.append(dict(game=int(match[1]), winner_seat=int(m[4]) if m else None,
                                turns=turn, first_seat=first, elapsed_ms=int(match[2]), timed_out=timeout))
            turn, first, timeout = None, None, False
    if len(records) != expected or [r["game"] for r in records] != list(range(1, expected+1)):
        raise ValueError(f"Expected {expected} numbered games, got {len(records)}")
    if any(r["winner_seat"] not in (None, 1, 2) for r in records):
        raise ValueError("Unexpected player count")
    if require_first and any(r["first_seat"] not in (1, 2) and not r["timed_out"] for r in records):
        raise ValueError("Missing first-turn player in completed game")
    return records

def signature(records):
    return [{k:v for k,v in r.items() if k != "elapsed_ms"} for r in records]

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--runner", default="/vercel/mtg/simulate")
    p.add_argument("--deck-dir", type=Path, default=Path("/vercel/mtg/decks"))
    p.add_argument("--decks", nargs=2, required=True)
    p.add_argument("--seeds", nargs="+", type=int, default=[42])
    p.add_argument("--games", type=int, default=2)
    p.add_argument("--repeat", type=int, default=2)
    p.add_argument("--mc", choices=["off", "on", "max"], default="off")
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--timeout", type=int, default=240)
    a = p.parse_args()
    if a.games < 1 or a.repeat < 1: p.error("games/repeat must be positive")
    a.output.mkdir(parents=True, exist_ok=False)
    manifest = dict(decks=[dict(name=d, sha256=hashlib.sha256((a.deck_dir/d).read_bytes()).hexdigest())
                           for d in a.decks], games=a.games, seeds=a.seeds, mc=a.mc, runs=[])
    for seed in a.seeds:
        for repeat in range(a.repeat):
            cmd = [a.runner, "-d", *a.decks, "-n", str(a.games), "-s", str(seed), "-mc", a.mc]
            log = a.output / f"seed-{seed}-repeat-{repeat}.log"
            with log.open("w") as f:
                subprocess.run(cmd, stdout=f, stderr=subprocess.STDOUT, timeout=a.timeout, check=True)
            records = parse(log.read_text(errors="replace"), a.games, require_first=True)
            manifest["runs"].append(dict(seed=seed, repeat=repeat, command=cmd, games=records))
    manifest["outcome_reproducible"] = all(
        len({json.dumps(signature(r["games"]), sort_keys=True) for r in manifest["runs"] if r["seed"] == s}) == 1
        for s in a.seeds)
    (a.output/"manifest.json").write_text(json.dumps(manifest, indent=2))
    print(json.dumps({"outcome_reproducible":manifest["outcome_reproducible"],"runs":len(manifest["runs"])}))
    return 0 if manifest["outcome_reproducible"] else 1

if __name__ == "__main__":
    raise SystemExit(main())
