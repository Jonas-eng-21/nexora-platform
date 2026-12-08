-- Turno e bolsa/salário da vaga (Ponto 4 da banca). Campos informativos e opcionais: não entram no score do matching.
-- Migração aditiva: as vagas existentes ficam com tudo nulo ("não informado") e nenhuma linha é reescrita.
-- A bolsa é uma faixa em reais; é possível informar só o mínimo, só o máximo ou os dois.
ALTER TABLE jobs
    ADD COLUMN shift      varchar(20),
    ADD COLUMN salary_min numeric(10, 2),
    ADD COLUMN salary_max numeric(10, 2);

ALTER TABLE jobs ADD CONSTRAINT ck_jobs_shift
    CHECK (shift IS NULL OR shift IN ('MORNING', 'AFTERNOON', 'EVENING', 'FULL_TIME', 'FLEXIBLE'));
ALTER TABLE jobs ADD CONSTRAINT ck_jobs_salary_range
    CHECK ((salary_min IS NULL OR salary_min >= 0)
       AND (salary_max IS NULL OR salary_max >= 0)
       AND (salary_min IS NULL OR salary_max IS NULL OR salary_min <= salary_max));
