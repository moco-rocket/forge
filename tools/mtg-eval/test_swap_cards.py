import unittest
from swap_cards import swap_cards,parse_change

class SwapCardsTests(unittest.TestCase):
    base="[metadata]\nName=Trial\n[Main]\n4 Boltwave\n56 Mountain\n[Sideboard]\n2 Torch the Tower\n"
    def test_swap_preserves_sideboard(self):
        r=swap_cards(self.base,[(2,"Boltwave")],[(2,"Torch the Tower")])
        self.assertIn("[Main]\n2 Boltwave\n56 Mountain\n2 Torch the Tower\n",r)
        self.assertTrue(r.endswith("[Sideboard]\n2 Torch the Tower\n"))
    def test_invalid_change(self):
        for remove,add in [([(5,"Boltwave")],[(5,"Shock")]), ([(2,"Boltwave")],[(1,"Shock")]), ([(2,"Boltwave")],[(2,"Boltwave")])]:
            with self.assertRaises(ValueError): swap_cards(self.base,remove,add)
    def test_parse(self):
        self.assertEqual(parse_change("2:Torch the Tower"),(2,"Torch the Tower"))
        with self.assertRaises(ValueError): parse_change("0:Shock")
