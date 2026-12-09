-- Duração do estágio/contrato em meses (Ponto 4 da banca). Campo informativo e opcional: não entra no score do matching.
-- Migração aditiva: as vagas existentes ficam com a duração nula ("não informada") e nenhuma linha é reescrita.
ALTER TABLE jobs ADD COLUMN duration_months smallint;
ALTER TABLE jobs ADD CONSTRAINT ck_jobs_duration_months CHECK (duration_months IS NULL OR duration_months > 0);
