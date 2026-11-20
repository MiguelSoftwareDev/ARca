import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Properties;

public final class TesteA3 {
    private static int casos;
    private static void conferir(boolean ok, String nome) {
        if (!ok) throw new AssertionError(nome);
        casos++;
        System.out.println("OK - " + nome);
    }
    private static void espera(Properties p, int id, String fase, int minutos, String grupo, String nivel) {
        p.setProperty(id + ".fase", fase);
        p.setProperty(id + ".entrada" + fase, Instant.now().minus(minutos,ChronoUnit.MINUTES).toString());
        p.setProperty(id + ".grupo", grupo);
        p.setProperty(id + ".nivel", nivel);
    }
    public static void main(String[] args) throws Exception {
        Properties p = new Properties();
        p.setProperty("total", "2");
        espera(p,1,"G",45,"Sem preferência","P3");
        espera(p,2,"G",0,"80 anos ou mais","P3");
        conferir(Fila.lista(p,"G",null).get(0)==1,"aging evita starvation no guichê");
        conferir(Sla.vencido(p,1,"G",Instant.now()),"SLA administrativo vencido");
        conferir(!Sla.vencido(p,2,"G",Instant.now()),"SLA administrativo dentro do prazo");
        espera(p,1,"M",260,"Sem preferência","P8");
        espera(p,2,"M",0,"Sem preferência","P3");
        p.setProperty("1.sala","Sala 01");
        p.setProperty("2.sala","Sala 01");
        conferir(Fila.lista(p,"M","Sala 01").get(0)==1,"aging clínico P3 P5 P8");
        espera(p,2,"M",0,"Sem preferência","P1");
        conferir(Fila.lista(p,"M","Sala 01").get(0)==2,"P1 não perde prioridade por aging");
        espera(p,2,"M",0,"Sem preferência","P2");
        conferir(Fila.lista(p,"M","Sala 01").get(0)==2,"P2 não perde prioridade por aging");
        // Reuse an administrative waiting state to audit a dequeue.
        espera(p,1,"G",40,"Sem preferência","P3");
        Fila.etapa(p,1,"R","funcionario123");
        conferir(Fila.numero(p,"auditoria.total")==1,"evento de desenfileiramento registrado");
        conferir("true".equals(p.getProperty("auditoria.1.vencido")),"violação de SLA registrada");
        Path dir=Files.createTempDirectory("arca-sql-");
        Auditoria.exportar(dir,p);
        String dump=Files.readString(dir.resolve("logs.sql"));
        conferir(dump.contains("INSERT INTO eventos_fila") && dump.contains("COMMIT;"),"SQL executável gerado");
        conferir(!dump.contains("funcionario123"),"sem login pessoal no dump SQL");
        System.out.println("Testes executados: " + casos);
        System.out.println("SQL de teste: " + dir.resolve("logs.sql"));
    }
}
