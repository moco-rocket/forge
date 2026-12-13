import unittest
from compare_variants import compare
class CompareVariantTests(unittest.TestCase):
    def test_seats_and_invalid(self):
        def row(seat, first, win, status="ok"):
            return dict(opponent="boros.dck",seed=42,baseline_seat=seat,first_seat=first,winner_seat=win,status=status)
        b=[row(1,1,1),row(2,1,1),row(2,2,2)]
        v=[row(1,1,2),row(2,1,2),row(2,2,None,"invalid")]
        s=compare(b,v)["boros"]
        self.assertEqual((s["paired"],s["baseline_points"],s["variant_points"],s["improved"],s["worsened"],s["invalid_or_missing"]),(2,1,1,1,1,1))
    def test_duplicate_rejected(self):
        r=dict(opponent="a",seed=1,baseline_seat=1,first_seat=1,winner_seat=1,status="ok")
        with self.assertRaises(ValueError):
            compare([r,r],[r])
