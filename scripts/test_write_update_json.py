"""Run with python -m unittest discover -s scripts -p test_write_update_json.py."""

import unittest

import write_update_json as update

RELEASES = update.REPOSITORY + "/releases/tag/"


class UpdateJsonTest(unittest.TestCase):
    def test_promotes_the_newest_version_of_each_minecraft_version(self):
        files = update.build([("flansmodultimate-1.20.1-2.3.1", "a"), ("flansmodultimate-1.20.1-2.10", "b"), ("flansmodultimate-1.20.1-2.4", "c"),
                              ("flansmodultimate-1.21.1-2.3.1", "d")])

        promos = files["flansmodultimate"]["promos"]
        self.assertEqual({"1.20.1-latest": "2.10", "1.20.1-recommended": "2.10", "1.21.1-latest": "2.3.1", "1.21.1-recommended": "2.3.1"}, promos)
        self.assertEqual(["2.10", "2.4", "2.3.1"], list(files["flansmodultimate"]["1.20.1"]))
        self.assertEqual(update.REPOSITORY + "/releases", files["flansmodultimate"]["homepage"])

    def test_links_a_module_to_the_combined_release_that_ships_its_jar(self):
        files = update.build([("flansmodultimate-1.20.1-2.3.1", "same"), ("wolffsmodnpcs-1.20.1-2.3.1", "same"), ("wolffsmodnpcs-1.20.1-2.3.2", "later"),
                              ("flansmodultimate-1.21.1-2.3.1", "other")])

        npcs = files["wolffsmodnpcs"]["1.20.1"]
        self.assertEqual(RELEASES + "flansmodultimate-1.20.1-2.3.1", npcs["2.3.1"])
        # A release of the NPC module alone carries its own tag
        self.assertEqual(RELEASES + "wolffsmodnpcs-1.20.1-2.3.2", npcs["2.3.2"])
        self.assertNotIn("1.21.1", files["wolffsmodnpcs"])

    def test_keeps_versions_apart_that_were_released_from_one_commit(self):
        files = update.build([("flansmodultimate-1.20.1-2.5", "same"), ("wolffsmodnpcs-1.20.1-2.5.0", "same"),
                              ("flansmodultimate-1.21.1-2.5", "same"), ("wolffsmodnpcs-1.21.1-2.5.0", "same")])

        for minecraft in ("1.20.1", "1.21.1"):
            page = RELEASES + f"flansmodultimate-{minecraft}-2.5"
            self.assertEqual({"2.5": page}, files["flansmodultimate"][minecraft])
            self.assertEqual({"2.5.0": page}, files["wolffsmodnpcs"][minecraft])

    def test_ignores_tags_of_other_modules_and_shapes(self):
        files = update.build([("wolffgermanypack-1.20.1-3.4", "a"), ("nightly", "b"), ("flansmodultimate-1.20.1-beta", "c")])

        self.assertEqual({"homepage": update.REPOSITORY + "/releases", "promos": {}}, files["flansmodultimate"])
        self.assertEqual({"homepage": update.REPOSITORY + "/releases", "promos": {}}, files["wolffsmodnpcs"])


if __name__ == "__main__":
    unittest.main()
