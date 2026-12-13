"""Conservative candidate selection; never modify the baseline deck."""
import argparse
import csv
import json
from pathlib import Path
from compare_variants import compare, key

def gate(baseline, variant, holdout_baseline=None, holdout_variant=None):
    def complete(a,b):
        if not a or not b or any(r["status"]!="ok" for r in a+b):
            return False
        ak,bk={key(r) for r in a},{key(r) for r in b}
        # Each selected opponent needs every matched control condition, not
        # merely a favorable subset of games.
        opponents = {k[0] for k in bk}
        expected = {k for k in ak if k[0] in opponents}
        return len(ak)==len(a) and len(bk)==len(b) and bk == expected
    screen = compare(baseline, variant)
    out = dict(screen=screen, status="reject")
    if not complete(baseline,variant):
        out["status"]="incomplete"
        return out
    gain=sum(s["variant_points"]-s["baseline_points"] for s in screen.values())
    if gain <= 0 or any(s["variant_points"]<s["baseline_points"] for s in screen.values()):
        return out
    out["status"]="holdout_required"
    if holdout_baseline is None or holdout_variant is None:
        return out
    if {int(r["seed"]) for r in variant} & {int(r["seed"]) for r in holdout_variant}:
        raise ValueError("holdout must use disjoint seeds")
    if not complete(holdout_baseline,holdout_variant) or {key(r) for r in holdout_baseline}!={key(r) for r in holdout_variant}:
        out["status"]="incomplete_holdout"
        return out
    hold=compare(holdout_baseline,holdout_variant)
    out["holdout"]=hold
    if not set(screen) <= set(hold):
        out["status"]="incomplete_holdout"
        return out
    hg=sum(s["variant_points"]-s["baseline_points"] for s in hold.values())
    out["status"]="eligible_for_review" if hg>0 and all(s["variant_points"]>=s["baseline_points"] for s in hold.values()) else "holdout_failed"
    return out

def read_rows(path):
    if path.suffix==".csv":
        with path.open() as f:
            return list(csv.DictReader(f))
    return json.loads(path.read_text())["rows"]

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("baseline",type=Path)
    p.add_argument("candidate",type=Path)
    p.add_argument("--holdout-baseline",type=Path)
    p.add_argument("--holdout-candidate",type=Path)
    a=p.parse_args()
    if bool(a.holdout_baseline)!=bool(a.holdout_candidate):
        p.error("provide both holdout files")
    out=gate(read_rows(a.baseline),read_rows(a.candidate),
             read_rows(a.holdout_baseline) if a.holdout_baseline else None,
             read_rows(a.holdout_candidate) if a.holdout_candidate else None)
    print(json.dumps(out,indent=2,sort_keys=True))

if __name__=="__main__":
    main()
