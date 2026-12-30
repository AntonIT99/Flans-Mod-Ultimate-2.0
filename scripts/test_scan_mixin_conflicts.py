"""Tests for scan_mixin_conflicts.py: python -m unittest scripts/test_scan_mixin_conflicts.py"""
import struct
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan_mixin_conflicts as scan  # noqa: E402

CALL = "Lnet/minecraft/A;call(I)Z"


def hook(kind, point="INVOKE", call=CALL, mod="ours", **changes):
    values = dict(mod=mod, mixin="M", handler="h", kind=kind, target="net/minecraft/B", method=scan.parse_member("run()V", {}), point=point,
                  call=scan.parse_member(call, {}) if call else scan.Member("", "", ""), constant="", ordinal=-1, priority=1000, required=True, cancels=False, optional=False)
    return scan.Hook(**{**values, **changes})


class NamesTest(unittest.TestCase):
    def test_reads_the_forms_a_mixin_uses(self):
        expected = scan.Member("net/minecraft/A", "call", "(I)Z")
        self.assertEqual(expected, scan.parse_member(CALL, {}))
        self.assertEqual(expected, scan.parse_member("net.minecraft.A.m_1_(I)Z", {"m_1_": "call"}))
        self.assertEqual(scan.Member("a/B", "field", "I"), scan.parse_member("La/B;field:I", {}))
        self.assertEqual("call", scan.parse_member("call*", {}).name)

    def test_missing_parts_match_everything(self):
        self.assertTrue(scan.parse_member("call", {}).matches(scan.parse_member(CALL, {})))
        self.assertFalse(scan.parse_member("call()V", {}).matches(scan.parse_member(CALL, {})))


class CompareTest(unittest.TestCase):
    def level(self, ours, other):
        result = scan.compare(ours, other)
        return result and result[0]

    def test_two_redirects_crash_when_the_loser_is_required(self):
        self.assertEqual(scan.CRASH, self.level(hook("Redirect"), hook("Redirect", required=False)))
        self.assertEqual(scan.REVIEW, self.level(hook("Redirect", required=False), hook("Redirect", required=False)))
        self.assertEqual(scan.REVIEW, self.level(hook("Redirect", priority=1100), hook("Redirect", required=False)))

    def test_wrapping_shares_a_redirected_call(self):
        self.assertEqual(scan.REVIEW, self.level(hook("WrapOperation"), hook("Redirect")))

    def test_other_places_do_not_clash(self):
        self.assertEqual(scan.SHARED, self.level(hook("Redirect"), hook("Redirect", call="Lnet/minecraft/A;other()V")))
        self.assertEqual(scan.SHARED, self.level(hook("Redirect", ordinal=0), hook("Redirect", ordinal=1)))
        self.assertIsNone(self.level(hook("Redirect"), hook("Redirect", target="net/minecraft/C")))

    def test_a_replaced_method_keeps_only_hooks_at_its_ends(self):
        overwrite = hook("Overwrite", "BODY", None)
        self.assertEqual(scan.CRASH, self.level(hook("Inject"), overwrite))
        self.assertEqual(scan.REVIEW, self.level(hook("Inject", "HEAD", None), overwrite))
        self.assertEqual(scan.REVIEW, self.level(hook("Inject", priority=1001), overwrite))


class ClassFileTest(unittest.TestCase):
    def test_reads_annotations_behind_an_interface(self):
        pool = [b"M", b"java/lang/Object", b"I", b"RuntimeVisibleAnnotations", b"Lorg/spongepowered/asm/mixin/Mixin;", b"priority"]
        constants = b"".join(struct.pack(">BH", 1, len(text)) + text for text in pool)
        constants += struct.pack(">BHBHBHBi", 7, 1, 7, 2, 7, 3, 3, 900)
        annotation = struct.pack(">HHHHBH", 1, 5, 1, 6, ord("I"), 10)
        data = struct.pack(">IHHH", 0xCAFEBABE, 0, 61, 11) + constants + struct.pack(">HHHHHHHH", 1, 7, 8, 1, 9, 0, 0, 1)
        parsed = scan.ClassFile(data + struct.pack(">HI", 4, len(annotation)) + annotation)
        self.assertEqual("M", parsed.name)
        self.assertEqual([("Mixin", {"priority": 900})], parsed.annotations)


if __name__ == "__main__":
    unittest.main()
