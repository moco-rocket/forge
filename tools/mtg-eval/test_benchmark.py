import unittest
from summarize_benchmark import summarize

class BenchmarkTests(unittest.TestCase):
    def test_pairing_and_invalid(self):
        def row(seed, first, mode, winner, ms, status='ok'):
            return dict(seed=seed, first_seat=first, search=mode, winner_seat=winner, elapsed_ms=ms, status=status)
        rows=[row(1,1,'off',2,10),row(1,1,'1',1,20),row(1,1,'2',None,30),row(1,2,'off',1,10),row(1,2,'1',None,20,'invalid'),row(2,1,'2',2,20)]
        s=summarize({'rows':rows})
        self.assertEqual((s['1']['paired'],s['1']['improved'],s['1']['invalid']),(1,1,1))
        self.assertEqual((s['2']['paired'],s['2']['worsened'],s['2']['search_draws']),(1,1,1))
        self.assertEqual(s['1']['search_median_ms'],20)

if __name__=='__main__':
    unittest.main()
