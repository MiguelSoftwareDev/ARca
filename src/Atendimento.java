import java.time.Instant;
import java.util.*;

final class Atendimento {
    static String executar(Properties p, String u, String a, Map<String,String> f) {
        Fila.exigir(Equipe.ativo(p,u),403,"Conta inativa. Entre com outro usuário.");
        String posto = Operadores.posto(p,u);
        String espera = Telas.espera(p,u);
        boolean medico = Equipe.sala(p,u) != null;
        if (a.equals("chamar")) return Fila.chamar(p,u,espera,posto);
        if (a.equals("reclassificar")) return revisar(p,u,posto,f);
        if (a.equals("direto") && posto.equals("R")) return direto(p,u,f);
        if (a.equals("ajudei") && posto.equals("R")) return ajuda(p,f);
        if (a.equals("pausa") && medico) return pausa(p,u,posto,f);
        if (a.equals("retornar")) return retornar(p,u,posto,espera,f);
        return atualizar(p,u,a,posto,medico,f);
    }

    private static String revisar(Properties p,String u,String posto,Map<String,String> f) {
        boolean clinica=posto.equals("C");
        Fila.exigir(clinica || posto.equals("R"),403,"Revisão restrita ao posto responsável.");
        String alvo=Fila.campo(f,"id",9,true);
        Fila.exigir(alvo.matches("[1-9][0-9]{0,8}"),422,"Senha inválida.");
        int idFila=Integer.parseInt(alvo);
        Fila.exigir(Fila.fase(p,idFila).equals(clinica?"M":"G") && Fila.obter(p,idFila,"revisao").equals(f.get("revisao")),409,"A senha já foi chamada ou atualizada. Reabra o posto.");
        String campo=clinica?"nivel":"grupo";
        String novo=clinica?Fila.opcao(f,"nível",Fila.NIVEIS):Fila.preferencia(f);
        String motivo=Fila.campo(f,"motivo",160,true);
        String anterior=Fila.obter(p,idFila,campo);
        Fila.exigir(!anterior.equals(novo),422,"Escolha uma prioridade diferente da atual.");
        int versao=Fila.proximo(p,idFila+".revisao");
        Fila.por(p,idFila,"prioridade."+versao,Instant.now()+" | "+u+" | "+anterior+" → "+novo+" | "+motivo);
        Fila.por(p,idFila,campo,novo);
        return "Prioridade atualizada. A ordem da fila foi recalculada.";
    }

    private static String direto(Properties p,String u,Map<String,String> f) {
        Fila.exigir(Fila.atual(p,"R",u)==0 && Fila.lista(p,"G",null).isEmpty(),409,"Há uma senha na recepção. Chame a próxima para preservar a ordem da fila.");
        int nova=Fila.emitir(p,f);Fila.etapa(p,nova,"R",u);if (Fila.simples(p,nova)) { Fila.etapa(p,nova,"F",u); return "Atendimento concluído no guichê."; }
        Fila.recepcao(p,nova,f);Fila.etapa(p,nova,"T",u);
        return "Ficha "+Fila.senha(nova,"G")+" cadastrada e encaminhada à triagem.";
    }

    private static String ajuda(Properties p,Map<String,String> f) {
        Fila.exigir(Objects.equals(f.get("pedido"),p.getProperty("ajuda")) && p.containsKey("ajuda"),409,"Este pedido já foi atendido.");
        p.remove("ajuda");return "Pedido de ajuda atendido.";
    }

    private static String pausa(Properties p,String u,String posto,Map<String,String> f) {
        boolean pausar="sim".equals(f.get("pausar"));
        Fila.exigir(!pausar || Fila.atual(p,posto,u)==0,409,"Conclua o atendimento antes da pausa.");
        p.setProperty("pausa."+u,pausar?"sim":"não");Fila.proximo(p,"equipe.rev."+u);return "Disponibilidade atualizada.";
    }

    private static String retornar(Properties p,String u,String posto,String espera,Map<String,String> f) {
        String alvo=Fila.campo(f,"id",10,true);
        Fila.exigir(alvo.matches("[1-9][0-9]{0,8}"),422,"Senha inválida.");
        int idAlvo=Integer.parseInt(alvo);
        Fila.exigir(Fila.fase(p,idAlvo).equals("X"+posto) && u.equals(Fila.obter(p,idAlvo,"autorX"+posto)),409,"Esta senha já retornou ou pertence a outro posto.");
        Fila.etapa(p,idAlvo,espera,u);return "Paciente reinserido conforme a prioridade e a ordem original.";
    }

    private static String atualizar(Properties p,String u,String a,String posto,boolean medico,Map<String,String> f) {
        int n=Fila.atual(p,posto,u);
        Fila.exigir(n>0 && Integer.toString(n).equals(f.get("id")),409,"A senha mudou. Confira o atendimento atual.");
        Fila.exigir(Fila.obter(p,n,"revisao").equals(f.get("revisao")),409,"Outro formulário já atualizou esta senha. Reabra o posto.");
        if(a.equals("ausente")){
            Fila.etapa(p,n,"X"+posto,u);return "Ausência registrada. O posto já pode chamar a próxima senha.";
        }
        if (a.equals("concluirGuiche") && posto.equals("R") && Fila.simples(p,n)) Fila.etapa(p,n,"F",u);
        else if(a.equals("receber") && posto.equals("R") && !Fila.simples(p,n)){
            Fila.recepcao(p,n,f);
            Fila.etapa(p,n,Fila.simples(p,n)?"F":"T",u);
        }
        else if(a.equals("triar") && posto.equals("C")){Fila.triagem(p,n,f);Fila.etapa(p,n,"M",u);}
        else if(medico && List.of("anotar","concluir","seguinte").contains(a)){
            Fila.por(p,n,"evolução",Fila.nota(f,"evolução",1000));
            if(a.equals("anotar")){Fila.proximo(p,n+".revisao");return "Anotação salva."; }
            Fila.etapa(p,n,"F",u);
            if(a.equals("seguinte") && !Fila.lista(p,"M",Equipe.sala(p,u)).isEmpty())Fila.chamar(p,u,"M","A");
        }else throw new Fila.Aviso(403,"Ação indisponível para este perfil.");
        return a.equals("triar")?"Encaminhamento registrado. Senha médica "+Fila.obter(p,n,"med")+".":"Atendimento atualizado.";
    }
}
