import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.util.*;
import java.util.function.Function;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Base implements AutoCloseable {
    static final SecureRandom RANDOM = new SecureRandom();
    final Path dir, banco, copia;
    private final FileChannel canal;
    private final FileLock trava;
    private final SecretKeySpec chave;
    private Properties dados;
    static byte[] random(int n) { byte[] b = new byte[n]; RANDOM.nextBytes(b); return b; }
    static String token() { return Base64.getUrlEncoder().withoutPadding().encodeToString(random(24)); }

    Base(Path dir) throws Exception {
        this.dir = dir;
        Files.createDirectories(dir);
        if (Files.getFileStore(dir).supportsFileAttributeView("posix"))
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        banco = dir.resolve("fila.enc"); copia = dir.resolve("fila.anterior.enc");
        canal = FileChannel.open(dir.resolve("servidor.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        trava = canal.tryLock();
        if (trava == null) throw new IOException("Outra instância está usando a base.");
        Path key = dir.resolve("chave.local");
        boolean chaveExistente=Files.exists(key);
        if (!chaveExistente) {
            if (Files.exists(banco) || Files.exists(copia)) throw new IOException("Chave ausente. Restaure o backup completo.");
            gravar(key, random(32));
        }
        byte[] bytes = Files.readAllBytes(key);
        if (bytes.length != 32) throw new IOException("Chave inválida. Restaure o backup completo.");
        chave = new SecretKeySpec(bytes,"AES");
        if (!Files.exists(banco) && (Files.exists(copia) || chaveExistente)) throw new IOException("Base principal ausente. Verifique a cópia anterior.");
        dados = new Properties();
        if (Files.exists(banco)) {
            dados = carregar(banco);
        } else dados.setProperty("versao","1");
        try { Auditoria.exportar(dir,dados); }
        catch (IOException e) { System.err.println("Auditoria SQL: " + e.getMessage()); }
    }
    private Properties carregar(Path arquivo) throws Exception {
        if (Files.size(arquivo) > 17L*1024*1024) throw new IOException("Base acima do limite.");
        byte[] raw = Files.readAllBytes(arquivo);
        if (raw.length < 28) throw new IOException("Base incompleta.");
        Cipher c = cipher(Cipher.DECRYPT_MODE, Arrays.copyOf(raw,12));
        Properties p = new Properties();
        p.load(new ByteArrayInputStream(c.doFinal(raw,12,raw.length-12)));
        if (!"1".equals(p.getProperty("versao"))) throw new IOException("Formato de base incompatível.");
        return p;
    }

    private static boolean fila(String campo) {
        return campo.matches("[0-9]+[.].+") || campo.startsWith("auditoria.") || Set.of("total","med","ajuda").contains(campo);
    }

    // Archive or resume the queue.
    synchronized void abrirTurno(boolean retomar) throws Exception {
        boolean ocupado = dados.containsKey("total") || dados.containsKey("ajuda");
        Path turnos = dir.resolve("turnos");
        if (retomar) {
            String anterior = dados.getProperty("turno.anterior","");
            if (ocupado || anterior.isEmpty()) return;
            Properties salvo = carregar(turnos.resolve(anterior));
            alterar(p -> {
                for (String k : salvo.stringPropertyNames()) if (fila(k)) p.setProperty(k,salvo.getProperty(k));
                return null;
            });
            return;
        }
        if (!ocupado) return;
        Files.createDirectories(turnos);
        String nome = "turno-" + System.currentTimeMillis() + "-" + UUID.randomUUID() + ".enc";
        gravar(turnos.resolve(nome), Files.readAllBytes(banco));
        alterar(p -> {
            p.keySet().removeIf(k -> fila((String)k));
            p.setProperty("turno.anterior",nome);
            return null;
        });
    }

    private Cipher cipher(int modo, byte[] iv) throws GeneralSecurityException {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(modo,chave,new GCMParameterSpec(128,iv)); return c;
    }
    static void gravar(Path destino, byte[] bytes) throws IOException {
        Path tmp=Files.createTempFile(destino.getParent(),"arca-",".tmp");
        try {
            try(FileChannel out=FileChannel.open(tmp,StandardOpenOption.WRITE)) {
                ByteBuffer buffer=ByteBuffer.wrap(bytes);
                while(buffer.hasRemaining()) out.write(buffer);
                out.force(true);
            }
            Files.move(tmp,destino,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    String uso() {
        try { return String.format(Locale.ROOT,"%.1f MiB", Files.size(banco)/1048576.0); }
        catch (IOException e) { return "tamanho indisponível"; }
    }
    private String painel;
    synchronized String painel(){
        if(painel==null)painel=Publico.painel(dados);
        return painel;
    }
    synchronized <T> T ler(Function<Properties,T> acao) { return acao.apply(dados); }
    synchronized <T> T alterar(Function<Properties,T> acao) throws Exception {
        Properties novos=(Properties)dados.clone();
        T resultado=acao.apply(novos);
        ByteArrayOutputStream texto=new ByteArrayOutputStream();
        novos.store(texto,null);
        if(texto.size()>16*1024*1024) throw new IOException("Limite de armazenamento atingido.");
        byte[] iv=random(12), bytes=cipher(Cipher.ENCRYPT_MODE,iv).doFinal(texto.toByteArray());
        if(Files.exists(banco)) gravar(copia,Files.readAllBytes(banco));
        gravar(banco,ByteBuffer.allocate(12+bytes.length).put(iv).put(bytes).array());
        dados=novos; painel=null;
        try { Auditoria.exportar(dir,dados); }
        catch (IOException e) { System.err.println("Auditoria SQL: " + e.getMessage()); }
        return resultado;
    }
    public void close() throws IOException { trava.release(); canal.close(); }
}
