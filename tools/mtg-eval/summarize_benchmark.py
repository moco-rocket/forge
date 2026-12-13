"""Compare search against same-seed, same-seat heuristic controls."""
import json
import statistics
import sys
from pathlib import Path

def summarize(manifest):
    rows = manifest['rows']
    controls = {(r['seed'], r['first_seat']): r for r in rows if r['search']=='off' and r['status']=='ok'}
    result = {}
    for seat in (1,2):
        candidates = [r for r in rows if r['search']==str(seat)]
        pairs = [(controls[(r['seed'],r['first_seat'])],r) for r in candidates if r['status']=='ok' and (r['seed'],r['first_seat']) in controls]
        def score(r):
            return 0.5 if r['winner_seat'] is None else int(r['winner_seat']==seat)
        changes = [score(b)-score(a) for a,b in pairs]
        result[str(seat)] = dict(attempted=len(candidates), invalid=sum(r['status']!='ok' for r in candidates), paired=len(pairs),
            control_wins=sum(a['winner_seat']==seat for a,b in pairs), search_wins=sum(b['winner_seat']==seat for a,b in pairs),
            control_draws=sum(a['winner_seat'] is None for a,b in pairs), search_draws=sum(b['winner_seat'] is None for a,b in pairs),
            improved=sum(x>0 for x in changes), worsened=sum(x<0 for x in changes), unchanged=sum(x==0 for x in changes),
            control_median_ms=statistics.median(a['elapsed_ms'] for a,b in pairs) if pairs else None,
            search_median_ms=statistics.median(b['elapsed_ms'] for a,b in pairs) if pairs else None)
    return result

if __name__=='__main__':
    print(json.dumps(summarize(json.loads(Path(sys.argv[1]).read_text())), indent=2))
