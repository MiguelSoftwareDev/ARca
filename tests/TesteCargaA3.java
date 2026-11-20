import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Properties;

public final class TesteCargaA3 {
    public static void main(String[] args) {
        int total = 3000;
        Properties dados = new Properties();
        dados.setProperty("total", Integer.toString(total));
        Instant agora = Instant.now();
        for (int id=1; id<=total; id++) {
            dados.setProperty(id + ".fase", "G");
            dados.setProperty(id + ".grupo", id % 7 == 0 ? "80 anos ou mais" : "Sem preferência");
            dados.setProperty(id + ".entradaG", agora.minus(id % 180, ChronoUnit.MINUTES).toString());
        }
        long inicio = System.nanoTime();
        var ordenados = Fila.lista(dados, "G", null);
        long ms = (System.nanoTime() - inicio) / 1000000;
        if (ordenados.size()!=total || new HashSet<>(ordenados).size()!=total)
            throw new AssertionError("Faltam senhas ou existem duplicatas.");
        for (int i=1; i<ordenados.size(); i++) {
            var ordem = SystemPriority.Prioridade.ordem(dados, "G");
            if (ordem.compare(ordenados.get(i-1),ordenados.get(i))>0)
                throw new AssertionError("Ordenação inválida.");
        }
        System.out.println("Teste de carga: " + total + " senhas ordenadas sem duplicatas.");
        System.out.println("Tempo de filtragem e ordenação: " + ms + " ms (máquina local).");
    }
}
