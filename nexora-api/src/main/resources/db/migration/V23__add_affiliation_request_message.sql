-- Mensagem opcional do estudante no pedido de vínculo (Ponto 5, nível 3 da banca), por exemplo para explicar à
-- universidade por que pede um novo vínculo depois de uma revogação. É informativa: não participa de nenhuma regra
-- de aprovação, revogação ou elegibilidade. Migração aditiva: os vínculos existentes ficam com a mensagem nula.
ALTER TABLE university_affiliations ADD COLUMN request_message varchar(500);
