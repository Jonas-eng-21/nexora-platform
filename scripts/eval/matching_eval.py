#!/usr/bin/env python3
"""Coleta de dados da avaliação exploratória do matching (US-43; protocolo em context/andamento.md §10). Só biblioteca padrão.

Subcomandos (todos contra o backend de DESENVOLVIMENTO local; hosts que não sejam localhost/127.0.0.1/::1 são recusados):
  seed        cria no ambiente local 1 empresa, 4 estudantes e 5 vagas FICTÍCIOS (dataset.json) por HTTP e grava as credenciais
              geradas em --creds (modo 600; senhas nunca são impressas).
  collect     para cada estudante consulta GET /api/v1/matching/jobs duas vezes (1ª = "frio", 2ª = "quente"), mede a latência,
              registra structuredScore, semanticScore, score (híbrido) e scoreType, calcula a baseline léxica local e, se os
              rótulos dos dois avaliadores estiverem completos, as métricas. Grava o resultado em --out.
  evaluate    OFFLINE: relê um resultado já coletado (--results) e o dataset, junta os rótulos dos dois avaliadores e calcula as
              métricas, sem HTTP, backend nem Gemini. Se faltarem rótulos, lista os pares pendentes.
  deactivate  suspende as contas fictícias (admin) e apaga as vagas (empresa). Não remove linhas do banco: isso é SQL manual.

O Gemini fica DESLIGADO por padrão: o script recusa-se a começar se o .env ou o container do backend tiverem
GEMINI_MATCHING_ENABLED=true e interrompe na primeira resposta que não seja STRUCTURED, a menos que --allow-semantic seja dado
(isso exige autorização explícita do responsável; o script não liga nem desliga a flag e não limpa o cache text_embeddings).

Uso:  scripts/eval/matching_eval.py seed --creds scripts/eval/out/creds.json
      scripts/eval/matching_eval.py collect --creds scripts/eval/out/creds.json --out scripts/eval/out/results.json
"""
import argparse
import http.client
import json
import os
import re
import secrets
import subprocess
import sys
import time
import urllib.parse

import eval_metrics as metrics
import lexical_baseline as lexical

HERE = os.path.dirname(os.path.abspath(__file__))
LOOPBACK = ("localhost", "127.0.0.1", "::1")
FLAG = "GEMINI_MATCHING_ENABLED"
BACKEND_CONTAINER = "nexora-backend-1"


# ---------- dataset ----------

def validate_dataset(d):
    student_ids, job_ids = [s["id"] for s in d["students"]], [j["id"] for j in d["jobs"]]
    for kind, ids in (("student", student_ids), ("job", job_ids)):
        if len(set(ids)) != len(ids):
            raise ValueError(f"duplicate {kind} ids")
    for rater, by_student in d["labels"].items():
        for student, by_job in by_student.items():
            if student not in student_ids:
                raise ValueError(f"{rater}: unknown student {student}")
            for job, label in by_job.items():
                if job not in job_ids:
                    raise ValueError(f"{rater}: unknown job {job}")
                if label is not None and label not in metrics.LABEL_RANK:
                    raise ValueError(f"{rater}: unknown label {label!r} for {student}/{job}")
    return d


def load_dataset(path):
    with open(path, encoding="utf-8") as f:
        return validate_dataset(json.load(f))


# ---------- travas de segurança ----------

def gemini_flag_enabled(text):
    """True se alguma linha ativa `GEMINI_MATCHING_ENABLED=true` (serve para um .env e para a lista Env do `docker inspect`)."""
    for line in text.splitlines():
        m = re.match(rf"\s*{FLAG}\s*=\s*['\"]?(\w+)", line)
        if m and m.group(1).lower() == "true":
            return True
    return False


def require_local(base):
    if urllib.parse.urlparse(base).hostname not in LOOPBACK:
        sys.exit(f"recusado: {base} não é o ambiente local (só localhost, 127.0.0.1 ou ::1).")


def refuse_if_gemini_enabled(env_file):
    """Falha se o .env ou o container do backend tiverem o Gemini ligado. A checagem do container é best-effort."""
    if env_file and os.path.exists(env_file) and gemini_flag_enabled(open(env_file).read()):
        sys.exit(f"recusado: {FLAG}=true em {env_file}. Desligue a flag e recrie o backend, ou peça autorização para usar o Gemini.")
    try:
        out = subprocess.run(["docker", "inspect", "-f", '{{range .Config.Env}}{{println .}}{{end}}', BACKEND_CONTAINER],
                             capture_output=True, text=True, timeout=15)
        if out.returncode == 0 and gemini_flag_enabled(out.stdout):
            sys.exit(f"recusado: o container {BACKEND_CONTAINER} está com {FLAG}=true.")
    except (OSError, subprocess.SubprocessError):
        print("aviso: não consegui inspecionar o container do backend; confira a flag manualmente.", file=sys.stderr)


def guard_score_types(api_by_student, allow_semantic):
    bad = {r["match"]["scoreType"] for by_job in api_by_student.values() for r in by_job.values()} - {"STRUCTURED"}
    if bad and not allow_semantic:
        sys.exit(f"interrompido: o backend devolveu scoreType {sorted(bad)} (Gemini ligado?). Sem --allow-semantic o script não segue.")


# ---------- relatório ----------

def build_rows(dataset, api_by_student):
    students = {s["id"]: s for s in dataset["students"]}
    jobs = {j["id"]: j for j in dataset["jobs"]}
    rows = []
    for student_id, by_job in api_by_student.items():
        for job_id in jobs:
            if job_id not in by_job:
                raise ValueError(f"{student_id}: the API response has no result for {job_id}")
            m = by_job[job_id]["match"]
            rows.append({"student": student_id, "job": job_id, "structuredScore": m["structuredScore"],
                         "semanticScore": m.get("semanticScore"), "hybridScore": m["score"], "scoreType": m["scoreType"],
                         "lexicalScore": round(lexical.lexical_score(students[student_id], jobs[job_id]), 1),
                         "coldMs": by_job[job_id]["coldMs"], "warmMs": by_job[job_id]["warmMs"]})
    return rows


def _series(rows, field):
    out = {}
    for r in rows:
        out.setdefault(r["student"], {})[r["job"]] = r[field]
    return out


def compute_report(rows, final_labels):
    """Métricas por série de score; None se os rótulos finais não cobrem todos os pares coletados."""
    if any(r["job"] not in final_labels.get(r["student"], {}) for r in rows):
        return None
    fields = {"lexical": "lexicalScore", "structured": "structuredScore"}
    if all(r["semanticScore"] is not None for r in rows):
        fields["semantic"] = "semanticScore"
    if any(r["scoreType"] == "HYBRID" for r in rows):
        fields["hybrid"] = "hybridScore"
    series = {}
    for name, field in fields.items():
        scores = _series(rows, field)
        series[name] = {"pairwise": metrics.pairwise_agreement(scores, final_labels),
                        "p_at_1": metrics.precision_at_k(scores, final_labels, 1),
                        "p_at_2": metrics.precision_at_k(scores, final_labels, 2),
                        "separation": metrics.mean_separation(scores, final_labels)}
    types = {}
    for r in rows:
        types[r["scoreType"]] = types.get(r["scoreType"], 0) + 1
    return {"series": series, "scoreTypes": types,
            "latency": {"cold": metrics.latency_summary([r["coldMs"] for r in rows]),
                        "warm": metrics.latency_summary([r["warmMs"] for r in rows])}}


def evaluate(results, dataset):
    """Junta os rótulos do dataset ao resultado coletado e calcula as métricas (sem rede).

    `status` é "complete" (métricas calculadas) ou "incomplete" (`report` é None). Pendências: `missingPairs` (sem rótulo de
    algum avaliador), `undecided` (desacordo sem decisão em `adjudicated`) e `disagreements` (todos os desacordos, mesmo
    os já decididos, que continuam registrados).
    """
    labels = dataset["labels"]
    resolved = metrics.resolve_labels(labels["rater_a"], labels["rater_b"], labels.get("adjudicated"))
    undecided = [(s, j) for s, j, _, _ in resolved["disagreements"] if j not in resolved["final"].get(s, {})]
    report = compute_report(results["rows"], resolved["final"])
    return {"status": "complete" if report else "incomplete", "report": report, "missingPairs": resolved["missing"],
            "undecided": undecided, "disagreements": resolved["disagreements"], "rawAgreement": resolved["raw_agreement"],
            "table": format_table(results["rows"], resolved["final"])}


def format_table(rows, final_labels):
    head = "student job label  structured semantic hybrid type        lexical  coldMs warmMs"
    lines = [head]
    for r in rows:
        label = final_labels.get(r["student"], {}).get(r["job"]) or "-"
        lines.append(f"{r['student']:<7} {r['job']:<3} {label:<12}{r['structuredScore']:>6} {str(r['semanticScore']):>8} {r['hybridScore']:>6} "
                     f"{r['scoreType']:<11}{r['lexicalScore']:>7} {r['coldMs']:>7.0f} {r['warmMs']:>6.0f}")
    return "\n".join(lines)


# ---------- HTTP ----------

class Api:
    def __init__(self, base):
        u = urllib.parse.urlparse(base)
        self.host, self.port = u.hostname, u.port or 80

    def call(self, method, path, token=None, body=None):
        c = http.client.HTTPConnection(self.host, self.port, timeout=60)
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        start = time.perf_counter()
        c.request(method, path, body=json.dumps(body).encode() if body is not None else None, headers=headers)
        r = c.getresponse()
        raw = r.read()
        elapsed = (time.perf_counter() - start) * 1000
        try:
            return r.status, json.loads(raw), elapsed
        except ValueError:
            return r.status, None, elapsed

    def must(self, ok, what, *args, **kw):
        status, js, ms = self.call(*args, **kw)
        if status not in ok:
            sys.exit(f"FALHA em {what}: HTTP {status}")
        return js, ms

    def login(self, email, password):
        return self.must((200,), "login", "POST", "/api/v1/auth/login", body={"email": email, "password": password})[0]["accessToken"]


def env_value(env_file, key):
    for line in open(env_file):
        if line.startswith(key + "="):
            return line.rstrip("\n").split("=", 1)[1]
    sys.exit(f"{key} ausente em {env_file}")


def load_creds(path):
    with open(path) as f:
        return json.load(f)


def cmd_seed(args, dataset):
    api = Api(args.base)
    if os.path.exists(args.creds):
        sys.exit(f"{args.creds} já existe: o conjunto fictício já foi criado (não recrio).")
    tag = secrets.token_hex(3)
    accounts = {}
    for key, role in [("company", "COMPANY")] + [(s["id"], "STUDENT") for s in dataset["students"]]:
        email, password = f"avaliacao.{key.lower()}.{tag}@ficticio.invalid", secrets.token_urlsafe(18) + "Aa1"
        api.must((201,), f"cadastro {key}", "POST", "/api/v1/auth/register", body={"email": email, "password": password, "role": role})
        accounts[key] = {"email": email, "password": password}
    tokens = {k: api.login(v["email"], v["password"]) for k, v in accounts.items()}
    catalog = {}
    page = 0
    while True:
        js, _ = api.must((200,), "catálogo de competências", "GET", f"/api/v1/skills?size=100&page={page}", tokens["company"])
        catalog.update({x["name"]: x["id"] for x in js["content"]})
        page += 1
        if page >= js["totalPages"]:
            break

    def ids(names):
        missing = [n for n in names if n not in catalog]
        if missing:
            sys.exit(f"competências fora do catálogo: {missing}")
        return [catalog[n] for n in names]

    for s in dataset["students"]:
        t = tokens[s["id"]]
        api.must((200,), f"perfil {s['id']}", "PUT", "/api/v1/students/me", t, s["profile"])
        api.must((200,), f"competências {s['id']}", "PUT", "/api/v1/students/me/skills", t, {"skillIds": ids(s["skills"])})
        api.must((200,), f"currículo {s['id']}", "PUT", "/api/v1/students/me/resume", t, s["resume"])
        accounts[s["id"]]["userId"] = api.must((200,), "users/me", "GET", "/api/v1/users/me", t)[0]["id"]
    api.must((200,), "perfil da empresa", "PUT", "/api/v1/companies/me", tokens["company"],
             {"name": "[FICTICIO] Empresa de Avaliacao", "location": "Recife", "website": "https://ficticio.invalid",
              "description": "Empresa ficticia usada apenas para a avaliacao do matching."})
    jobs = {}
    for j in dataset["jobs"]:
        body = {k: j[k] for k in ("title", "description", "area", "location", "workModel", "level")}
        body.update(requiredSkillIds=ids(j["requiredSkills"]), desiredSkillIds=ids(j["desiredSkills"]))
        jobs[j["id"]] = api.must((201,), f"vaga {j['id']}", "POST", "/api/v1/jobs", tokens["company"], body)[0]["id"]
    os.makedirs(os.path.dirname(os.path.abspath(args.creds)), exist_ok=True)
    fd = os.open(args.creds, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w") as f:
        json.dump({"note": "contas FICTICIAS da avaliacao do matching; ambiente local", "tag": tag, "jobs": jobs, "accounts": accounts}, f, indent=1)
    print(f"conjunto fictício criado (tag {tag}): 1 empresa, {len(dataset['students'])} estudantes, {len(jobs)} vagas. Credenciais em {args.creds} (modo 600).")
    print("Para o Gemini, a allowlist (se houver) precisa dos userId desses estudantes e da empresa; isso é configuração local do .env.")


def fetch_matches(api, token, job_ids_by_api_id):
    """Lista GET /matching/jobs (todas as páginas) e devolve {id da vaga no dataset: item}, com a latência total das páginas."""
    found, total_ms, page = {}, 0.0, 0
    while True:
        js, ms = api.must((200,), "matching/jobs", "GET", f"/api/v1/matching/jobs?page={page}&size=100", token)
        total_ms += ms
        for item in js["content"]:
            key = job_ids_by_api_id.get(item["job"]["id"])
            if key:
                found[key] = item["match"]
        page += 1
        if page >= js["totalPages"] or len(found) == len(job_ids_by_api_id):
            return found, total_ms


def cmd_collect(args, dataset):
    api = Api(args.base)
    creds = load_creds(args.creds)
    by_api_id = {v: k for k, v in creds["jobs"].items()}
    api_by_student = {}
    for s in dataset["students"]:
        token = api.login(creds["accounts"][s["id"]]["email"], creds["accounts"][s["id"]]["password"])
        cold, cold_ms = fetch_matches(api, token, by_api_id)
        warm, warm_ms = fetch_matches(api, token, by_api_id)
        api_by_student[s["id"]] = {j: {"match": cold[j], "coldMs": cold_ms, "warmMs": warm_ms} for j in cold}
        guard_score_types({s["id"]: api_by_student[s["id"]]}, args.allow_semantic)  # para na primeira resposta não estruturada
    rows = build_rows(dataset, api_by_student)
    resolved = metrics.resolve_labels(dataset["labels"]["rater_a"], dataset["labels"]["rater_b"], dataset["labels"].get("adjudicated"))
    report = compute_report(rows, resolved["final"])
    print(format_table(rows, resolved["final"]))
    if report is None:
        print(f"\nmétricas NÃO calculadas: rótulos incompletos (pares sem rótulo de algum avaliador: {len(resolved['missing'])}; "
              f"desacordos sem decisão: {sum(1 for d in resolved['disagreements'] if d[1] not in resolved['final'].get(d[0], {}))}).")
    else:
        print("\n" + json.dumps(report, indent=1, default=str))
    result = {"collectedAt": time.strftime("%Y-%m-%dT%H:%M:%S%z"), "allowSemantic": args.allow_semantic, "rows": rows,
              "labels": {"disagreements": resolved["disagreements"], "missing": resolved["missing"], "rawAgreement": resolved["raw_agreement"]},
              "report": report,
              "note": "coldMs/warmMs são a latência da LISTA inteira do estudante (todas as vagas abertas), repetida em cada linha dele; "
                      "só distinguem cache frio de quente se text_embeddings foi limpa antes (passo autorizado à parte)."}
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=1, default=str)
    print(f"\nresultado gravado em {args.out}")


def cmd_evaluate(args, dataset):
    with open(args.results, encoding="utf-8") as f:
        results = json.load(f)
    r = evaluate(results, dataset)
    print(r["table"])
    print(f"\nacordo bruto entre os avaliadores: {r['rawAgreement']}; desacordos: {len(r['disagreements'])}")
    if r["status"] == "complete":
        print(json.dumps(r["report"], indent=1, default=str))
    else:
        print("\nmétricas NÃO calculadas: rótulos incompletos.")
        if r["missingPairs"]:
            print("pares sem rótulo de algum avaliador: " + ", ".join(f"{s}/{j}" for s, j in r["missingPairs"]))
        if r["undecided"]:
            print("desacordos sem decisão em 'adjudicated': " + ", ".join(f"{s}/{j}" for s, j in r["undecided"]))
    if args.out:
        os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
        with open(args.out, "w", encoding="utf-8") as f:
            json.dump({k: v for k, v in r.items() if k != "table"}, f, ensure_ascii=False, indent=1, default=str)
        print(f"\nresultado gravado em {args.out}")


def cmd_deactivate(args, dataset):
    api = Api(args.base)
    creds = load_creds(args.creds)
    admin = api.login(env_value(args.env_file, "ADMIN_EMAIL"), env_value(args.env_file, "ADMIN_PASSWORD"))
    company = api.login(creds["accounts"]["company"]["email"], creds["accounts"]["company"]["password"])
    for key, api_id in creds["jobs"].items():
        print(f"vaga {key}:", api.call("DELETE", f"/api/v1/jobs/{api_id}", company)[0])
    for key, acc in creds["accounts"].items():
        uid = acc.get("userId") or api.must((200,), "users/me", "GET", "/api/v1/users/me", api.login(acc["email"], acc["password"]))[0]["id"]
        print(f"conta {key} suspensa:", api.call("POST", f"/api/v1/admin/users/{uid}/suspend", admin, {"reason": "Conta ficticia da avaliacao do matching"})[0])


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("command", choices=("seed", "collect", "evaluate", "deactivate"))
    ap.add_argument("--base", default="http://localhost:8080")
    ap.add_argument("--dataset", default=os.path.join(HERE, "dataset.json"))
    ap.add_argument("--creds", default=os.path.join(HERE, "out", "creds.json"))
    ap.add_argument("--out", default=None, help="arquivo de saída (collect: out/results.json; evaluate: opcional)")
    ap.add_argument("--results", default=os.path.join(HERE, "out", "results-gemini.json"), help="resultado coletado, lido por evaluate")
    ap.add_argument("--env-file", default=os.path.join(HERE, "..", "..", ".env"))
    ap.add_argument("--allow-semantic", action="store_true", help="aceita respostas HYBRID/FALLBACK (só com autorização explícita)")
    ap.add_argument("--dry-run", action="store_true", help="valida o dataset e mostra o plano, sem rede")
    args = ap.parse_args(argv)
    dataset = load_dataset(args.dataset)
    if args.dry_run:
        print(f"dataset ok: {len(dataset['students'])} estudantes x {len(dataset['jobs'])} vagas = "
              f"{len(dataset['students']) * len(dataset['jobs'])} pares; comando '{args.command}' não executado (--dry-run).")
        return 0
    if args.command == "evaluate":  # offline: sem checagem de host nem de Gemini, sem rede
        cmd_evaluate(args, dataset)
        return 0
    args.out = args.out or os.path.join(HERE, "out", "results.json")
    require_local(args.base)
    if not args.allow_semantic and args.command != "deactivate":
        refuse_if_gemini_enabled(args.env_file)
    {"seed": cmd_seed, "collect": cmd_collect, "deactivate": cmd_deactivate}[args.command](args, dataset)
    return 0


if __name__ == "__main__":
    sys.exit(main())
