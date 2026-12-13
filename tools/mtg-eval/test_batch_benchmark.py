import unittest
from batch_benchmark import parse_batch

def block(i, seed, first):
    return (f"Batch Begin: {i} {seed} {first}\n"
            "AI Mode: Ai(1)-Red = heuristic\n"
            "AI Mode: Ai(2)-White = heuristic\n"
            "Game Outcome: Turn 7\n"
            f"Starting Player: Ai({first})-Deck\n"
            "Game Result: Game 1 ended in 123 ms. Ai(2)-White has won!\n"
            f"Batch End: {i}\n")

class BatchTests(unittest.TestCase):
    jobs=[dict(seed=42,first_seat=1),dict(seed=43,first_seat=2)]
    def test_parse_independent_numbering(self):
        rows=parse_batch(block(0,42,1)+block(1,43,2),self.jobs)
        self.assertEqual([(r["seed"],r["first_seat"],r["winner_seat"]) for r in rows],[(42,1,2),(43,2,2)])
    def test_missing_or_wrong_marker(self):
        for raw in (block(0,42,1),block(0,42,1)+block(1,99,2),block(0,42,1)+block(0,43,2)):
            with self.assertRaises(ValueError):parse_batch(raw,self.jobs)
    def test_exception_invalidates_batch(self):
        raw=block(0,42,1)+block(1,43,2).replace("Batch End: 1","java.lang.IllegalStateException: failed\nBatch End: 1")
        with self.assertRaises(ValueError):parse_batch(raw,self.jobs)
