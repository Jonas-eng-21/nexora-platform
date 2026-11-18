#!/usr/bin/env python3
"""Conjunto MÍNIMO de contas e registros 100% FICTÍCIOS para validar o matching híbrido em produção.

Cria (via API pública, como qualquer usuário, auditado): 1 universidade, 1 estudante (vínculo aprovado, perfil, competências e
currículo estruturado), 1 empresa e 1 vaga. Tudo identificado como fictício: e-mails @ficticio.invalid e nomes iniciados por
"[FICTICIO]". As senhas são geradas aqui, gravadas em --creds (modo 600) e NUNCA impressas. Idempotente: se o arquivo de
credenciais existir, recusa (não recria).
Desativação SEM tocar no banco: use o painel/API de ADMIN (suspender os usuários e encerrar a vaga; ver --deactivate).

Uso:  scripts/prod/demo-seed.py --base https://127.0.0.1 --host nexoraplataform.tech --env-file .env.prod --creds /opt/nexora/demo-creds.json
      scripts/prod/demo-seed.py ... --deactivate      (suspende as contas fictícias e encerra a vaga; reversível pelo ADMIN)
"""
import argparse, http.client, json, os, secrets, ssl, sys, urllib.parse

ap = argparse.ArgumentParser()
ap.add_argument("--base", required=True); ap.add_argument("--host", default=None); ap.add_argument("--env-file", required=True)
ap.add_argument("--creds", required=True); ap.add_argument("--cafile", default=None); ap.add_argument("--deactivate", action="store_true")
a = ap.parse_args()
u = urllib.parse.urlparse(a.base)
ctx = ssl.create_default_context(cafile=a.cafile) if u.scheme == "https" else None
if a.cafile is None and u.hostname in ("127.0.0.1", "localhost"):
    ctx = ssl.create_default_context(); ctx.check_hostname = False; ctx.verify_mode = ssl.CERT_NONE  # só loopback

def envval(k):
    for l in open(a.env_file):
        if l.startswith(k + "="): return l.rstrip("\n").split("=", 1)[1]
    sys.exit(f"{k} ausente em {a.env_file}")

def req(method, path, token=None, body=None):
    c = (http.client.HTTPSConnection if u.scheme == "https" else http.client.HTTPConnection)(u.hostname, u.port or (443 if u.scheme == "https" else 80), **({"context": ctx} if ctx else {}), timeout=60)
    h = {"Content-Type": "application/json"}
    if a.host: h["Host"] = a.host
    if token: h["Authorization"] = f"Bearer {token}"
    c.request(method, path, body=json.dumps(body).encode() if body is not None else None, headers=h)
    r = c.getresponse(); raw = r.read()
    try: return r.status, json.loads(raw)
    except Exception: return r.status, None

def must(s, ok, what):
    if s not in ok: sys.exit(f"FALHA em {what}: HTTP {s}")

s, js = req("POST", "/api/v1/auth/login", body={"email": envval("ADMIN_EMAIL"), "password": envval("ADMIN_PASSWORD")})
must(s, (200,), "login ADMIN"); admin = js["accessToken"]

if a.deactivate:
    creds = json.load(open(a.creds))
    for role, c in creds["accounts"].items():
        s, js = req("GET", f"/api/v1/admin/users?size=200", admin)
        uid = next((x["id"] for x in js.get("content", []) if x.get("email") == c["email"]), None)
        if uid: print(role, "suspenso:", req("POST", f"/api/v1/admin/users/{uid}/suspend", admin, {"reason": "Conta ficticia de validacao (US-40)"})[0])
    if creds.get("jobId"): print("vaga encerrada:", req("POST", f"/api/v1/admin/jobs/{creds['jobId']}/close", admin, {"reason": "Vaga ficticia de validacao (US-40)"})[0])
    sys.exit(0)

if os.path.exists(a.creds): sys.exit(f"{a.creds} já existe: o conjunto fictício já foi criado (não recrio).")
tag = secrets.token_hex(3)
pw = {r: secrets.token_urlsafe(18) + "Aa1" for r in ("university", "student", "company")}
em = {r: f"ficticio.{r}.{tag}@ficticio.invalid" for r in pw}

s, _ = req("POST", "/api/v1/auth/register", body={"email": em["university"], "password": pw["university"], "role": "UNIVERSITY",
    "university": {"name": f"[FICTICIO] Universidade de Validacao {tag}", "acronym": "FICT", "location": "Recife", "website": "https://ficticio.invalid", "description": "Instituicao ficticia usada apenas para validar o Nexora."}})
must(s, (201,), "cadastro universidade")
s, js = req("GET", "/api/v1/admin/universities?status=PENDING_APPROVAL", admin); must(s, (200,), "listar universidades")
uid = next(i["id"] for i in js.get("content", js) if i.get("name", "").endswith(tag))
must(req("POST", f"/api/v1/admin/universities/{uid}/approve", admin, {"reason": "Ficticia (US-40)"})[0], (200,), "aprovar universidade")
for r, role in (("student", "STUDENT"), ("company", "COMPANY")):
    must(req("POST", "/api/v1/auth/register", body={"email": em[r], "password": pw[r], "role": role})[0], (201,), f"cadastro {r}")
tok = {r: req("POST", "/api/v1/auth/login", body={"email": em[r], "password": pw[r]})[1]["accessToken"] for r in pw}

must(req("PUT", "/api/v1/students/me", tok["student"], {"fullName": "[FICTICIO] Estudante de Validacao", "course": "Sistemas de Informacao", "institution": f"[FICTICIO] Universidade de Validacao {tag}", "location": "Recife", "summary": "Estudante ficticio interessado em desenvolvimento backend com Java, APIs REST e bancos de dados relacionais."})[0], (200,), "perfil do estudante")
s, js = req("POST", "/api/v1/affiliations", tok["student"], {"universityId": uid}); must(s, (200, 201), "vinculo"); aff = js["id"]
must(req("POST", f"/api/v1/affiliations/{aff}/approve", tok["university"], {})[0], (200,), "aprovar vinculo")
skills = {}
for n in ("Java", "Spring Boot", "PostgreSQL", "API REST"):
    s, js = req("POST", "/api/v1/skills", tok["company"], {"name": n}); must(s, (200, 201, 409), f"competencia {n}")
    if s in (200, 201): skills[n] = js["id"]
if len(skills) < 4:
    s, js = req("GET", "/api/v1/skills?size=200", tok["student"]); 
    for x in js.get("content", js): skills.setdefault(x["name"], x["id"])
sel = [skills[n] for n in ("Java", "Spring Boot", "PostgreSQL", "API REST") if n in skills]
must(req("PUT", "/api/v1/students/me/skills", tok["student"], {"skillIds": sel})[0], (200,), "competencias do estudante")
resume = {"education": [{"institution": "[FICTICIO] Universidade de Validacao", "course": "Sistemas de Informacao", "degree": "Bacharelado", "startYear": 2023, "endYear": 2027}],
  "experiences": [{"company": "[FICTICIO] Empresa de Exemplo", "role": "Estagiario de Desenvolvimento", "description": "Desenvolvimento de endpoints REST em Java com Spring Boot, modelagem e consultas em PostgreSQL, testes automatizados e revisao de codigo.", "startDate": "2025-02", "endDate": "2025-12"}],
  "projects": [{"name": "API de biblioteca universitaria", "description": "Servico REST para emprestimo de livros com autenticacao JWT, persistencia em PostgreSQL e documentacao OpenAPI.", "url": "https://ficticio.invalid/projeto"}],
  "courses": [{"name": "Persistencia de dados com JPA", "institution": "[FICTICIO] Plataforma de Cursos", "year": 2025}],
  "softSkills": ["Comunicacao", "Trabalho em equipe"], "interests": ["Arquitetura de software", "Banco de dados"],
  "interestAreas": ["BACKEND"], "preferredWorkModels": ["REMOTE", "HYBRID"]}
must(req("PUT", "/api/v1/students/me/resume", tok["student"], resume)[0], (200,), "curriculo estruturado")
must(req("PUT", "/api/v1/companies/me", tok["company"], {"name": "[FICTICIO] Empresa de Validacao", "location": "Recife", "website": "https://ficticio.invalid", "description": "Empresa ficticia usada apenas para validar o Nexora."})[0], (200,), "perfil da empresa")
s, js = req("POST", "/api/v1/jobs", tok["company"], {"title": "[FICTICIO] Estagio em Desenvolvimento Backend Java", "description": "Vaga ficticia: desenvolver e testar APIs REST com Java e Spring Boot, consultas em banco de dados PostgreSQL, integracao e boas praticas de engenharia de software.", "area": "BACKEND", "location": "Recife", "workModel": "REMOTE", "level": "INTERNSHIP", "requiredSkillIds": sel[:2], "desiredSkillIds": sel[2:]})
must(s, (201,), "vaga"); job = js["id"]
ids = {r: req("GET", "/api/v1/users/me", tok[r])[1]["id"] for r in pw}   # IDs imutáveis: base da allowlist do Gemini
fd = os.open(a.creds, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
with os.fdopen(fd, "w") as f: json.dump({"note": "contas FICTICIAS de validacao (US-40); nao compartilhe a de ADMIN", "tag": tag, "jobId": job,
    "accounts": {r: {"email": em[r], "userId": ids[r], "password": pw[r]} for r in pw}}, f, indent=1)
print(f"conjunto ficticio criado (tag {tag}); credenciais em {a.creds} (modo 600), não impressas.")
