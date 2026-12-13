"""Paired fixed-seat experiments. Every game is a fresh independent process."""
import argparse
import hashlib
import json
import subprocess
import time
from pathlib import Path
from audit import parse

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--runner", default="/vercel/mtg/simulate-patched")
    p.add_argument("--deck-dir", type=Path, default=Path("/vercel/mtg/decks"))
    p.add_argument("--decks", nargs=2, required=True)
    p.add_argument("--seeds", nargs="+", type=int, required=True)
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--timeout", type=int, default=75)
    p.add_argument("--game-timeout", type=int, default=45)
    a = p.parse_args()
    if len(set(a.seeds)) != len(a.seeds):
        p.error("seeds must be distinct")
    a.output.mkdir(parents=True, exist_ok=False)
    manifest = dict(decks=[dict(name=d, sha256=hashlib.sha256((a.deck_dir/d).read_bytes()).hexdigest()) for d in a.decks],
                    seeds=a.seeds, game_timeout=a.game_timeout, process_timeout=a.timeout, rows=[])
    def save():
        (a.output/"manifest.json").write_text(json.dumps(manifest, indent=2)+"\n")
    save()
    for seed in a.seeds:
        for first in (1, 2):
            for mode in ("off", "1", "2"):
                row = dict(seed=seed, first_seat=first, search=mode, status="invalid")
                cmd = [a.runner, "-d", *a.decks, "-independent", "-n", "1", "-s", str(seed),
                       "-first", str(first), "-search", mode, "-mc", "off", "-c", str(a.game_timeout), "-q"]
                row["command"] = cmd
                log = a.output / f"{seed}-{first}-{mode}.log"
                start = time.monotonic()
                try:
                    with log.open("w") as f:
                        subprocess.run(cmd, stdout=f, stderr=subprocess.STDOUT, timeout=a.timeout, check=True)
                    raw = log.read_text(errors="replace")
                    game = parse(raw, 1, require_first=True)[0]
                    expected = ["sequence-search" if mode == str(seat) else "heuristic" for seat in (1,2)]
                    modes = [line.rsplit(" = ",1)[-1] for line in raw.splitlines() if line.startswith("AI Mode: ")]
                    if game["timed_out"] or game["first_seat"] != first or modes != expected:
                        raise ValueError("Timeout, incorrect starting player, or incorrect AI modes")
                    row.update(game, status="ok")
                except (subprocess.SubprocessError, ValueError, OSError) as e:
                    row["error"] = str(e)
                row["wall_seconds"] = round(time.monotonic()-start,3)
                manifest["rows"].append(row)
                save()
                print(json.dumps({k:v for k,v in row.items() if k!="command"}), flush=True)
    return int(any(r["status"]!="ok" for r in manifest["rows"]))

if __name__ == "__main__":
    raise SystemExit(main())
