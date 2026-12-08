"""Testes das métricas de avaliação do matching (funções puras, sem rede). Rodar: python3 -m unittest discover -s scripts/eval -v"""
import unittest

import eval_metrics as m

C, P, I = "COMPATIBLE", "PARTIAL", "INCOMPATIBLE"


class PairwiseAgreementTests(unittest.TestCase):
    def test_correct_order_is_full_agreement(self):
        r = m.pairwise_agreement({"S1": {"J1": 90, "J2": 50, "J3": 10}}, {"S1": {"J1": C, "J2": P, "J3": I}})
        self.assertEqual((r["concordant"], r["discordant"], r["tied"], r["comparable"]), (3, 0, 0, 3))
        self.assertEqual(r["agreement"], 1.0)

    def test_reversed_order_is_zero_agreement(self):
        r = m.pairwise_agreement({"S1": {"J1": 10, "J2": 50, "J3": 90}}, {"S1": {"J1": C, "J2": P, "J3": I}})
        self.assertEqual((r["concordant"], r["discordant"]), (0, 3))
        self.assertEqual(r["agreement"], 0.0)

    def test_score_tie_counts_half(self):
        r = m.pairwise_agreement({"S1": {"J1": 50, "J2": 50}}, {"S1": {"J1": C, "J2": I}})
        self.assertEqual((r["concordant"], r["discordant"], r["tied"]), (0, 0, 1))
        self.assertEqual(r["agreement"], 0.5)

    def test_same_label_pairs_are_not_comparable_and_students_are_not_mixed(self):
        scores = {"S1": {"J1": 80, "J2": 70}, "S2": {"J1": 10, "J2": 90}}
        labels = {"S1": {"J1": C, "J2": C}, "S2": {"J1": I, "J2": C}}
        r = m.pairwise_agreement(scores, labels)
        self.assertEqual(r["comparable"], 1)
        self.assertEqual(r["agreement"], 1.0)

    def test_no_comparable_pairs_gives_none(self):
        r = m.pairwise_agreement({"S1": {"J1": 1, "J2": 2}}, {"S1": {"J1": P, "J2": P}})
        self.assertEqual(r["comparable"], 0)
        self.assertIsNone(r["agreement"])


class PrecisionAtKTests(unittest.TestCase):
    def test_compatible_on_top(self):
        self.assertEqual(m.precision_at_k({"S1": {"J1": 90, "J2": 50}}, {"S1": {"J1": C, "J2": I}}, 1), 1.0)

    def test_compatible_second(self):
        scores, labels = {"S1": {"J1": 90, "J2": 80, "J3": 10}}, {"S1": {"J1": P, "J2": C, "J3": I}}
        self.assertEqual(m.precision_at_k(scores, labels, 1), 0.0)
        self.assertEqual(m.precision_at_k(scores, labels, 2), 0.5)

    def test_partial_is_not_relevant(self):
        self.assertEqual(m.precision_at_k({"S1": {"J1": 90, "J2": 50}}, {"S1": {"J1": P, "J2": C}}, 1), 0.0)

    def test_tie_at_the_cutoff_is_resolved_by_expectation(self):
        scores, labels = {"S1": {"J1": 70, "J2": 70, "J3": 5}}, {"S1": {"J1": C, "J2": I, "J3": I}}
        self.assertEqual(m.precision_at_k(scores, labels, 1), 0.5)
        self.assertEqual(m.precision_at_k(scores, labels, 2), 0.5)

    def test_students_without_compatible_job_are_skipped_in_the_mean(self):
        scores = {"S1": {"J1": 90, "J2": 10}, "S2": {"J1": 90, "J2": 10}}
        labels = {"S1": {"J1": C, "J2": I}, "S2": {"J1": P, "J2": I}}
        self.assertEqual(m.precision_at_k(scores, labels, 1), 1.0)

    def test_none_when_nobody_has_a_compatible_job(self):
        self.assertIsNone(m.precision_at_k({"S1": {"J1": 1}}, {"S1": {"J1": I}}, 1))

    def test_k_larger_than_the_list_uses_the_list_size(self):
        self.assertEqual(m.precision_at_k({"S1": {"J1": 90, "J2": 10}}, {"S1": {"J1": C, "J2": I}}, 5), 0.5)

    def test_invalid_k(self):
        with self.assertRaises(ValueError):
            m.precision_at_k({"S1": {"J1": 1}}, {"S1": {"J1": C}}, 0)


class MeanSeparationTests(unittest.TestCase):
    def test_difference_between_class_means(self):
        scores = {"S1": {"J1": 90, "J2": 70, "J3": 20, "J4": 10, "J5": 50}}
        labels = {"S1": {"J1": C, "J2": C, "J3": I, "J4": I, "J5": P}}
        self.assertEqual(m.mean_separation(scores, labels), 65.0)

    def test_none_without_both_classes(self):
        self.assertIsNone(m.mean_separation({"S1": {"J1": 90}}, {"S1": {"J1": C}}))

    def test_can_be_negative(self):
        self.assertEqual(m.mean_separation({"S1": {"J1": 10, "J2": 40}}, {"S1": {"J1": C, "J2": I}}), -30.0)


class LatencySummaryTests(unittest.TestCase):
    def test_summary(self):
        s = m.latency_summary([10, 20, 30, 40, 100])
        self.assertEqual((s["n"], s["mean"], s["median"], s["p95"], s["min"], s["max"]), (5, 40.0, 30, 100, 10, 100))

    def test_even_count_median_and_unsorted_input(self):
        self.assertEqual(m.latency_summary([40, 10, 30, 20])["median"], 25.0)

    def test_empty(self):
        s = m.latency_summary([])
        self.assertEqual(s["n"], 0)
        self.assertIsNone(s["mean"])


class ResolveLabelsTests(unittest.TestCase):
    A = {"S1": {"J1": C, "J2": P}}

    def test_agreement_needs_no_adjudication(self):
        r = m.resolve_labels(self.A, {"S1": {"J1": C, "J2": P}})
        self.assertEqual(r["final"], self.A)
        self.assertEqual((r["disagreements"], r["missing"], r["raw_agreement"]), ([], [], 1.0))

    def test_disagreement_is_listed_and_left_out_until_adjudicated(self):
        b = {"S1": {"J1": C, "J2": I}}
        r = m.resolve_labels(self.A, b)
        self.assertEqual(r["disagreements"], [("S1", "J2", P, I)])
        self.assertNotIn("J2", r["final"]["S1"])
        self.assertEqual(r["raw_agreement"], 0.5)
        r2 = m.resolve_labels(self.A, b, {"S1": {"J2": P}})
        self.assertEqual(r2["final"]["S1"]["J2"], P)
        self.assertEqual(r2["disagreements"], [("S1", "J2", P, I)])

    def test_null_label_is_missing(self):
        r = m.resolve_labels({"S1": {"J1": None}}, {"S1": {"J1": C}})
        self.assertEqual(r["missing"], [("S1", "J1")])
        self.assertEqual(r["final"], {"S1": {}})
        self.assertIsNone(r["raw_agreement"])

    def test_unknown_label_is_rejected(self):
        with self.assertRaises(ValueError):
            m.resolve_labels({"S1": {"J1": "GOOD"}}, {"S1": {"J1": C}})


if __name__ == "__main__":
    unittest.main()
