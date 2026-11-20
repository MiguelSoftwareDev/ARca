package SystemPriority;

import java.time.Instant;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

public final class Prioridade {
    public static final List<String> GRUPOS = List.of(
        "Sem preferência", "80 anos ou mais", "60 a 79 anos", "Pessoa com deficiência",
        "Pessoa com TEA", "Gestante", "Lactante", "Pessoa com criança de colo",
        "Pessoa obesa", "Mobilidade reduzida", "Doador de sangue"
    );
    public static final List<String> NIVEIS = List.of("P1", "P2", "P3", "P5", "P8");

    public static int preferencia(String grupos) {
        int maior = 0;
        for (String grupo : grupos.split(" · ")) {
            if (!GRUPOS.contains(grupo)) throw new IllegalArgumentException("Preferência inválida.");
            int classe = switch (grupo) {
                case "80 anos ou mais" -> 5;
                case "Sem preferência" -> 0;
                case "Doador de sangue" -> 1;
                default -> 3;
            };
            maior = Math.max(maior, classe);
        }
        return maior;
    }

    private static Instant entrada(Properties dados, int id, String fase) {
        String chave = id + ".";

        String hora = dados.getProperty(chave + "entrada" + fase, dados.getProperty(chave + "hora" + fase));
        return Instant.parse(hora);
    }

    // Aging prevents indefinite waiting in administrative queues.
    static long espera(Properties dados, int id, String fase, Instant agora) {
        return Math.max(0, Duration.between(entrada(dados, id, fase), agora).toMinutes());
    }

    public static Comparator<Integer> ordem(Properties dados, String fase) {
        if (!List.of("G", "T", "M").contains(fase)) return Comparator.naturalOrder();
        Instant agora = Instant.now();
        Comparator<Integer> desempate = Comparator.<Integer>comparingInt(
            id -> preferencia(dados.getProperty(id + ".grupo", "Sem preferência")))
            .reversed().thenComparing(id -> entrada(dados, id, fase)).thenComparingInt(id -> id);
        if (!fase.equals("M")) {
            return Comparator.<Integer>comparingLong(id ->
                -(preferencia(dados.getProperty(id + ".grupo", "Sem preferência")) * 6L
                + espera(dados, id, fase, agora))).thenComparing(desempate);
        }
        return (a, b) -> {
            int na = NIVEIS.indexOf(dados.getProperty(a + ".nivel"));
            int nb = NIVEIS.indexOf(dados.getProperty(b + ".nivel"));
            if (na < 0 || nb < 0) throw new IllegalStateException("Nível clínico inválido.");
            // Critical clinical categories cannot be overtaken by aging.
            if (na < 2 || nb < 2) {
                if (na != nb) return Integer.compare(na, nb);
                return desempate.compare(a, b);
            }
            long sa = pontosClinicos(na) + espera(dados, a, fase, agora);
            long sb = pontosClinicos(nb) + espera(dados, b, fase, agora);
            int resultado = Long.compare(sb, sa);
            return resultado != 0 ? resultado : desempate.compare(a, b);
        };
    }

    private static int pontosClinicos(int nivel) {
        return switch (nivel) {
            case 2 -> 240; // P3
            case 3 -> 120; // P5
            default -> 0; // P8
        };
    }
}
