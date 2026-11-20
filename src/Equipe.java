import java.util.*;

final class Equipe {
    static final List<String> INICIAIS=List.of("medico01","medico02");
    static List<String> usuarios(Properties p){
        return java.util.stream.Stream.concat(INICIAIS.stream(),p.stringPropertyNames().stream()
            .filter(k->k.startsWith("equipe.nome.")).map(k->k.substring("equipe.nome.".length())))
            .distinct().sorted().toList();
    }
    static String nome(Properties p,String u){return p.getProperty("equipe.nome."+u,"Médico "+u.substring(6));}
    static String sala(Properties p,String u){return p.getProperty("equipe.sala."+u,Fila.SALAS.get(u));}
    static boolean ativo(Properties p,String u){return !"não".equals(p.getProperty("equipe.ativo."+u));}
    static String especialidade(Properties p,String u){return p.getProperty("equipe.especialidade."+u,"Clínica geral");}
    static String situacao(Properties p,String u){
        if(!ativo(p,u))return "Inativo";
        if(Fila.pausa(p,u))return "Em pausa";
        return Fila.atual(p,"A",u)>0?"Em consulta":"Disponível";
    }
    static String descricao(Properties p,String u){return nome(p,u)+" · "+especialidade(p,u)+" · "+sala(p,u);}
    static boolean pendente(Properties p,String sala){
        for(String f:List.of("M","A","XA"))if(!Fila.lista(p,f,sala).isEmpty())return true;
        return false;
    }
    static String salvar(Properties p,Map<String,String> f,boolean novo,String hash){
        String u=Fila.campo(f,"login",30,true);
        Fila.exigir(u.matches("medico[a-z0-9_]{1,24}"),422,"Use um login iniciado por medico e complete com letras minúsculas, números ou sublinhado.");
        boolean existe=usuarios(p).contains(u);
        Fila.exigir(novo!=existe,409,novo?"Esse login já está cadastrado.":"Profissional não encontrado.");
        String rev=p.getProperty("equipe.rev."+u,"0");
        if(!novo)Fila.exigir(rev.equals(f.get("versao")),409,"O cadastro foi atualizado. Reabra a equipe.");
        String nome=Fila.campo(f,"nome",80,true),esp=Fila.campo(f,"especialidade",70,true);
        String numero=Fila.campo(f,"sala",3,true);
        Fila.exigir(numero.matches("[0-9]{1,3}") && Integer.parseInt(numero)>0,422,"Informe um número de sala entre 1 e 999.");
        String sala="Sala "+String.format(Locale.ROOT,"%02d",Integer.parseInt(numero));
        for(String outro:usuarios(p))if(!outro.equals(u))Fila.exigir(!sala.equals(sala(p,outro)),409,"Essa sala já pertence a outro profissional.");
        String status=Fila.opcao(f,"situação",List.of("Disponível","Em pausa","Inativo"));
        if(existe){
            String anterior=sala(p,u);
            if(!anterior.equals(sala)||status.equals("Inativo"))
                Fila.exigir(!pendente(p,anterior),409,"Há pacientes vinculados à sala. Finalize os atendimentos antes desta alteração.");
            if(!status.equals("Disponível"))Fila.exigir(Fila.atual(p,"A",u)==0,409,"O consultório está atendendo.");
        }
        if(novo)p.setProperty("hash."+u,hash);
        p.setProperty("equipe.nome."+u,nome);p.setProperty("equipe.especialidade."+u,esp);
        p.setProperty("equipe.sala."+u,sala);p.setProperty("equipe.ativo."+u,status.equals("Inativo")?"não":"sim");
        p.setProperty("pausa."+u,status.equals("Em pausa")?"sim":"não");Fila.proximo(p,"equipe.rev."+u);
        return novo?"Profissional cadastrado. O login já pode ser usado no consultório.":"Cadastro atualizado.";
    }
    static String seletor(Properties p){
        StringBuilder b=new StringBuilder("<label>Médico responsável e consultório<select required name='medico'><option value=''>Escolha o profissional</option>");
        for(String u:usuarios(p))if(ativo(p,u)&&!Fila.pausa(p,u))b.append("<option value='"+Telas.e(u)+"'>"+Telas.e(descricao(p,u))+"</option>");
        return b+"</select></label>";
    }
    static String campos(Properties p,String u){
        boolean novo=u==null;
        String b=novo?Telas.entrada("login","Login do consultório (ex.: medico03)","text",30,true,"")+Telas.entrada("senha","Senha inicial (12 a 128 caracteres)","password",128,true,""):
            Telas.hidden("login",u)+Telas.hidden("versao",p.getProperty("equipe.rev."+u,"0"));
        return b+Telas.entrada("nome","Nome do profissional","text",80,true,novo?"":nome(p,u))+Telas.entrada("especialidade","Especialidade","text",70,true,novo?"":especialidade(p,u))
            +Telas.entrada("sala","Número da sala","text",3,true,novo?"":sala(p,u).substring(5))
            +Telas.select("situação","Disponibilidade",List.of("Disponível","Em pausa","Inativo"),novo||situacao(p,u).equals("Em consulta")?"Disponível":situacao(p,u));
    }
    static String tela(Properties p,Acesso.Sessao s){
        StringBuilder b=new StringBuilder("<small>Recepção · Equipe</small><h1>Gerenciamento de médicos</h1>");
        if(!s.aviso.isBlank())b.append("<p class='aviso' role='status'>"+Telas.e(s.aviso)+"</p>");
        b.append("<section><details><summary>Adicionar médico</summary>"+Telas.form(s,"novoMedico")+"<div class='grid'>"+campos(p,null)+"</div>"+Telas.btn("Cadastrar médico")+"</form></details></section><section><h2>Profissionais cadastrados</h2>");
        for(String u:usuarios(p)){
            b.append("<details><summary>"+Telas.e(descricao(p,u))+" · "+situacao(p,u)+"</summary><p>Login do consultório · "+Telas.e(u)+"</p>")
                .append(Telas.form(s,"editarMedico")).append("<div class='grid'>"+campos(p,u)+"</div>"+Telas.btn("Salvar alterações")+"</form></details>");
        }
        return b+"</section>";
    }
}
