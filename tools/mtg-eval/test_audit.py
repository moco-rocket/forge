import unittest
from audit import parse, signature

class ParserTests(unittest.TestCase):
    def test_win(self):
        rows = parse("Game Outcome: Turn 7\nGame Result: Game 1 ended in 20 ms. Ai(2)-White has won!\n", 1)
        self.assertEqual(rows[0]["winner_seat"], 2)
        self.assertEqual(rows[0]["turns"], 7)
    def test_draw(self):
        rows = parse("Stopping slow match as draw\nGame Result: Game 1 ended in a Draw! Took 100 ms.\n", 1)
        self.assertIsNone(rows[0]["winner_seat"])
        self.assertTrue(rows[0]["timed_out"])
    def test_first_seat(self):
        log = "Turn: Turn 1 (Ai(2)-White)\nGame Outcome: Turn 7\nGame Result: Game 1 ended in 20 ms. Ai(1)-Red has won!\n"
        self.assertEqual(parse(log, 1, require_first=True)[0]["first_seat"], 2)
    def test_exception_is_not_draw(self):
        log = "java.lang.IllegalStateException: broken\n\tat forge.game.GameAction.startGame(GameAction.java:123)\nGame Result: Game 1 ended in a Draw! Took 20 ms.\n"
        with self.assertRaises(ValueError): parse(log, 1)
    def test_require_first(self):
        with self.assertRaises(ValueError):
            parse("Game Result: Game 1 ended in 20 ms. Ai(2)-White has won!\n", 1, require_first=True)
    def test_missing(self):
        with self.assertRaises(ValueError): parse("", 1)
    def test_signature_ignores_time(self):
        self.assertEqual(signature([{"game":1,"elapsed_ms":10}]), signature([{"game":1,"elapsed_ms":20}]))

if __name__ == "__main__":
    unittest.main()
