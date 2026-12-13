import unittest
from meta_benchmark import schedule, summarize

class MetaBenchmarkTests(unittest.TestCase):
    def test_balanced(self):
        rows = list(schedule(["a", "b"], [42, 43]))
        self.assertEqual(len(rows), 16)
        for opp in ("a", "b"):
            for seed in (42, 43):
                self.assertEqual({(s,f) for o,r,s,f in rows if (o,r)==(opp,seed)}, {(1,1),(1,2),(2,1),(2,2)})
    def test_scores_from_baseline_seat_not_player_one(self):
        rows = [dict(opponent="a", baseline_seat=2, first_seat=2, winner_seat=2, status="ok"),
                dict(opponent="a", baseline_seat=2, first_seat=1, winner_seat=1, status="ok"),
                dict(opponent="a", baseline_seat=1, first_seat=1, winner_seat=None, status="ok"),
                dict(opponent="a", baseline_seat=1, first_seat=2, status="invalid")]
        s=summarize(rows)["a"]
        self.assertEqual((s["valid"],s["invalid"],s["wins"],s["losses"],s["draws"]),(3,1,1,1,1))
        self.assertEqual((s["on_play"],s["on_play_wins"],s["on_draw"],s["on_draw_wins"]),(2,1,1,0))
