import java.time.Duration;
import java.time.Instant;
import java.util.Properties;

final class Sla {
    static int limite(Properties p, int id, String fase) {
        return switch (fase) {
            case "G" -> 30;
            case "T" -> 20;
            case "M" -> switch (Fila.obter(p,id,"nivel")) {
                case "P1" -> 5;
                case "P2" -> 15;
                case "P3" -> 60;
                case "P5" -> 120;
                case "P8" -> 240;
                default -> throw new IllegalStateException("Classificação clínica ausente.");
            };
            default -> 0;
        };
    }

    static long minutos(Properties p, int id, String fase, Instant agora) {
        String valor = p.getProperty(id + ".entrada" + fase,
            p.getProperty(id + ".hora" + fase, agora.toString()));
        return Math.max(0, Duration.between(Instant.parse(valor), agora).toMinutes());
    }

    static boolean vencido(Properties p, int id, String fase, Instant agora) {
        return minutos(p,id,fase,agora) >= limite(p,id,fase);
    }
}
