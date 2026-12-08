"""Métricas da avaliação do matching (US-43). Funções puras: sem rede, sem I/O.

Convenções: `scores` e `labels` são dicionários aninhados {estudante: {vaga: valor}}. O rótulo mais alto deve ter o score mais alto:
COMPATIBLE > PARTIAL > INCOMPATIBLE. Só `COMPATIBLE` conta como relevante na precisão@k.
"""
import math
from statistics import mean, median

LABEL_RANK = {"INCOMPATIBLE": 0, "PARTIAL": 1, "COMPATIBLE": 2}


def pairwise_agreement(scores, labels):
    """Concordância de pares ordenados, dentro de cada estudante (nunca entre estudantes).

    Só pares de vagas com rótulos diferentes são comparáveis. Concordante: a vaga de rótulo maior tem score maior.
    Empate de score conta como meio acerto em `agreement`.
    """
    concordant = discordant = tied = 0
    for student, by_job in scores.items():
        jobs = [j for j in by_job if j in labels.get(student, {})]
        for i, a in enumerate(jobs):
            for b in jobs[i + 1:]:
                ra, rb = LABEL_RANK[labels[student][a]], LABEL_RANK[labels[student][b]]
                if ra == rb:
                    continue
                high, low = (a, b) if ra > rb else (b, a)
                if by_job[high] > by_job[low]:
                    concordant += 1
                elif by_job[high] < by_job[low]:
                    discordant += 1
                else:
                    tied += 1
    comparable = concordant + discordant + tied
    return {"concordant": concordant, "discordant": discordant, "tied": tied, "comparable": comparable,
            "agreement": (concordant + 0.5 * tied) / comparable if comparable else None}


def precision_at_k(scores, labels, k):
    """Precisão@k média entre os estudantes que têm ao menos uma vaga COMPATIBLE (os demais não entram na média).

    Empate de score na borda do top-k é resolvido pelo valor esperado (como se o desempate fosse aleatório), para o
    resultado não depender da ordem em que a API devolveu as vagas. Se k > nº de vagas, usa-se o nº de vagas.
    """
    if k < 1:
        raise ValueError("k must be at least 1")
    values = []
    for student, by_job in scores.items():
        student_labels = labels.get(student, {})
        items = [(s, student_labels[j] == "COMPATIBLE") for j, s in by_job.items() if j in student_labels]
        if not any(relevant for _, relevant in items):
            continue
        cutoff = min(k, len(items))
        ranked = sorted(items, key=lambda x: x[0], reverse=True)
        boundary = ranked[cutoff - 1][0]
        above = [r for s, r in items if s > boundary]
        tied = [r for s, r in items if s == boundary]
        slots = cutoff - len(above)
        hits = sum(above) + slots * (sum(tied) / len(tied))
        values.append(hits / cutoff)
    return mean(values) if values else None


def mean_separation(scores, labels):
    """Média dos scores COMPATIBLE menos a média dos INCOMPATIBLE (todos os pares juntos). Mede a compressão do score."""
    by_class = {"COMPATIBLE": [], "INCOMPATIBLE": []}
    for student, by_job in scores.items():
        for job, score in by_job.items():
            label = labels.get(student, {}).get(job)
            if label in by_class:
                by_class[label].append(score)
    if not by_class["COMPATIBLE"] or not by_class["INCOMPATIBLE"]:
        return None
    return mean(by_class["COMPATIBLE"]) - mean(by_class["INCOMPATIBLE"])


def latency_summary(values_ms):
    """n, média, mediana, p95 (nearest-rank), mínimo e máximo, em ms."""
    if not values_ms:
        return {"n": 0, "mean": None, "median": None, "p95": None, "min": None, "max": None}
    ordered = sorted(values_ms)
    return {"n": len(ordered), "mean": mean(ordered), "median": median(ordered),
            "p95": ordered[math.ceil(0.95 * len(ordered)) - 1], "min": ordered[0], "max": ordered[-1]}


def resolve_labels(rater_a, rater_b, adjudicated=None):
    """Junta os rótulos de dois avaliadores.

    Retorna `final` (só pares com rótulo definido: acordo ou decisão em `adjudicated`), `disagreements`
    [(estudante, vaga, rótulo A, rótulo B)], `missing` (pares sem rótulo de algum avaliador) e `raw_agreement`
    (proporção de acordo bruto entre os pares rotulados pelos dois; None se não houver nenhum).
    """
    adjudicated = adjudicated or {}
    for source in (rater_a, rater_b, adjudicated):
        for by_job in source.values():
            for label in by_job.values():
                if label is not None and label not in LABEL_RANK:
                    raise ValueError(f"unknown label: {label!r}")
    final, disagreements, missing = {}, [], []
    both = agreed = 0
    for student in sorted(set(rater_a) | set(rater_b)):
        final[student] = {}
        a_labels, b_labels = rater_a.get(student, {}), rater_b.get(student, {})
        for job in sorted(set(a_labels) | set(b_labels)):
            a, b = a_labels.get(job), b_labels.get(job)
            if a is None or b is None:
                missing.append((student, job))
                continue
            both += 1
            if a == b:
                agreed += 1
                final[student][job] = a
                continue
            disagreements.append((student, job, a, b))
            decision = adjudicated.get(student, {}).get(job)
            if decision is not None:
                final[student][job] = decision
    return {"final": final, "disagreements": disagreements, "missing": missing,
            "raw_agreement": agreed / both if both else None}
