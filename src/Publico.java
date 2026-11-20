import java.time.Instant;
import java.util.*;

final class Publico {
    record Categoria(String rota, String nome, String descricao, List<String> servicos) {}
    static final List<Categoria> CATEGORIAS = List.of(
        new Categoria("consultas", "Consultas", "Atendimento com equipe médica", List.of("Consulta geral","Oftalmologia","Endocrinologia","Urologia","Nutrição")),
        new Categoria("exames", "Exames", "Laboratoriais e de imagem", List.of("Exame de sangue","Exame de vista","Exame de imagem")),
        new Categoria("vacinas", "Vacinas e prevenção", "Cuidados preventivos", List.of("Vacinas e prevenção")),
        new Categoria("procedimentos", "Procedimentos", "Serviços e cuidados específicos", List.of("Procedimentos")),
        new Categoria("outros", "Outros serviços", "Demais atendimentos", List.of("Outros serviços"))
    );
    static Categoria categoria(String caminho) {
        return CATEGORIAS.stream().filter(c -> caminho.equals("/totem/"+c.rota())).findFirst().orElse(null);
    }
    static int servico(String caminho) {
        String prefixo = "/totem/preferencia/";
        if (!caminho.startsWith(prefixo)) return -1;
        String id = caminho.substring(prefixo.length());
        return id.matches("[0-9]{1,6}") ? Integer.parseInt(id) : -1;
    }
    static boolean rota(String caminho) {
        return caminho.equals("/totem") || categoria(caminho)!=null || servico(caminho)>=0;
    }
    static String documento(String titulo,String classe,String corpo) {
        return "<!doctype html><html lang='pt-BR'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>"
            +Telas.e(titulo)+" · ARca</title><link rel='stylesheet' href='/estilo.css'></head><body class='"+classe+"'>"+corpo+"</body></html>";
    }
    static String cartao(String rota,String nome,String descricao,int icone) {
        return "<a class='categoria' href='"+rota+"'><i class='icone cat-"+icone+"' aria-hidden='true'></i><span><strong>"+Telas.e(nome)+"</strong>"
            +(descricao.isEmpty()?"":"<span>"+Telas.e(descricao)+"</span>")+"</span><b aria-hidden='true'>›</b></a>";
    }
    static String totem(String caminho,Properties p,Acesso.Sessao s) {
        StringBuilder b=new StringBuilder("<main class='quiosque'><a class='vela' href='/totem' aria-label='Totem'><img src='/arca.jpg' alt='ARca'></a>");
        Categoria cat=categoria(caminho);
        int item=servico(caminho);
        var ativos = Catalogo.todos(p).stream().filter(Catalogo.Servico::ativo).toList();
        if (!Catalogo.aberto(p) || ativos.isEmpty()) {
            b.append("<h1>Emissão temporariamente suspensa</h1><p>Para orientação, procure a recepção.</p>");
        } else if(item>=0) {
            var escolhido = Catalogo.obter(p,item);
            Fila.exigir(escolhido.ativo(),409,"Serviço suspenso. Volte e escolha outro.");
            String nome=escolhido.nome();
            Categoria origem=CATEGORIAS.stream().filter(c->c.nome().equals(escolhido.categoria())).findFirst().orElseThrow();
            b.append("<a class='voltar' href='/totem/"+origem.rota()+"'>‹ Voltar</a><h1>Atendimento prioritário?</h1><p>"+Telas.e(nome)+"</p>")
                .append(Telas.form(s,"emitir")).append(Telas.hidden("serviço","id:"+item)).append(Telas.grupos("")).append(Telas.btn("Confirmar e emitir senha")).append("</form>");
        } else if(cat!=null) {
            b.append("<a class='voltar' href='/totem'>‹ Voltar</a><h1>"+cat.nome()+"</h1><p>Selecione o serviço que deseja realizar.</p><div class='categorias'>");
            for(var servico:ativos) if(cat.nome().equals(servico.categoria())) b.append(cartao("/totem/preferencia/"+servico.id(),servico.nome(),"",CATEGORIAS.indexOf(cat)));
            b.append("</div>");
        } else {
            b.append("<h1>Olá! Como podemos ajudar?</h1><p>Escolha o serviço para retirar sua senha.</p><div class='categorias'>");
            for(Categoria c:CATEGORIAS) if(ativos.stream().anyMatch(v -> v.categoria().equals(c.nome()))) b.append(cartao("/totem/"+c.rota(),c.nome(),c.descricao(),CATEGORIAS.indexOf(c)));
            b.append("</div>");
            if(!s.aviso.isEmpty())b.append("<p class='aviso' role='status'>"+Telas.e(s.aviso)+"</p>");
            b.append(Telas.form(s,"ajuda")).append("<button class='ajuda'><i aria-hidden='true'>?</i><span><strong>Preciso de ajuda</strong><span>Chame nossa equipe para orientar você.</span></span></button></form>");
        }
        b.append("<a class='privacidade' href='/privacidade'>Conheça nossos Termos de Privacidade</a></main>");
        return documento("Totem de atendimento","publico totem",b.toString());
    }

    record Chamada(Instant hora,String senha,String destino,String fase,String profissional,boolean ativa) {}
    static final Comparator<Chamada> POR_HORA=Comparator.comparing(Chamada::hora).reversed().thenComparing(Chamada::senha);
    static String coluna(Properties p,boolean medico,List<Chamada> anteriores) {
        List<Chamada> ativas=new ArrayList<>();
        PriorityQueue<Chamada> recentes=new PriorityQueue<>(4,POR_HORA.reversed());
        for(int id=1;id<=Fila.numero(p,"total");id++) {
            String faseAtual=Fila.fase(p,id);
            for(String fase:medico?List.of("A"):List.of("R","C")) {
                String hora=Fila.obter(p,id,"hora"+fase);
                if(hora.isEmpty()) continue;
                String destino=medico?Fila.obter(p,id,"sala"):Operadores.destino(p,Fila.obter(p,id,"autor"+fase));
                String senha=medico?Fila.obter(p,id,"med"):Fila.senha(id,"G");
                String profissional=medico?p.getProperty(id+".profissional","Médico "+Fila.obter(p,id,"autorA").replaceFirst("^medico","")):"";
                Chamada c=new Chamada(Instant.parse(hora),senha,destino,fase,profissional,fase.equals(faseAtual));
                if(c.ativa()) ativas.add(c);
                else {recentes.add(c);if(recentes.size()>3)recentes.poll();}
            }
        }
        anteriores.addAll(recentes.stream().sorted(POR_HORA).toList());
        ativas.sort(POR_HORA);
        String titulo=medico?"Médico":"Guichê";
        Chamada c=ativas.isEmpty()?null:ativas.get(0);
        String rotulo=medico?"Chamada médica":c!=null && c.fase().equals("C")?"Chamada da triagem":"Chamada da recepção";
        StringBuilder b=new StringBuilder("<section class='canal "+(medico?"medica":"guiche")+"'><h2>"+titulo+"</h2><p class='rotulo'>"+rotulo+"</p><strong class='numero'>");
        b.append(c==null?"-":Telas.e(c.senha())).append("</strong>");
        if(c==null) b.append("<p class='aguarde'>Aguardando chamada</p>");
        else {
            if(medico)b.append("<p class='profissional'>"+Telas.e(c.profissional())+"</p><p class='rotulo'>Consultório médico</p>");
            else b.append("<p class='rotulo'>Dirija-se "+(c.fase().equals("C")?"à":"ao")+"</p>");
            b.append("<p class='destino'>"+Telas.e(c.destino())+"</p><p class='legenda'>"+(medico?"Após a triagem":c.fase().equals("C")?"Acolhimento clínico":"Atendimento administrativo")+"</p>");
            for(Chamada extra:ativas.subList(1,ativas.size()))
                b.append("<p class='simultanea'>"+Telas.e(extra.senha())+" · "+Telas.e(extra.destino())+"</p>");
        }
        return b+"</section>";
    }
    static String historico(String titulo,List<Chamada> chamadas) {
        String texto=chamadas.isEmpty()?"-":String.join("　",chamadas.stream().map(c->Telas.e(c.senha())+" · "+Telas.e(c.destino())).toList());
        return "<div><h3>"+titulo+"</h3><p>"+texto+"</p></div>";
    }
    static String painel(Properties p) {
        List<Chamada> guiche=new ArrayList<>(),medica=new ArrayList<>();
        String corpo="<header><a href='/'>ARca</a><h1>Painel de chamadas</h1></header><main><div class='canais'>"+coluna(p,false,guiche)+coluna(p,true,medica)
            +"</div><footer><h2>Últimas chamadas</h2>"+historico("Guichê",guiche)+historico("Médico",medica)+"</footer></main>";
        return documento("Painel de chamadas","publico painel",corpo);
    }
}
