"""Balanced fixed-seed, fixed-play/draw and seat-swapped matchup experiments."""
import argparse
import hashlib
import itertools
import json
import subprocess
from pathlib import Path
from audit import parse

def schedule(opponents, seeds):
    return itertools.product(opponents, seeds, (1, 2), (1, 2))

def summarize(rows):
    result = {}
    for r in rows:
        s = result.setdefault(r["opponent"], dict(valid=0, invalid=0, wins=0, losses=0, draws=0,
                                                on_play=0, on_play_wins=0, on_draw=0, on_draw_wins=0))
        if r["status"] != "ok":
            s["invalid"] += 1
            continue
        s["valid"] += 1
        outcome = "draws" if r["winner_seat"] is None else "wins" if r["winner_seat"] == r["baseline_seat"] else "losses"
        s[outcome] += 1
        side = "on_play" if r["baseline_seat"] == r["first_seat"] else "on_draw"
        s[side] += 1
        s[side + "_wins"] += int(outcome == "wins")
    return result

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--runner", default="/vercel/mtg/simulate-patched")
    p.add_argument("--baseline", required=True)
    p.add_argument("--opponents", nargs="+", required=True)
    p.add_argument("--seeds", nargs="+", type=int, required=True)
    p.add_argument("--output", type=Path, required=True)
    a = p.parse_args()
    names = [a.baseline, *a.opponents]
    if len(set(a.opponents)) != len(a.opponents) or len(set(a.seeds)) != len(a.seeds):
        p.error("distinct opponents and seeds required")
    if any(Path(n).name != n or not n.endswith(".dck") for n in names):
        p.error("use .dck filenames in /vercel/mtg/decks")
    deck_dir = Path("/vercel/mtg/decks")
    hashes = {n: hashlib.sha256((deck_dir / n).read_bytes()).hexdigest() for n in names}
    a.output.mkdir(parents=True, exist_ok=False)
    manifest = dict(deck_sha256=hashes, rows=[])
    def save():
        (a.output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    save()
    for i, (opp, seed, seat, first) in enumerate(schedule(a.opponents, a.seeds)):
        decks = [a.baseline, opp] if seat == 1 else [opp, a.baseline]
        cmd = [a.runner, "-d", *decks, "-independent", "-n", "1", "-s", str(seed),
               "-first", str(first), "-search", "off", "-mc", "off", "-c", "45", "-q"]
        row = dict(opponent=opp, seed=seed, baseline_seat=seat, first_seat=first, status="invalid", command=cmd)
        log = a.output / f"{i:04d}.log"
        try:
            with log.open("w") as f:
                subprocess.run(cmd, stdout=f, stderr=subprocess.STDOUT, timeout=75, check=True)
            raw = log.read_text(errors="replace")
            game = parse(raw, 1, require_first=True)[0]
            modes = [l.rsplit(" = ", 1)[-1] for l in raw.splitlines() if l.startswith("AI Mode: ")]
            if game["first_seat"] != first or game["timed_out"] or modes != ["heuristic", "heuristic"]:
                raise ValueError("wrong seat, timeout or wrong AI mode")
            row.update(game, status="ok")
        except (ValueError, OSError, subprocess.SubprocessError) as e:
            row["error"] = str(e)
        manifest["rows"].append(row)
        save()
        print(json.dumps({k:v for k,v in row.items() if k!="command"}), flush=True)
    print(json.dumps(summarize(manifest["rows"]), indent=2))
    return int(any(r["status"] != "ok" for r in manifest["rows"]))

if __name__ == "__main__":
    raise SystemExit(main())
