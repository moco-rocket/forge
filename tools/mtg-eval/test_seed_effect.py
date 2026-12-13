import unittest
from seed_effect import effect

def row(seed,seat,first,winner):
    return dict(opponent="test",seed=seed,baseline_seat=seat,first_seat=first,winner_seat=winner,status="ok")

class SeedEffectTests(unittest.TestCase):
    def test_effect(self):
        a=[row(s,i,j,3-i) for s in (1,2) for i in (1,2) for j in (1,2)]
        b=[row(s,i,j,i) for s in (1,2) for i in (1,2) for j in (1,2)]
        e=effect(a,b,100)
        self.assertEqual((e["seeds"],e["games"],e["effect_pp"],e["bootstrap_95_pp"]),(2,8,100,[100,100]))
    def test_missing_cluster(self):
        a=[row(s,i,j,3-i) for s in (1,2) for i in (1,2) for j in (1,2)]
        with self.assertRaises(ValueError):effect(a[:-1],a[:-1],100)
    def test_invalid(self):
        a=[row(1,1,1,1)]
        b=[dict(a[0],status="invalid")]
        with self.assertRaises(ValueError):effect(a,b,100)
