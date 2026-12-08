"""Testes da parte pura do script de coleta (validação do dataset, trava do Gemini, relatório). Sem rede."""
import contextlib
import io
import json
import pathlib
import tempfile
import unittest

import matching_eval as me

HERE = pathlib.Path(__file__).parent
C, P, I = "COMPATIBLE", "PARTIAL", "INCOMPATIBLE"


class DatasetTests(unittest.TestCase):
    def test_shipped_dataset_has_20_pairs_and_empty_labels(self):
        d = me.load_dataset(HERE / "dataset.json")
        self.assertEqual((len(d["students"]), len(d["jobs"])), (4, 5))
        for rater in ("rater_a", "rater_b"):
            labels = [v for by_job in d["labels"][rater].values() for v in by_job.values()]
            self.assertEqual(len(labels), 20)
            self.assertTrue(all(v is None for v in labels), "labels must not be invented")

    def test_label_for_unknown_job_is_rejected(self):
        d = json.loads((HERE / "dataset.json").read_text())
        d["labels"]["rater_a"]["S1"]["J9"] = C
        with self.assertRaises(ValueError):
            me.validate_dataset(d)

    def test_duplicate_ids_are_rejected(self):
        d = json.loads((HERE / "dataset.json").read_text())
        d["jobs"][1]["id"] = "J1"
        with self.assertRaises(ValueError):
            me.validate_dataset(d)

    def test_unknown_label_value_is_rejected(self):
        d = json.loads((HERE / "dataset.json").read_text())
        d["labels"]["rater_b"]["S2"]["J2"] = "GOOD"
        with self.assertRaises(ValueError):
            me.validate_dataset(d)


class SafetyTests(unittest.TestCase):
    def test_flag_parser_reads_env_files_and_docker_env_lists(self):
        self.assertTrue(me.gemini_flag_enabled("A=1\nGEMINI_MATCHING_ENABLED=true\n"))
        self.assertTrue(me.gemini_flag_enabled("GEMINI_MATCHING_ENABLED=\"TRUE\""))
        self.assertFalse(me.gemini_flag_enabled("GEMINI_MATCHING_ENABLED=false"))
        self.assertFalse(me.gemini_flag_enabled("# GEMINI_MATCHING_ENABLED=true"))
        self.assertFalse(me.gemini_flag_enabled("OTHER=1"))

    def test_only_loopback_hosts_are_accepted(self):
        for ok in ("http://localhost:8080", "http://127.0.0.1:8080", "http://[::1]:8080"):
            me.require_local(ok)
        for bad in ("https://nexoraplataform.tech", "http://192.168.0.10:8080", "http://localhost.evil.com"):
            with self.assertRaises(SystemExit):
                me.require_local(bad)


def _api(structured, semantic=None, score=None, kind="STRUCTURED"):
    return {"match": {"score": structured if score is None else score, "structuredScore": structured, "semanticScore": semantic,
                      "scoreType": kind}, "coldMs": 100.0, "warmMs": 20.0}


class ReportTests(unittest.TestCase):
    DATASET = {"students": [{"id": "S1", "profile": {"summary": "java backend"}, "skills": ["Java"], "resume": {}}],
               "jobs": [{"id": "J1", "title": "java backend", "description": "", "area": "BACKEND", "workModel": "REMOTE", "requiredSkills": ["Java"]},
                        {"id": "J2", "title": "design grafico", "description": "", "area": "UX_UI", "workModel": "REMOTE", "requiredSkills": ["Figma"]}]}

    def test_rows_carry_every_score_and_latency(self):
        rows = me.build_rows(self.DATASET, {"S1": {"J1": _api(90), "J2": _api(10)}})
        self.assertEqual(len(rows), 2)
        r = rows[0]
        self.assertEqual((r["student"], r["job"], r["structuredScore"], r["hybridScore"], r["scoreType"]), ("S1", "J1", 90, 90, "STRUCTURED"))
        self.assertIsNone(r["semanticScore"])
        self.assertEqual((r["coldMs"], r["warmMs"]), (100.0, 20.0))
        self.assertGreater(r["lexicalScore"], rows[1]["lexicalScore"])

    def test_report_without_semantic_has_no_semantic_series(self):
        rows = me.build_rows(self.DATASET, {"S1": {"J1": _api(90), "J2": _api(10)}})
        rep = me.compute_report(rows, {"S1": {"J1": C, "J2": I}})
        self.assertEqual(set(rep["series"]), {"lexical", "structured"})
        self.assertEqual(rep["series"]["structured"]["p_at_1"], 1.0)
        self.assertEqual(rep["series"]["structured"]["separation"], 80.0)
        self.assertEqual(rep["latency"]["cold"]["n"], 2)

    def test_report_with_hybrid_adds_semantic_and_hybrid_series(self):
        api = {"S1": {"J1": _api(90, 89, 98, "HYBRID"), "J2": _api(10, 79, 23, "HYBRID")}}
        rows = me.build_rows(self.DATASET, api)
        rep = me.compute_report(rows, {"S1": {"J1": C, "J2": I}})
        self.assertEqual(set(rep["series"]), {"lexical", "structured", "semantic", "hybrid"})
        self.assertEqual(rep["series"]["semantic"]["separation"], 10.0)
        self.assertEqual(rep["scoreTypes"], {"HYBRID": 2})

    def test_report_is_none_without_complete_labels(self):
        rows = me.build_rows(self.DATASET, {"S1": {"J1": _api(90), "J2": _api(10)}})
        self.assertIsNone(me.compute_report(rows, {"S1": {"J1": C}}))

    def test_missing_job_in_api_response_is_an_error(self):
        with self.assertRaises(ValueError):
            me.build_rows(self.DATASET, {"S1": {"J1": _api(90)}})


class SemanticGuardTests(unittest.TestCase):
    def test_non_structured_response_is_blocked_by_default(self):
        with self.assertRaises(SystemExit):
            me.guard_score_types({"S1": {"J1": _api(90, 89, 98, "HYBRID")}}, allow_semantic=False)
        with self.assertRaises(SystemExit):
            me.guard_score_types({"S1": {"J1": _api(90, kind="FALLBACK")}}, allow_semantic=False)

    def test_allowed_with_the_explicit_flag_and_structured_is_always_fine(self):
        me.guard_score_types({"S1": {"J1": _api(90, 89, 98, "HYBRID")}}, allow_semantic=True)
        me.guard_score_types({"S1": {"J1": _api(90)}}, allow_semantic=False)


class EvaluateTests(unittest.TestCase):
    """Subcomando offline: relê o resultado já coletado e junta os rótulos, sem rede."""
    DATASET = ReportTests.DATASET

    def _dataset(self, a, b, adjudicated=None):
        d = json.loads(json.dumps(self.DATASET))
        d["labels"] = {"rater_a": {"S1": a}, "rater_b": {"S1": b}, "adjudicated": adjudicated or {}}
        return d

    def _results(self):
        rows = me.build_rows(self.DATASET, {"S1": {"J1": _api(90, 89, 98, "HYBRID"), "J2": _api(10, 79, 23, "HYBRID")}})
        return {"rows": rows}

    def test_complete_labels_give_the_metrics(self):
        labels = {"J1": C, "J2": I}
        r = me.evaluate(self._results(), self._dataset(labels, dict(labels)))
        self.assertEqual(r["status"], "complete")
        self.assertEqual(r["report"]["series"]["hybrid"]["p_at_1"], 1.0)
        self.assertEqual(r["missingPairs"], [])
        self.assertEqual(r["rawAgreement"], 1.0)

    def test_incomplete_labels_list_the_missing_pairs_without_failing(self):
        r = me.evaluate(self._results(), self._dataset({"J1": C, "J2": None}, {"J1": C, "J2": None}))
        self.assertEqual(r["status"], "incomplete")
        self.assertIsNone(r["report"])
        self.assertEqual(r["missingPairs"], [("S1", "J2")])

    def test_disagreement_without_decision_is_reported_and_blocks_the_metrics(self):
        r = me.evaluate(self._results(), self._dataset({"J1": C, "J2": I}, {"J1": C, "J2": P}))
        self.assertEqual(r["status"], "incomplete")
        self.assertEqual(r["disagreements"], [("S1", "J2", I, P)])
        self.assertEqual(r["undecided"], [("S1", "J2")])
        self.assertEqual(r["rawAgreement"], 0.5)

    def test_adjudicated_disagreement_gives_the_metrics_and_stays_listed(self):
        r = me.evaluate(self._results(), self._dataset({"J1": C, "J2": I}, {"J1": C, "J2": P}, {"S1": {"J2": I}}))
        self.assertEqual(r["status"], "complete")
        self.assertEqual(r["disagreements"], [("S1", "J2", I, P)])
        self.assertEqual(r["undecided"], [])

    def test_cli_runs_offline_and_writes_the_output(self):
        labels = {"J1": C, "J2": I}
        with tempfile.TemporaryDirectory() as tmp:
            res, ds, out = (pathlib.Path(tmp) / n for n in ("res.json", "ds.json", "out.json"))
            res.write_text(json.dumps(self._results()))
            ds.write_text(json.dumps(self._dataset(labels, dict(labels))))
            buf = io.StringIO()
            with contextlib.redirect_stdout(buf):
                code = me.main(["evaluate", "--results", str(res), "--dataset", str(ds), "--out", str(out), "--base", "http://example.invalid"])
            self.assertEqual(code, 0)
            self.assertIn("p_at_1", buf.getvalue())
            self.assertEqual(json.loads(out.read_text())["status"], "complete")

    def test_cli_with_incomplete_labels_names_the_missing_pairs(self):
        with tempfile.TemporaryDirectory() as tmp:
            res, ds = (pathlib.Path(tmp) / n for n in ("res.json", "ds.json"))
            res.write_text(json.dumps(self._results()))
            ds.write_text(json.dumps(self._dataset({"J1": None, "J2": None}, {"J1": None, "J2": None})))
            buf = io.StringIO()
            with contextlib.redirect_stdout(buf):
                code = me.main(["evaluate", "--results", str(res), "--dataset", str(ds), "--out", str(pathlib.Path(tmp) / "o.json")])
            self.assertEqual(code, 0)
            self.assertIn("S1/J1", buf.getvalue())
            self.assertIn("S1/J2", buf.getvalue())


if __name__ == "__main__":
    unittest.main()
