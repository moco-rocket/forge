"""Validate real Forge CLI smoke logs produced with seed 42."""
import sys
from pathlib import Path
from audit import parse

def check(directory):
    for name, seat in [('bo2-1', 1), ('bo2-2', 2), ('independent', 2)]:
        rows = parse((directory / (name + '.log')).read_text(), 2, require_first=True)
        assert not any(r['timed_out'] for r in rows), rows
        assert rows[0]['first_seat'] == seat, rows
        if name == 'independent':
            assert rows[1]['first_seat'] == seat, rows
        else:
            winner = rows[0]['winner_seat']
            assert rows[1]['first_seat'] == (3 - winner if winner else seat), rows
        print(name, rows)

if __name__ == '__main__':
    check(Path(sys.argv[1]))
