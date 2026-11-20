import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Properties;

final class Auditoria {
    static void registrar(Properties p, int id, String antes, String depois, String operador) {
        int n = Fila.proximo(p,"auditoria.total");
        String prefixo = "auditoria." + n + ".";
        p.setProperty(prefixo + "hora", Instant.now().toString());
        p.setProperty(prefixo + "id", Integer.toString(id));
        p.setProperty(prefixo + "antes", antes);
        p.setProperty(prefixo + "depois", depois);
        String perfil = operador.equals("totem") ? "totem" :
            operador.startsWith("medico") ? "consultorio" :
            operador.startsWith("triagem") ? "triagem" : "equipe";
        p.setProperty(prefixo + "perfil", perfil);
        if (antes.equals("G") || antes.equals("T") || antes.equals("M")) {
            long minutos = Sla.minutos(p,id,antes,Instant.now());
            int limite = Sla.limite(p,id,antes);
            p.setProperty(prefixo + "espera", Long.toString(minutos));
            p.setProperty(prefixo + "limite", Integer.toString(limite));
            p.setProperty(prefixo + "vencido", Boolean.toString(minutos >= limite));
        }
    }

    private static String sql(String texto) { return "'" + texto.replace("'", "''") + "'"; }

    static void exportar(Path dir, Properties p) throws IOException {
        StringBuilder b = new StringBuilder("-- ARca: eventos do turno atual. Sem dados pessoais de pacientes.\n");
        b.append("BEGIN TRANSACTION;\n");
        b.append("CREATE TABLE IF NOT EXISTS eventos_fila (id_evento INTEGER PRIMARY KEY, atendimento_id INTEGER NOT NULL, horario TEXT NOT NULL, etapa_origem TEXT NOT NULL, etapa_destino TEXT NOT NULL, perfil TEXT NOT NULL, espera_min INTEGER, limite_sla_min INTEGER, sla_vencido INTEGER);\n");
        for (int n = 1; n <= Fila.numero(p,"auditoria.total"); n++) {
            String k = "auditoria." + n + ".";
            b.append("INSERT INTO eventos_fila (id_evento, atendimento_id, horario, etapa_origem, etapa_destino, perfil, espera_min, limite_sla_min, sla_vencido) VALUES (")
                .append(n).append(',').append(Integer.parseInt(p.getProperty(k+"id"))).append(',')
                .append(sql(p.getProperty(k+"hora"))).append(',')
                .append(sql(p.getProperty(k+"antes", ""))).append(',')
                .append(sql(p.getProperty(k+"depois", ""))).append(',')
                .append(sql(p.getProperty(k+"perfil", "equipe"))).append(',')
                .append(p.getProperty(k+"espera", "NULL")).append(',')
                .append(p.getProperty(k+"limite", "NULL")).append(',')
                .append(p.containsKey(k+"vencido") ? (Boolean.parseBoolean(p.getProperty(k+"vencido")) ? "1" : "0") : "NULL")
                .append(");\n");
        }
        b.append("COMMIT;\n");
        Base.gravar(dir.resolve("logs.sql"), b.toString().getBytes(StandardCharsets.UTF_8));
    }
}
