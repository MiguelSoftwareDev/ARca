import com.sun.net.httpserver.HttpExchange;
import java.util.*;
import java.net.InetAddress;

final class Totem {
    private static final Set<String> POSTOS = new HashSet<>(Arrays.asList(
        System.getenv().getOrDefault("ARCA_POSTOS","").strip().split("[,; ]+")));
    private static final Set<String> PUBLICOS = Set.of("/recibo","/privacidade","/arca.jpg",
        "/estilo.css","/categorias.png");

    // Check workstation access.
    static boolean restrito(HttpExchange x) {
        var h = x.getRequestHeaders();
        String navegador = Objects.toString(h.getFirst("User-Agent"),"").toLowerCase(Locale.ROOT);
        String plataforma = Objects.toString(h.getFirst("Sec-CH-UA-Platform"),"").toLowerCase(Locale.ROOT);
        InetAddress ip = x.getRemoteAddress().getAddress();
        if (!ip.isLoopbackAddress() && !POSTOS.contains(ip.getHostAddress())) return true;
        if ("?1".equals(h.getFirst("Sec-CH-UA-Mobile")) || plataforma.contains("android") || plataforma.contains("ios")) return true;
        return List.of("android","mobile","iphone","ipad","ipod","tablet","kindle","silk/").stream().anyMatch(navegador::contains);
    }

    static boolean permitido(String caminho, boolean post) {
        return post ? caminho.equals("/acao") : Publico.rota(caminho) || PUBLICOS.contains(caminho);
    }
}
