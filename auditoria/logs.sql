-- Dados ficticios de demonstracao. O arquivo real e gerado no diretorio de dados do ARca.
BEGIN TRANSACTION;
CREATE TABLE IF NOT EXISTS eventos_fila (
    id_evento INTEGER PRIMARY KEY,
    atendimento_id INTEGER NOT NULL,
    horario TEXT NOT NULL,
    etapa_origem TEXT NOT NULL,
    etapa_destino TEXT NOT NULL,
    perfil TEXT NOT NULL,
    espera_min INTEGER,
    limite_sla_min INTEGER,
    sla_vencido INTEGER
);
INSERT INTO eventos_fila VALUES (1, 1, '2026-11-20T12:00:00Z', '', 'G', 'totem', NULL, NULL, NULL);
INSERT INTO eventos_fila VALUES (2, 1, '2026-11-20T12:40:00Z', 'G', 'R', 'equipe', 40, 30, 1);
INSERT INTO eventos_fila VALUES (3, 1, '2026-11-20T12:44:00Z', 'R', 'T', 'equipe', NULL, NULL, NULL);
COMMIT;
