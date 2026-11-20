import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class Telas {
    static final Map<String,String> ETAPAS=Map.of("G","Fila do guichê","R","No guichê","T","Aguarda triagem","C","Em triagem","M","Fila médica","A","Em consulta","F","Concluído","XR","Ausente no guichê","XC","Ausente na triagem","XA","Ausente no consultório");
    static String e(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("'","&#39;").replace("\"","&quot;");}
    static String espera(Properties p, String u){return switch(Operadores.posto(p,u)){case "R"->"G";case "C"->"T";default->"M";};}

    private static class Pagina {
        private final String titulo;
        private final String corpo;

        Pagina(String titulo, String corpo) {
            this.titulo = titulo;
            this.corpo = corpo;
        }

        String metadados() { return ""; }
        String classe() { return ""; }
        String marca() { return "<img src='/arca.jpg' alt=''>ARca"; }

        final String renderizar() {
            return "<!doctype html><html lang='pt-BR'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + metadados() + "<link rel='stylesheet' href='/estilo.css'><title>"
                + e(titulo) + " · ARca</title></head><body class='" + classe() + "'>"
                + "<header><a class='marca' href='" + (classe().equals("recibo") || titulo.equals("Privacidade") ? "/totem" : "/") + "'>" + marca()
                + "</a><span>Atendimento hospitalar</span></header><main>"
                + corpo + "</main></body></html>";
        }
    }

    private static final class Recibo extends Pagina {
        private static final String DESTINO = "/totem";
        private static final int SEGUNDOS = 5;

        Recibo(int numero) {
            super("Sua senha", "<section>"
                + (numero == 0 ? "<h1>Nenhuma senha emitida nesta sessão</h1>"
                    : "<small>Senha de recepção</small><h1 class='ticket'>"
                        + Fila.senha(numero, "G") + "</h1><p>Aguarde a chamada para o guichê no painel.</p>")
                + "<a class='retirar-senha' href='" + DESTINO + "'>Retirar outra senha</a>"
                + "<p class='retorno'>O totem voltará à escolha de serviços em "
                + SEGUNDOS + " segundos.</p></section>");
        }

        @Override String classe() { return "recibo"; }
        @Override String marca() { return "<img src='/arca.jpg' alt='ARca'>"; }
        @Override String metadados() {
            return "<meta http-equiv='refresh' content='" + SEGUNDOS + ";url=" + DESTINO + "'>";
        }
    }

    static String layout(String titulo, String corpo) {
        return new Pagina(titulo, corpo).renderizar();
    }
    static String hidden(String k,String v){return "<input type='hidden' name='"+k+"' value='"+e(v)+"'>";}
    static String form(Acesso.Sessao s,String acao){return "<form method='post' action='/acao'>"+hidden("csrf",s.formularioAtual)+(acao.isEmpty()?"":hidden("acao",acao));}
    static String btn(String nome){return "<button>"+nome+"</button>";}
    static String link(String path,String title,String desc){return "<a class='tile' href='"+path+"'><strong>"+title+"</strong><span>"+desc+"</span><b aria-hidden='true'>↗</b></a>";}
    static String entrada(String k,String titulo,String tipo,int tam,boolean req,String v){
        return "<label>"+titulo+"<input name='"+k+"' type='"+tipo+"' maxlength='"+tam+"' "+(req?"required ":"")+"value='"+e(v)+"'></label>";
    }
    static String select(String k,String title,List<String> itens,String selected){
        StringBuilder b=new StringBuilder("<label>"+title+"<select required name='"+k+"'>");
        if(selected.isEmpty())b.append("<option value=''>Selecione</option>");
        for(String v:itens)b.append("<option "+(v.equals(selected)?"selected":"")+">"+e(v)+"</option>");
        return b+"</select></label>";
    }
    static String grupos(String atual){
        StringBuilder b=new StringBuilder("<fieldset><legend>Preferências de atendimento</legend><div class='checks'>");
        for(String g:Fila.GRUPOS.subList(1,Fila.GRUPOS.size())) b.append("<label><input type='checkbox' name='grupo' value='"+e(g)+"' "+(atual.contains(g)?"checked":"")+">"+e(g)+"</label>");
        return b+"</div><small>Sem preferência? Deixe as opções em branco.</small></fieldset>";
    }
    static String area(String k,String titulo,String valor,int n){return "<label>"+titulo+"<textarea name='"+k+"' maxlength='"+n+"'>"+e(valor)+"</textarea></label>";}
    static String pagina(String url,Properties p,Acesso.Sessao s){
        s.abrirPagina();
        if(Publico.rota(url))return Publico.totem(url,p,s);
        String titulo,body;
        switch(url){
            case "/recibo" -> { return new Recibo(s.recibo).renderizar(); }
            case "/privacidade"->{titulo="Privacidade";body="<h1>Privacidade no atendimento</h1><section><p>O painel mostra a senha e o destino. A recepção registra identificação e pagamento. A equipe clínica acessa os dados necessários à triagem e à consulta.</p><p>Os registros ficam criptografados no computador que hospeda o ARca. Para assistência, procure a recepção.</p><a href='/totem'>Voltar ao totem</a></section>";}
            case "/login"->{titulo="Acesso da equipe";body="<section class='estreito'><small>Área restrita</small><h1>Acesso da equipe</h1>"+form(s,"entrar")+entrada("usuário","Usuário","text",40,true,"")+entrada("senha","Senha","password",128,true,"")+btn("Entrar")+"</form></section>";}
            case "/posto","/historico","/console","/equipe"->{titulo=url.equals("/console")?"Console de serviços":url.equals("/posto")?ETAPAS.get(Operadores.posto(p,s.usuario)):url.equals("/equipe")?"Equipe médica":"Histórico";body="<nav class='posto-nav'><a href='/posto'>"+(Operadores.recepcao(p,s.usuario)?"Ficha de atendimento":"Meu posto")+"</a>"+(Operadores.recepcao(p,s.usuario)?((s.usuario.equals("funcionario123") ? "<a href='/equipe'>Gerenciar médicos</a>" : "") + "<a href='/console'>Console de serviços</a>"):"")+"<a href='/historico'>Histórico</a>"+form(s,"sair")+"<button class='quiet'>Sair</button></form></nav>"+(url.equals("/posto")?posto(p,s)+comunicacao()+senha(s):url.equals("/equipe")?Equipe.tela(p,s):url.equals("/console")?Catalogo.tela(p,s)+Operadores.tela(p,s):historico(p,s));}
            default->{titulo="Atendimento";body="<div class='hero'><div><small>ARca · Central de atendimento</small><h1>Central de atendimento</h1><p>Selecione uma opção.</p></div><img src='/arca.jpg' alt='Veleiro do ARca'></div><div class='tiles'>"+link("/totem","Retirar senha","Escolher serviço e preferência")+link("/painel","Painel de chamadas","Consultar senha e destino")+link("/posto","Acesso da equipe","Recepção, triagem e consultórios")+"</div>";}
        }
        return layout(titulo,body);
    }
    static String posto(Properties p,Acesso.Sessao s){
        String u=s.usuario,posto=Operadores.posto(p,u),espera=espera(p,u),sala=Equipe.sala(p,u);
        int n=Fila.atual(p,posto,u);List<Integer> fila=Fila.lista(p,espera,sala);
        String titulo=posto.equals("R")?"Recepção":posto.equals("C")?"Triagem clínica":"Atendimento médico";
        StringBuilder b=new StringBuilder("<small>"+u+" · "+(sala==null?"Equipe de atendimento":e(Equipe.descricao(p,u)))+"</small><h1>"+titulo+"</h1>");
        if(!s.aviso.isEmpty())b.append("<p class='aviso' role='status'>"+e(s.aviso)+"</p>");
        if(posto.equals("R") && p.containsKey("ajuda")) b.append("<section><h2>Ajuda solicitada no totem</h2><p>"+hora(p.getProperty("ajuda"))+"</p>"+form(s,"ajudei")+hidden("pedido",p.getProperty("ajuda"))+btn("Marcar como atendido")+"</form></section>");
        b.append("<div class='cols'><section>");
        if(n==0){
            b.append("<small>Posto atual</small><h2>"+(Fila.pausa(p,u)?"Consultório em pausa":"Nenhum atendimento aberto")+"</h2>");
            if(!fila.isEmpty() && !Fila.pausa(p,u))b.append(form(s,"chamar")+btn("Chamar próxima senha")+"</form>");
            else b.append("<p><a href='/posto'>Atualizar fila</a></p>");
            if (posto.equals("R") && fila.isEmpty() && Catalogo.aberto(p)) {
                var ativos = Catalogo.todos(p).stream().filter(Catalogo.Servico::ativo).toList();
                var simples = ativos.stream().filter(i -> Catalogo.fluxo(p,i.id()).equals(Catalogo.FLUXOS.get(1))).toList();
                if (!simples.isEmpty()) {
                    b.append("<h2>Atendimento administrativo</h2>").append(form(s,"direto"))
                     .append("<label>Serviço<select name='serviço' required>");
                    for (var item : simples) b.append("<option value='id:").append(item.id()).append("'>").append(e(item.nome())).append("</option>");
                    b.append("</select></label>").append(grupos("")).append(btn("Concluir no guichê")).append("</form>");
                }
                if (ativos.size() > simples.size()) b.append("<h2>Ficha de atendimento</h2><p>Cadastre o paciente que chegou diretamente ao guichê.</p>"+form(s,"direto")+recepcao(p,0)+"</form>");
            }
            if(sala!=null)b.append(form(s,"pausa")+hidden("pausar",Fila.pausa(p,u)?"não":"sim")+btn(Fila.pausa(p,u)?"Retomar disponibilidade":"Pausar consultório")+"</form>");
        }else{
            String g=Fila.senha(n,"G"),med=Fila.obter(p,n,"med");
            b.append("<small>"+(posto.equals("R")?"Ficha de atendimento":"Atendimento atual")+"</small><h2>"+(med.isEmpty()?g:med)+"</h2><p>"+e(Fila.obter(p,n,"servico"))+"</p>");
            if(!posto.equals("R"))b.append("<h3>"+e(Fila.obter(p,n,"nome"))+"</h3><p>Nascimento · "+e(Fila.obter(p,n,"nascimento"))+"<br>Preferência · "+e(Fila.obter(p,n,"grupo"))+"</p>");
            b.append(form(s,posto.equals("R")?(Fila.simples(p,n)?"concluirGuiche":"receber"):posto.equals("C")?"triar":"")+hidden("id",""+n)+hidden("revisao",Fila.obter(p,n,"revisao")));
            if(posto.equals("R") && Fila.simples(p,n)) b.append(btn("Concluir atendimento no guichê"));
            else if(posto.equals("R"))b.append(recepcao(p,n));
            else if(posto.equals("C"))b.append(triagem(p,n));
            else b.append(medico(p,n));
            b.append("</form><details><summary>Paciente não compareceu</summary><p>A senha poderá retornar quando o paciente se apresentar.</p>"+form(s,"ausente")+hidden("id",""+n)+hidden("revisao",Fila.obter(p,n,"revisao"))+btn("Confirmar ausência")+"</form></details>");
        }
        b.append("</section><aside><small>Ordem de chamada</small><h2>Aguardando <em>"+fila.size()+"</em></h2>");
        if(!fila.isEmpty()){
            long minutos=fila.stream().mapToLong(id->Duration.between(Instant.parse(Fila.obter(p,id,"hora"+espera)),Instant.now()).toMinutes()).max().orElse(0);
            b.append("<p>Maior espera atual · "+Math.max(0,minutos)+" min</p>");
            long fora = fila.stream().filter(id -> Sla.vencido(p,id,espera,Instant.now())).count();
            b.append("<p>SLA ultrapassado · "+fora+" de "+fila.size()+" em espera</p>");
        }
        if(fila.isEmpty())b.append("<p>Nenhuma senha na fila deste posto.</p>");
        for(int id:fila.stream().limit(15).toList()){
            long esperaMin=Sla.minutos(p,id,espera,Instant.now());
            int limite=Sla.limite(p,id,espera);
            String alerta=esperaMin>=limite?" | SLA vencido":"";
            b.append("<div class='linha'><strong>"+(sala==null?Fila.senha(id,"G"):Fila.obter(p,id,"med"))+"</strong><span>"+e(sala==null?Fila.obter(p,id,"grupo"):Fila.obter(p,id,"nivel"))+" | "+esperaMin+"/"+limite+" min"+alerta+"</span></div>");
        }
        if(posto.equals("R")||posto.equals("C")){b.append("<h3>Consultórios</h3>");for(String doc:Equipe.usuarios(p))
            b.append("<p>"+e(Equipe.descricao(p,doc))+" · "+Equipe.situacao(p,doc)+"</p>");}
        var ausentes=Fila.lista(p,"X"+posto,sala);
        if(!ausentes.isEmpty()){
            b.append("<h3>Pacientes ausentes</h3>");
            for(int id:ausentes)if(u.equals(Fila.obter(p,id,"autorX"+posto)))
                b.append(form(s,"retornar")+hidden("id",""+id)+btn("Retornar "+(sala==null?Fila.senha(id,"G"):Fila.obter(p,id,"med"))+" à fila")+"</form>");
        }
        b.append("<details><summary>Como a fila escolhe a próxima senha</summary><p>Na recepção e na triagem, a preferência recebe uma pontuação inicial. Cada minuto de espera aumenta essa pontuação, evitando espera indefinida sob chegada contínua de senhas preferenciais.</p><p>Na consulta, P1 e P2 permanecem protegidas. P3, P5 e P8 recebem envelhecimento progressivo. O SLA é monitorado, mas não garante atendimento no prazo sem capacidade disponível.</p></details>");
        if(posto.equals("R")||posto.equals("C")) b.append(revisarPrioridade(p,s,posto));
        return b+"</aside></div>";
    }
    static String senha(Acesso.Sessao s) {
        return "<section><details><summary>Alterar minha senha</summary>" + form(s,"senha")
            + entrada("atual","Senha atual","password",128,true,"")
            + entrada("nova","Nova senha","password",128,true,"") + btn("Alterar e entrar novamente") + "</form></details></section>";
    }
    static String comunicacao() {
        return """
            <section><h2>Comunicação entre postos</h2>
            <p id="estado-p2p" role="status">Aguardando outro posto na rede.</p>
            <div id="avisos-p2p" aria-live="polite"></div>
            <label>Posto de destino<select id="destino-p2p"></select></label>
            <label>Aviso<select id="mensagem-p2p"><option>Sala disponível</option>
            <option>Favor aguardar</option><option>Paciente encaminhado</option>
            <option>Solicito apoio da recepção</option></select></label>
            <button id="enviar-p2p" disabled>Enviar aviso</button></section>
            <script src="/postos.js" defer></script>
            """;
    }

    static String revisarPrioridade(Properties p,Acesso.Sessao s,String posto){
        boolean clinica=posto.equals("C");
        String fase=clinica?"M":"G";
        StringBuilder b=new StringBuilder("<details><summary>Revisar prioridade de senha em espera</summary>");
        List<Integer> ids=Fila.lista(p,fase,null);
        if(ids.isEmpty())b.append("<p>Nenhuma senha aguardando nesta etapa.</p>");
        for(int id:ids){
            String codigo=clinica?Fila.obter(p,id,"med"):Fila.senha(id,"G");
            String grupo=Fila.obter(p,id,"grupo");
            b.append("<details><summary>"+codigo+" · "+(clinica?e(Fila.obter(p,id,"nivel"))+" · "+e(Fila.obter(p,id,"sala")):e(grupo))+"</summary>");
            b.append(form(s,"reclassificar")+hidden("id",""+id)+hidden("revisao",Fila.obter(p,id,"revisao")));
            b.append(clinica?select("nível","Novo nível clínico",Fila.NIVEIS,Fila.obter(p,id,"nivel")):grupos(grupo));
            b.append(entrada("motivo","Motivo da revisão","text",160,true,"")+btn("Atualizar prioridade")+"</form></details>");
        }
        return b+"</details>";
    }
    static String recepcao(Properties p,int n){
        return "<h3>Identificação do paciente</h3>"+entrada("nome","Nome completo","text",100,true,"")+"<div class='grid'>"+entrada("nascimento","Nascimento","date",10,true,"")+entrada("CPF","CPF (opcional)","text",14,false,"")+entrada("telefone","Telefone com DDD","tel",18,false,"")+entrada("endereço","Endereço (se necessário)","text",150,false,"")+"</div><h3>Informações relatadas pelo paciente</h3>"+area("alergias","Alergias informadas","",300)+area("observação","Observações para a triagem","",300)+"<h3>Serviço e pagamento</h3>"+Catalogo.seletor(p,n)+grupos(Fila.obter(p,n,"grupo"))+entrada("doação","Data do comprovante (doador de sangue)","date",10,false,"")+Pagamento.campos(p)+btn("Salvar e encaminhar à triagem");
    }
    static String triagem(Properties p,int n){
        return area("alergias","Alergias",Fila.obter(p,n,"alergias"),300)+"<div class='grid'>"+select("diabetes","Diabetes",Fila.SIM,"Não informado")+select("hipertensão","Hipertensão",Fila.SIM,"Não informado")+entrada("peso","Peso (kg)","text",8,false,"")+entrada("altura","Altura (cm)","text",8,false,"")+"</div>"+area("observação","Observações da triagem",Fila.obter(p,n,"observação"),300)+select("nível","Prioridade clínica · escala demonstrativa",Fila.NIVEIS,"")+Equipe.seletor(p)+btn("Gerar senha médica");
    }
    static String medico(Properties p,int n){
        StringBuilder b=new StringBuilder("<dl>");
        for(String k:List.of("nivel","alergias","diabetes","hipertensão","peso","altura","observação")){
            String val=Fila.obter(p,n,k);
            b.append("<dt>"+(k.equals("nivel")?"Nível":e(k))+"</dt><dd>"+(val.isEmpty()?"Não informado":e(val))+"</dd>");
        }
        return b+"</dl>"+area("evolução","Evolução da consulta",Fila.obter(p,n,"evolução"),1000)+"<div class='acoes'><button name='acao' value='anotar'>Salvar anotação</button><button name='acao' value='concluir'>Concluir</button><button name='acao' value='seguinte'>Concluir e chamar próximo</button></div>";
    }
    static String hora(String instant){
        return instant.isEmpty()?"-":DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(instant));
    }
    static String historico(Properties p,Acesso.Sessao s){
        StringBuilder b=new StringBuilder("<small>Registros operacionais</small><h1>Histórico do posto</h1><section><table><tr><th>Senha</th><th>Etapa atual</th><th>Chamada do posto</th><th>Saída do posto</th></tr>");
        String etapa=Operadores.posto(p,s.usuario),saida=switch(etapa){case "R"->"T";case "C"->"M";default->"F";};int linhas=0;
        for(int id=Fila.numero(p,"total");id>0 && linhas<100;id--){
            if(!s.usuario.equals(Fila.obter(p,id,"autor"+etapa)))continue;
            b.append("<tr><td>"+(etapa.equals("A")?Fila.obter(p,id,"med"):Fila.senha(id,"G"))+"</td><td>"+ETAPAS.get(Fila.fase(p,id))+"</td><td>"+hora(Fila.obter(p,id,"hora"+etapa))+"</td><td>"+hora(Fila.obter(p,id,"hora"+(etapa.equals("R") && Fila.simples(p,id) ? "F" : saida)))+"</td></tr>");linhas++;
        }
        return b+"</table>"+(linhas==0?"<p>Os registros aparecerão após a primeira chamada.</p>":"")+"</section>";
    }
}
