-- Nota estruturada de compatibilidade no momento do envio da candidatura (Ponto 3 da banca, opção A).
-- Registra só aquele instante (um valor por candidatura), não uma série histórica. Fica nula quando o currículo-base
-- não tinha nada para comparar e em todas as candidaturas anteriores a esta migração. A versão do algoritmo
-- acompanha a nota para ela poder ser interpretada se os critérios mudarem. Migração aditiva: nenhuma linha é
-- reescrita e as restrições de V16 a V18 não são tocadas. A nota é gravada uma vez, na criação (updatable = false).
ALTER TABLE applications
    ADD COLUMN match_score_at_application smallint,
    ADD COLUMN match_algorithm_version    varchar(20);

ALTER TABLE applications ADD CONSTRAINT ck_applications_match_score_range
    CHECK (match_score_at_application IS NULL OR match_score_at_application BETWEEN 0 AND 100);
-- Nota e versão andam juntas: ou as duas existem ou nenhuma.
ALTER TABLE applications ADD CONSTRAINT ck_applications_match_score_pair
    CHECK ((match_score_at_application IS NULL) = (match_algorithm_version IS NULL));
