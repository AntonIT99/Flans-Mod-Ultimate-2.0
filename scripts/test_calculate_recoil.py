"""Run with python -m unittest discover -s scripts -p test_calculate_recoil.py."""
import unittest

import calculate_recoil as recoil


class CalculateRecoilTest(unittest.TestCase):
    def test_known_guns(self):
        for gun_class, cartridge, velocity, weight, expected in (("bolt", "7.92x57", 760, 4.0, 5.5), ("rifle", "7.62x39", 715, 4.8, 2.5), ("smg", "9x19", 400, 4.7, 1.3)):
            bullet, powder, gas = recoil.CARTRIDGES[cartridge]
            self.assertEqual(expected, recoil.vertical(gun_class, recoil.free_recoil_energy(bullet, velocity, powder, weight, gas)))

    def test_ceiling_and_ranges(self):
        self.assertEqual(recoil.HIGHEST, recoil.vertical("heavy", 1e6))
        self.assertEqual({"Recoil": 2.8, "RandomRecoilRange": 0.28, "RandomRecoilYawRange": 1.68}, recoil.properties("rifle", 2.8))

    def test_tier_classes_have_no_formula(self):
        self.assertRaises(ValueError, recoil.vertical, "mounted", 10)


if __name__ == "__main__":
    unittest.main()
