import A3SistemaDeFila.Server.config;
import java.io.IOException;
import java.util.Map;

final class RedeJava {
    static config iniciar() {
        String nome = System.getProperty("arca.posto", "");
        if (nome.isBlank()) return null;
        config rede = new config(nome);
        try {
            rede.iniciar();
            return rede;
        } catch (IOException e) {
            rede.close();
            System.err.println("Rede Java indisponível. Confira as portas 45454/UDP e 45455/TCP.");
            return null;
        }
    }

    static String painel(config rede, Acesso.Sessao sessao) {
        var bloco = new StringBuilder("<section><h2>Postos Java</h2>");
        for (String aviso : rede.avisos()) bloco.append("<p>").append(Telas.e(aviso)).append("</p>");
        var destinos = rede.destinos();
        if (!destinos.isEmpty()) bloco.append(Telas.form(sessao, "recado"))
            .append(Telas.select("destino", "Posto de destino", destinos, ""))
            .append(Telas.select("mensagem", "Aviso", config.RECADOS, ""))
            .append(Telas.btn("Enviar aviso")).append("</form>");
        return bloco.append("</section>").toString();
    }

    static String enviar(config rede, Map<String,String> form) {
        Fila.exigir(rede != null, 503, "Rede Java indisponível.");
        String destino = Fila.opcao(form, "destino", rede.destinos());
        try {
            rede.enviar(destino, Fila.opcao(form, "mensagem", config.RECADOS));
            return "Aviso confirmado por " + destino + ".";
        } catch (IOException e) {
            throw new Fila.Aviso(503, "Entrega sem confirmação. Confira o posto de destino.");
        }
    }
}
