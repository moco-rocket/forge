import unittest
from variant_gate import gate

def row(seed, winner, opponent="boros", status="ok"):
    return dict(seed=seed,baseline_seat=1,first_seat=1,opponent=opponent,winner_seat=winner,status=status)

class VariantGateTests(unittest.TestCase):
    def test_screen(self):
        self.assertEqual(gate([row(42,2)],[row(42,1)])["status"],"holdout_required")
        self.assertEqual(gate([row(42,1)],[row(42,1)])["status"],"reject")
    def test_holdout(self):
        self.assertEqual(gate([row(42,2)],[row(42,1)],[row(45,2)],[row(45,1)])["status"],"eligible_for_review")
        self.assertEqual(gate([row(42,2)],[row(42,1)],[row(45,1)],[row(45,2)])["status"],"holdout_failed")
        with self.assertRaises(ValueError):
            gate([row(42,2)],[row(42,1)],[row(42,2)],[row(42,1)])
    def test_missing_or_regression(self):
        self.assertEqual(gate([row(42,2),row(43,1)],[row(42,1)])["status"],"incomplete")
        self.assertEqual(gate([row(42,2)],[row(43,1)])["status"],"incomplete")
        self.assertEqual(gate([row(42,2)],[row(42,1)],[row(45,2),row(45,1,"jund")],[row(45,1),row(45,2,"jund")])["status"],"holdout_failed")
