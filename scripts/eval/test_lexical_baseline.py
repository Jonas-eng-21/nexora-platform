"""Testes da baseline léxica (sem rede, sem Gemini)."""
import unittest

import lexical_baseline as lb

STUDENT = {
    "profile": {"fullName": "[FICTICIO] Maria Silva", "course": "Sistemas de Informação", "institution": "Universidade Fictícia",
                "location": "Recife", "summary": "Desenvolvimento de APIs REST com Java."},
    "skills": ["Spring Boot", "java", "PostgreSQL"],
    "resume": {"experiences": [{"company": "Empresa Secreta", "role": "Estagiário", "description": "Testes   automatizados"}],
               "projects": [{"name": "API de finanças", "description": "Serviço REST", "url": "https://ficticio.invalid/x"}],
               "courses": [{"name": "JPA", "institution": "Plataforma X"}],
               "interests": ["Banco de dados", "arquitetura"], "interestAreas": ["BACKEND"]},
}
JOB = {"title": "Estágio Backend", "description": "Construir APIs", "area": "BACKEND", "workModel": "REMOTE",
       "requiredSkills": ["Spring Boot", "Java"], "desiredSkills": ["PostgreSQL"]}


class TokenizeTests(unittest.TestCase):
    def test_lowercase_without_accents_and_without_stopwords(self):
        self.assertEqual(lb.tokenize("Análise de Dados com o Pandas"), {"analise", "dados", "com", "pandas"} - lb.STOPWORDS)
        self.assertNotIn("de", lb.tokenize("Análise de Dados"))
        self.assertIn("analise", lb.tokenize("Análise de Dados"))

    def test_keeps_technology_symbols(self):
        self.assertIn("c++", lb.tokenize("Experiência com C++ e C#"))
        self.assertIn("c#", lb.tokenize("Experiência com C++ e C#"))

    def test_empty_input(self):
        self.assertEqual(lb.tokenize(""), set())


class JaccardScoreTests(unittest.TestCase):
    def test_identical_is_100(self):
        self.assertEqual(lb.jaccard_score({"a1", "b1"}, {"a1", "b1"}), 100.0)

    def test_disjoint_is_0(self):
        self.assertEqual(lb.jaccard_score({"a1"}, {"b1"}), 0.0)

    def test_partial_overlap(self):
        self.assertEqual(lb.jaccard_score({"a1", "b1", "c1"}, {"b1", "c1", "d1"}), 50.0)

    def test_empty_sets_give_0(self):
        self.assertEqual(lb.jaccard_score(set(), set()), 0.0)


class TextBuildingTests(unittest.TestCase):
    def test_student_text_uses_only_the_approved_fields(self):
        text = lb.student_text(STUDENT)
        for forbidden in ("Maria", "Silva", "Universidade Fictícia", "Recife", "ficticio.invalid", "Empresa Secreta", "Plataforma X"):
            self.assertNotIn(forbidden, text)
        for expected in ("Desenvolvimento de APIs REST com Java.", "Sistemas de Informação", "Estagiário - Testes automatizados",
                         "API de finanças - Serviço REST", "JPA", "BACKEND"):
            self.assertIn(expected, text)

    def test_student_skills_and_interests_are_sorted_ignoring_case(self):
        text = lb.student_text(STUDENT)
        self.assertIn("java, PostgreSQL, Spring Boot", text)
        self.assertIn("arquitetura, Banco de dados", text)

    def test_job_text_has_the_job_fields_and_enum_names(self):
        text = lb.job_text(JOB)
        for expected in ("Estágio Backend", "Construir APIs", "BACKEND", "REMOTE", "Java, Spring Boot", "PostgreSQL"):
            self.assertIn(expected, text)

    def test_text_is_truncated(self):
        long_job = dict(JOB, description="palavra " * 1000)
        self.assertLessEqual(len(lb.job_text(long_job)), lb.MAX_TEXT_LENGTH)


class LexicalScoreTests(unittest.TestCase):
    def test_related_job_scores_higher_than_unrelated(self):
        frontend = {"title": "Desenvolvedor Frontend React", "description": "Interfaces com React e CSS", "area": "FRONTEND",
                    "workModel": "ON_SITE", "requiredSkills": ["React", "JavaScript"], "desiredSkills": ["CSS"]}
        self.assertGreater(lb.lexical_score(STUDENT, JOB), lb.lexical_score(STUDENT, frontend))

    def test_score_is_between_0_and_100(self):
        self.assertTrue(0 <= lb.lexical_score(STUDENT, JOB) <= 100)


if __name__ == "__main__":
    unittest.main()
