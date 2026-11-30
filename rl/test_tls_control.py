"""Checks that the Python rules match the Java ones (see test/strategy in the Java project)."""

import unittest

import tls_control as tc


class TlsControlTest(unittest.TestCase):

    def test_buckets_follow_thresholds(self):
        t = (1, 4, 8, 15)
        self.assertEqual([tc.bucket(v, t) for v in (0, 3, 4, 40)], [0, 1, 2, 4])

    def test_green_phases_have_green_and_no_yellow(self):
        self.assertTrue(tc.is_green("GGgrrr"))
        self.assertFalse(tc.is_green("yyyrrr"))
        self.assertFalse(tc.is_green("GGyrrr"))
        self.assertFalse(tc.is_green("rrrr"))

    def test_parameters_match_the_java_test_policy(self):
        self.assertEqual((tc.MIN_GREEN, tc.DECISION_INTERVAL, tc.MAX_GREEN), (5, 5, 90))
        self.assertEqual(tc.QUEUE_THRESHOLDS, (1, 4, 8, 15))
        self.assertEqual(tc.TIME_THRESHOLDS, (10, 20, 30, 45))


if __name__ == "__main__":
    unittest.main()
