"""Baseline léxica local (sem Gemini): sobreposição de palavras (Jaccard) entre o texto do estudante e o da vaga.

APROXIMAÇÃO: o texto do backend é montado por `SemanticTextBuilder` (Java) a partir do banco; aqui ele é reconstruído a
partir de `dataset.json`, com os mesmos campos e a mesma ordem alfabética das listas, mas sem os rótulos de seção
("Resumo:", "Competências:"...), que não carregam conteúdo, e sem acesso ao que de fato foi gravado. Se o Java mudar os
campos, esta cópia precisa mudar junto. A baseline mede só palavras em comum: não entende sinônimos nem contexto.
"""
import re
import unicodedata

MAX_TEXT_LENGTH = 4000  # igual ao limite do SemanticTextBuilder
STOPWORDS = frozenset("""a o as os um uma uns umas de do da dos das em no na nos nas por para com sem sob sobre e ou que se ao aos
como mais mas seu sua seus suas ser ter foi sao ha entre ate ja nao the of and to in for""".split())
_TOKEN = re.compile(r"[a-z0-9+#]+")


def _clean(value):
    return re.sub(r"\s+", " ", value or "").strip()


def _sorted_join(values):
    unique = {_clean(v) for v in values or [] if _clean(v)}
    return ", ".join(sorted(unique, key=str.casefold))


def _join(first, second):
    return first if not second else f"{first} - {second}"


def student_text(student):
    """Texto do estudante com os campos aprovados do currículo-base (sem nome, instituição, localização, links, empresas)."""
    profile, resume = student.get("profile", {}), student.get("resume", {})
    parts = [
        _clean(profile.get("summary")),
        _clean(profile.get("course")),
        _sorted_join(student.get("skills")),
        "; ".join(_join(_clean(e.get("role")), _clean(e.get("description"))) for e in resume.get("experiences", [])),
        "; ".join(_join(_clean(p.get("name")), _clean(p.get("description"))) for p in resume.get("projects", [])),
        "; ".join(_clean(c.get("name")) for c in resume.get("courses", [])),
        _sorted_join(resume.get("interests")),
        ", ".join(sorted(resume.get("interestAreas", []))),
    ]
    return "\n".join(p for p in parts if p)[:MAX_TEXT_LENGTH].rstrip()


def job_text(job):
    """Texto da vaga: título, descrição, área, competências e modalidade (nomes dos enums, como no Java)."""
    parts = [_clean(job.get("title")), _clean(job.get("description")), job.get("area") or "",
             _sorted_join(job.get("requiredSkills")), _sorted_join(job.get("desiredSkills")), job.get("workModel") or ""]
    return "\n".join(p for p in parts if p)[:MAX_TEXT_LENGTH].rstrip()


def tokenize(text):
    """Conjunto de palavras minúsculas, sem acentos e sem stopwords. Mantém `c++` e `c#`; descarta tokens de 1 letra, exceto `c`."""
    plain = unicodedata.normalize("NFKD", text or "").encode("ascii", "ignore").decode().lower()
    return {t for t in _TOKEN.findall(plain) if t not in STOPWORDS and (len(t) > 1 or t == "c")}


def jaccard_score(a, b):
    """100 × |A∩B| / |A∪B|; 0 quando os dois conjuntos são vazios."""
    union = a | b
    return 100.0 * len(a & b) / len(union) if union else 0.0


def lexical_score(student, job):
    return jaccard_score(tokenize(student_text(student)), tokenize(job_text(job)))
