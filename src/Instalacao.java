import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.time.LocalDate;
import java.util.concurrent.*;
import javax.net.ssl.*;

final class Instalacao {
    private static volatile String estadoBackup = "Destino externo ainda não configurado.";
    static String estadoBackup() { return estadoBackup; }
    static String host() { return System.getenv().getOrDefault("ARCA_HOST", ""); }
    static String protocolo(HttpExchange x) { return x instanceof HttpsExchange ? "https://" : "http://"; }
    static HttpServer servidor(int porta) throws Exception {
        var endereco = new InetSocketAddress(porta);
        String cert = System.getenv("ARCA_CERTIFICADO");
        if (cert == null || cert.isBlank()) return HttpServer.create(endereco,32);
        String senha = System.getenv("ARCA_SENHA_CERTIFICADO");
        if (senha == null || senha.isEmpty()) throw new IOException("Informe ARCA_SENHA_CERTIFICADO.");
        KeyStore chaves = KeyStore.getInstance("PKCS12");
        try (InputStream arquivo = Files.newInputStream(Path.of(cert))) { chaves.load(arquivo,senha.toCharArray()); }
        var km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(chaves,senha.toCharArray());
        var tls = SSLContext.getInstance("TLS");
        tls.init(km.getKeyManagers(),null,null);
        HttpsServer http = HttpsServer.create(endereco,32);
        http.setHttpsConfigurator(new HttpsConfigurator(tls));
        return http;
    }

    static ScheduledExecutorService copias(Base base) throws IOException {
        String destino = System.getenv("ARCA_BACKUP");
        if (destino == null || destino.isBlank()) return null;
        Path pasta = Files.createDirectories(Path.of(destino)).toRealPath();
        if (pasta.startsWith(base.dir.toRealPath())) throw new IOException("Escolha uma pasta de backup fora da base.");
        copiar(base, pasta);
        var agenda = Executors.newSingleThreadScheduledExecutor();
        agenda.scheduleWithFixedDelay(() -> {
            try { copiar(base, pasta); }
            catch (IOException e) { estadoBackup = "Falha no backup externo. Confira o destino e as permissões."; System.err.println(estadoBackup); }
        },5,5,TimeUnit.MINUTES);
        return agenda;
    }
    private static void copiar(Base base, Path pasta) throws IOException {
        byte[] dados;
        synchronized (base) { dados = Files.readAllBytes(base.banco); }
        Base.gravar(pasta.resolve("fila-" + LocalDate.now() + ".enc"),dados);
        estadoBackup = "Última cópia concluída em " + Telas.hora(java.time.Instant.now().toString()) + ".";
    }

    static void restaurar(String[] args) throws Exception {
        if (args.length != 4) throw new IOException("Uso: --restaurar COPIA CHAVE NOVA_PASTA");
        Path destino = Path.of(args[3]).toAbsolutePath();
        if (Files.exists(destino)) throw new IOException("A pasta de restauração deve ser nova.");
        Path pai = destino.getParent();
        Files.createDirectories(pai);
        Path tmp = Files.createTempDirectory(pai,"arca-restauracao-");
        try {
            Files.copy(Path.of(args[1]),tmp.resolve("fila.enc"));
            Files.copy(Path.of(args[2]),tmp.resolve("chave.local"));
            try (Base validada = new Base(tmp)) {
                if (!validada.ler(p -> p.containsKey("hash.funcionario123"))) throw new IOException("Cópia incompleta.");
            }
            Files.move(tmp,destino);
            System.out.println("Base verificada e restaurada em " + destino);
        } finally {
            if (Files.exists(tmp)) {
                for (String item : new String[]{"fila.enc","chave.local","servidor.lock"}) Files.deleteIfExists(tmp.resolve(item));
                Files.deleteIfExists(tmp);
            }
        }
    }
}
