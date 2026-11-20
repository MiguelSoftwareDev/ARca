package A3SistemaDeFila.Server;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class config extends Machines implements AutoCloseable {
    private static final int TCP = 45455, UDP = 45454;
    public static final List<String> RECADOS = List.of("Sala disponível", "Favor aguardar",
        "Paciente encaminhado", "Solicito apoio da recepção");

    private record Vizinho(InetSocketAddress endereco, long visto) {}
    private final Map<String,Vizinho> vizinhos = new ConcurrentHashMap<>();
    private final Deque<String> recebidos = new ArrayDeque<>();
    private final ExecutorService tarefas = new ThreadPoolExecutor(6, 6, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(16), new ThreadPoolExecutor.CallerRunsPolicy());
    private final ScheduledExecutorService relogio = Executors.newSingleThreadScheduledExecutor();
    private ServerSocket tcp;
    private DatagramSocket udp;
    private volatile boolean ativo;

    public config(String id) { super(id); }
    public List<String> destinos() { return vizinhos.keySet().stream().sorted().toList(); }
    public synchronized List<String> avisos() { return List.copyOf(recebidos); }

    // Start peer discovery.
    public synchronized void iniciar() throws IOException {
        if (ativo) return;
        try {
            tcp = new ServerSocket(TCP);
            udp = new DatagramSocket(null);
            udp.setReuseAddress(true);
            udp.bind(new InetSocketAddress(UDP));
            udp.setBroadcast(true);
        } catch (IOException e) {
            close();
            throw e;
        }
        ativo = true;
        tarefas.execute(this::escutarAvisos);
        tarefas.execute(this::escutarPresenca);
        relogio.scheduleAtFixedRate(this::anunciar, 0, 3, TimeUnit.SECONDS);
    }

    private void anunciar() {
        vizinhos.values().removeIf(v -> System.currentTimeMillis() - v.visto() > 15000);
        byte[] dados = ("A3P2P|" + getId() + "|" + TCP).getBytes(StandardCharsets.UTF_8);
        try {
            for (NetworkInterface placa : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!placa.isUp() || placa.isLoopback()) continue;
                for (InterfaceAddress rede : placa.getInterfaceAddresses()) {
                    if (rede.getBroadcast() != null) anunciarPara(rede.getBroadcast(), dados);
                }
            }
        } catch (SocketException e) { falha("consultar interfaces"); }
    }

    private void anunciarPara(InetAddress broadcast, byte[] dados) {
        try { udp.send(new DatagramPacket(dados, dados.length, broadcast, UDP)); }
        catch (IOException e) { falha("anunciar presença"); }
    }

    private void escutarPresenca() {
        byte[] bytes = new byte[256];
        while (ativo) {
            DatagramPacket pacote = new DatagramPacket(bytes, bytes.length);
            try {
                udp.receive(pacote);
                String texto = new String(bytes, 0, pacote.getLength(), StandardCharsets.UTF_8);
                registrarVizinho(texto, pacote.getAddress());
            } catch (IOException e) { falha("receber presença"); }
        }
    }

    private void registrarVizinho(String texto, InetAddress ip) {
        String[] campos = texto.split("\\|", -1);
        if (campos.length != 3 || !campos[0].equals("A3P2P") || !campos[2].equals(String.valueOf(TCP))) return;
        String nome = campos[1];
        if (nome.equals(getId()) || !nome.matches("[a-zA-Z0-9_-]{1,32}")) return;
        if (!vizinhos.containsKey(nome) && vizinhos.size() >= 128) return;
        vizinhos.put(nome, new Vizinho(new InetSocketAddress(ip, TCP), System.currentTimeMillis()));
    }

    private void escutarAvisos() {
        while (ativo) {
            try {
                Socket cliente = tcp.accept();
                tarefas.execute(() -> receber(cliente));
            } catch (IOException e) { falha("aceitar aviso"); }
        }
    }

    private void receber(Socket cliente) {
        try (cliente) {
            cliente.setSoTimeout(5000);
            var entrada = new DataInputStream(cliente.getInputStream());
            String origem = entrada.readUTF(), aviso = entrada.readUTF();
            if (!origem.matches("[a-zA-Z0-9_-]{1,32}") || !RECADOS.contains(aviso)) return;
            synchronized (this) {
                if (recebidos.size() == 20) recebidos.removeLast();
                recebidos.addFirst(origem + " · " + aviso);
            }
            new DataOutputStream(cliente.getOutputStream()).writeUTF("OK");
        } catch (IOException e) { falha("ler aviso"); }
    }

    public void enviar(String destino, String mensagem) throws IOException {
        Vizinho vizinho = vizinhos.get(destino);
        if (vizinho == null || !RECADOS.contains(mensagem)) throw new IOException("Destino ou aviso inválido.");
        try (Socket socket = new Socket()) {
            socket.connect(vizinho.endereco(), 3000);
            socket.setSoTimeout(3000);
            var saida = new DataOutputStream(socket.getOutputStream());
            saida.writeUTF(getId());
            saida.writeUTF(mensagem);
            saida.flush();
            if (!new DataInputStream(socket.getInputStream()).readUTF().equals("OK"))
                throw new IOException("Entrega sem confirmação.");
        } catch (IOException e) {
            vizinhos.remove(destino, vizinho);
            throw e;
        }
    }

    public void enviarTodos(String mensagem) {
        for (String destino : destinos()) {
            try { enviar(destino, mensagem); }
            catch (IOException e) { falha("entregar aviso a " + destino); }
        }
    }

    public void listarMaquinas() {
        System.out.println(vizinhos.isEmpty() ? "Nenhum posto encontrado." : String.join(", ", destinos()));
    }

    private void falha(String operacao) {
        if (ativo) System.err.println("Falha ao " + operacao + ".");
    }

    public synchronized void close() {
        ativo = false;
        relogio.shutdownNow();
        if (udp != null) udp.close();
        try { if (tcp != null) tcp.close(); }
        catch (IOException e) { System.err.println("Falha ao fechar o posto Java."); }
        tarefas.shutdownNow();
    }

    public static void main(String[] args) throws IOException {
        try (config rede = new config(args.length == 0 ? Machine1 : args[0]); Scanner leitor = new Scanner(System.in)) {
            rede.iniciar();
            System.out.println("Comandos: /lista, /enviar DESTINO AVISO, /todos AVISO, /sair");
            System.out.println("Avisos: " + RECADOS);
            while (leitor.hasNextLine()) {
                String comando = leitor.nextLine().trim();
                if (comando.equals("/sair")) break;
                if (comando.equals("/lista")) rede.listarMaquinas();
                if (comando.startsWith("/todos ")) rede.enviarTodos(comando.substring(7));
                if (comando.startsWith("/enviar ")) {
                    String[] partes = comando.split("\\s+", 3);
                    try { if (partes.length == 3) rede.enviar(partes[1], partes[2]); }
                    catch (IOException e) { System.err.println(e.getMessage()); }
                }
            }
        }
    }
}
