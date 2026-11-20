-- ARca - modelo de auditoria para SQLite.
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
CREATE INDEX IF NOT EXISTS idx_eventos_atendimento
    ON eventos_fila (atendimento_id, horario);
