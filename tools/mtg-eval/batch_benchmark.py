"""Run independently seeded games in one JVM, retaining validated per-job results."""
import argparse
import hashlib
import json
import re
import subprocess
import time
from pathlib import Path
from audit import parse
from meta_benchmark import schedule, summarize

def parse_batch(raw, jobs):
    if re.search(r"^(?:Exception in thread |(?:[\w$]+\.)+[\w$]*(?:Exception|Error)(?::|$))", raw, re.M):
        raise ValueError("Java exception in batch log")
    rows = []
    # Reject unexpected, duplicated, missing or interleaved markers.
    markers = list(re.finditer(r"^Batch (Begin|End): (\d+)(?: (\d+) ([12]))?$", raw, re.M))
    if len(markers) != 2 * len(jobs):
        raise ValueError("incomplete batch markers")
    for i, job in enumerate(jobs):
        begin, end = markers[2*i:2*i+2]
        if begin.groups() != ("Begin",str(i),str(job["seed"]),str(job["first_seat"])) or end.groups() != ("End",str(i),None,None):
            raise ValueError("incorrect batch job identity")
        game_log = raw[begin.end():end.start()]
        game = parse(game_log, 1, require_first=True)[0]
        modes = [l.rsplit(" = ", 1)[-1] for l in game_log.splitlines() if l.startswith("AI Mode: ")]
        if game["timed_out"] or game["first_seat"] != job["first_seat"] or modes != ["heuristic","heuristic"]:
            raise ValueError("invalid game")
        rows.append(dict(job, **{k:v for k,v in game.items() if k!="first_seat"}, status="ok"))
    return rows

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--runner",default="/vercel/mtg/simulate-patched")
    p.add_argument("--baseline",required=True)
    p.add_argument("--opponents",nargs="+",required=True)
    p.add_argument("--seeds",nargs="+",type=int,required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--batch-size",type=int,default=16)
    a=p.parse_args()
    if len(set(a.opponents))!=len(a.opponents) or len(set(a.seeds))!=len(a.seeds) or not 1<=a.batch_size<=100 or min(a.seeds)<0:
        p.error("require distinct opponents/seeds, nonnegative seeds, and batch size 1-100")
    decks=[a.baseline,*a.opponents]
    if any(Path(n).name!=n or not n.endswith(".dck") or n.startswith("-") or any(c in n for c in "\r\n\t") for n in decks):
        p.error("invalid deck filename")
    hashes={n:hashlib.sha256((Path("/vercel/mtg/decks")/n).read_bytes()).hexdigest() for n in decks}
    jobs=[]
    for opp,seed,seat,first in schedule(a.opponents,a.seeds):
        jobs.append(dict(opponent=opp,seed=seed,baseline_seat=seat,first_seat=first,
            decks=[a.baseline,opp] if seat==1 else [opp,a.baseline]))
    a.output.mkdir(parents=True,exist_ok=False)
    manifest=dict(deck_sha256=hashes,planned=len(jobs),rows=[],batches=[])
    def save():
        (a.output/"manifest.json").write_text(json.dumps(manifest,indent=2)+"\n")
    save()
    for i in range(0,len(jobs),a.batch_size):
        part=jobs[i:i+a.batch_size]
        tsv=(a.output/f"{i:04d}.tsv").resolve()
        tsv.write_text("".join("\t".join([str(j["seed"]),str(j["first_seat"]),*j["decks"]])+"\n" for j in part))
        log=a.output/f"{i:04d}.log"
        start=time.monotonic()
        cmd=[a.runner,"-batch",str(tsv)]
        try:
            with log.open("w") as f:
                subprocess.run(cmd,stdout=f,stderr=subprocess.STDOUT,timeout=75*len(part),check=True)
            rows=parse_batch(log.read_text(errors="replace"),part)
        except (ValueError,OSError,subprocess.SubprocessError) as e:
            rows=[dict(j,status="invalid",error=str(e)) for j in part]
        manifest["rows"].extend(rows)
        manifest["batches"].append(dict(command=cmd,seconds=round(time.monotonic()-start,3),jobs=len(part)))
        save()
        print(json.dumps(dict(completed=len(manifest["rows"]),planned=len(jobs),summary=summarize(manifest["rows"]))),flush=True)
    return int(any(r["status"]!="ok" for r in manifest["rows"]))

if __name__=="__main__":
    raise SystemExit(main())
