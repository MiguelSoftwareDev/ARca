import java.time.Instant;
import java.util.*;

final class Catalogo {
    record Servico(int id, String nome, String categoria, boolean ativo) {}
    static final List<String> CATEGORIAS = Publico.CATEGORIAS.stream().map(Publico.Categoria::nome).toList();

    static int tamanho(Properties p) {
        return Integer.parseInt(p.getProperty("catalogo.total", String.valueOf(Fila.SERVICOS.size())));
    }

    static Servico obter(Properties p, int id) {
        Fila.exigir(id >= 0 && id < tamanho(p), 404, "Serviço não encontrado.");
        String chave = "catalogo." + id + ".";
        String original = id < Fila.SERVICOS.size() ? Fila.SERVICOS.get(id) : "";
        String nome = p.getProperty(chave + "nome", original);
        String categoria = p.getProperty(chave + "categoria");
        if (categoria == null) categoria = Publico.CATEGORIAS.stream()
            .filter(c -> c.servicos().contains(original)).findFirst().orElseThrow().nome();
        return new Servico(id, nome, categoria, !p.getProperty(chave + "estado", "Ativo").equals("Suspenso"));
    }

    static List<Servico> todos(Properties p) {
        return java.util.stream.IntStream.range(0, tamanho(p)).mapToObj(i -> obter(p, i)).toList();
    }

    static final List<String> FLUXOS = List.of("Triagem e consulta","Concluir no guichê");
    static String fluxo(Properties p, int id) { return p.getProperty("catalogo."+id+".fluxo", FLUXOS.get(0)); }

    static boolean aberto(Properties p) { return !p.getProperty("catalogo.emissao", "Aberta").equals("Suspensa"); }

    static void atribuir(Properties p, int senha, Map<String,String> f, boolean nova) {
        String escolha = f.getOrDefault("serviço", "");
        if (!nova && escolha.equals("manter") && !Fila.obter(p, senha, "servico").isBlank()) return;
        Fila.exigir(!nova || aberto(p), 409, "Emissão suspensa. Consulte a recepção.");
        Servico item = todos(p).stream().filter(s -> escolha.equals("id:" + s.id()))
            .findFirst().orElseThrow(() -> new Fila.Aviso(422, "Selecione um serviço válido."));
        Fila.exigir(item.ativo(), 409, "Serviço suspenso. Escolha outro serviço.");
        Fila.por(p, senha, "fluxo", fluxo(p,item.id()));
        Fila.por(p, senha, "servicoId", String.valueOf(item.id()));
        Fila.por(p, senha, "servico", item.nome());
    }

    static String seletor(Properties p, int senha) {
        StringBuilder b = new StringBuilder("<label>Confirmar serviço<select required name='serviço'>");
        if (senha > 0) b.append("<option value='manter'>").append(Telas.e(Fila.obter(p, senha, "servico"))).append(" (solicitado)</option>");
        else b.append("<option value=''>Selecione</option>");
        for (Servico item : todos(p)) if (item.ativo() && (senha > 0 || fluxo(p,item.id()).equals(FLUXOS.get(0))))
            b.append("<option value='id:").append(item.id()).append("'>").append(Telas.e(item.nome())).append("</option>");
        return b.append("</select></label>").toString();
    }

    static String alterar(Properties p, String usuario, Map<String,String> f) {
        Fila.exigir(p.getProperty("catalogo.rev","0").equals(f.get("versao")),409,"O console foi atualizado. Reabra antes de salvar.");
        String evento;
        if ("emissao".equals(f.get("operacao"))) {
            String estado = Fila.opcao(f, "estado", List.of("Aberta","Suspensa"));
            p.setProperty("catalogo.emissao", estado);
            evento = "Emissão geral: " + estado;
        } else if ("pagamento".equals(f.get("operacao"))) evento = Pagamento.configurar(p,f);
        else evento = salvarServico(p, f);
        int rev = Fila.proximo(p, "catalogo.rev");
        p.setProperty("catalogo.log." + rev, Instant.now() + " | " + usuario + " | " + evento);
        return "Alteração salva.";
    }

    private static String salvarServico(Properties p, Map<String,String> f) {
        String nome = Fila.campo(f, "nome", 70, true);
        String fluxo = Fila.opcao(f,"fluxo",FLUXOS);
        String cat = Fila.opcao(f, "categoria", CATEGORIAS);
        String estado = Fila.opcao(f, "estado", List.of("Ativo","Suspenso"));
        boolean novo = "novo".equals(f.get("item"));
        String alvo = f.getOrDefault("item","");
        Fila.exigir(novo || alvo.matches("[0-9]{1,6}"), 422, "Serviço inválido.");
        int id = novo ? tamanho(p) : Integer.parseInt(alvo);
        String anterior = novo ? "Novo serviço" : obter(p, id).nome();
        Fila.exigir(todos(p).stream().noneMatch(s -> s.id() != id && s.nome().equalsIgnoreCase(nome)),409,"Nome de serviço já cadastrado.");
        if (novo) p.setProperty("catalogo.total", String.valueOf(id+1));
        String chave = "catalogo." + id + ".";
        p.setProperty(chave+"fluxo", fluxo);
        p.setProperty(chave+"nome", nome);
        p.setProperty(chave+"categoria", cat);
        p.setProperty(chave+"estado", estado);
        return anterior + " / " + nome + " / " + cat + " / " + estado + " / " + fluxo;
    }

    static String formulario(Properties p, Acesso.Sessao s) {
        return Telas.form(s,"catalogo") + Telas.hidden("versao",p.getProperty("catalogo.rev","0"));
    }

    static String editor(Properties p, Acesso.Sessao s, Servico item) {
        boolean novo = item == null;
        String estado = novo || item.ativo() ? "Ativo" : "Suspenso";
        String titulo = novo ? "Adicionar serviço" : Telas.e(item.nome()) + " · " + estado;
        return "<details><summary>" + titulo + "</summary>" + formulario(p,s)
            + Telas.hidden("item", novo ? "novo" : String.valueOf(item.id()))
            + Telas.entrada("nome","Nome do serviço","text",70,true,novo ? "" : item.nome())
            + Telas.select("categoria","Categoria",CATEGORIAS,novo ? CATEGORIAS.get(0) : item.categoria())
            + Telas.select("fluxo","Destino após a recepção",FLUXOS,novo ? FLUXOS.get(0) : fluxo(p,item.id()))
            + Telas.select("estado","Situação",List.of("Ativo","Suspenso"),estado)
            + Telas.btn(novo ? "Adicionar" : "Salvar serviço") + "</form></details>";
    }

    static String tela(Properties p, Acesso.Sessao s) {
        StringBuilder b = new StringBuilder("<h1>Console de serviços</h1>");
        if (!s.aviso.isBlank()) b.append("<p role='status'>").append(Telas.e(s.aviso)).append("</p>");
        b.append("<section><h2>Emissão de senhas</h2><p>A suspensão bloqueia novas senhas no totem e no guichê. As senhas emitidas continuam na fila.</p>")
            .append(formulario(p,s)).append(Telas.hidden("operacao","emissao"))
            .append(Telas.select("estado","Emissão",List.of("Aberta","Suspensa"),aberto(p) ? "Aberta" : "Suspensa"))
            .append(Telas.btn("Salvar emissão")).append("</form></section><section><h2>Serviços</h2>").append(editor(p,s,null));
        for (Servico item : todos(p)) b.append(editor(p,s,item));
        b.append("</section>").append(Pagamento.editor(p,s)).append("<section><h2>Alterações recentes</h2>");
        int rev = Fila.numero(p,"catalogo.rev");
        if (rev == 0) b.append("<p>Nenhuma alteração registrada.</p>");
        for (int i = rev; i > Math.max(0,rev-20); i--)
            b.append("<p>").append(Telas.e(p.getProperty("catalogo.log."+i))).append("</p>");
        return b.append("</section>").toString();
    }
}
