"""Descriptive paired effect and seed-cluster bootstrap interval.
Not a confirmatory test: candidates may have been selected using these data.
"""
import argparse
import json
import random
from collections import defaultdict
from pathlib import Path
from variant_gate import read_rows
from compare_variants import key, score

def effect(baseline, candidate, samples=10000, rng_seed=20261213):
    if samples<1:
        raise ValueError("positive bootstrap sample count required")
    a={key(r):r for r in baseline}
    b={key(r):r for r in candidate}
    if not a or len(a)!=len(baseline) or len(b)!=len(candidate) or set(a)!=set(b):
        raise ValueError("require complete identical unique job keys")
    groups=defaultdict(list)
    for k in sorted(a):
        x,y=score(a[k]),score(b[k])
        if x is None or y is None:
            raise ValueError("invalid game")
        groups[k[1]].append(y-x)
    # Each seed must include every opponent/seat/first condition.
    expected={k[:1]+k[2:] for k in a}
    for seed in groups:
        if {k[:1]+k[2:] for k in a if k[1]==seed}!=expected:
            raise ValueError("incomplete seed cluster")
    values=[sum(g)/len(g) for g in groups.values()]
    rng=random.Random(rng_seed)
    boot=sorted(sum(rng.choices(values,k=len(values)))/len(values) for _ in range(samples))
    return dict(seeds=len(values),games=len(a),baseline_points=sum(score(r) for r in a.values()),
                candidate_points=sum(score(r) for r in b.values()),effect_pp=100*sum(values)/len(values),
                bootstrap_95_pp=[100*boot[int(.025*(samples-1))],100*boot[int(.975*(samples-1))]],
                improved_seeds=sum(v>0 for v in values),worsened_seeds=sum(v<0 for v in values))

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("baseline",type=Path)
    p.add_argument("candidate",type=Path)
    args=p.parse_args()
    print(json.dumps(effect(read_rows(args.baseline),read_rows(args.candidate)),indent=2))
