import java.util.*;

final class Operadores {
    static String posto(Properties p, String login) {
        if (login.equals("funcionario123")) return "R";
        if (login.equals("triagem01")) return "C";
        return p.getProperty("operador.perfil."+login, "A");
    }
    static boolean recepcao(Properties p, String login) { return posto(p,login).equals("R"); }
    static String destino(Properties p, String login) {
        return p.getProperty("operador.local."+login, recepcao(p,login) ? "Guichê 01" : "Triagem");
    }
    static String tela(Properties p, Acesso.Sessao s) {
        if (!s.usuario.equals("funcionario123")) return "";
        var b = new StringBuilder("<section><h2>Contas de recepção e triagem</h2><details><summary>Adicionar operador</summary>");
        b.append(Telas.form(s,"novoOperador")).append(Telas.entrada("login","Login individual","text",30,true,""))
         .append(Telas.entrada("senha","Senha inicial","password",128,true,""))
         .append(Telas.select("perfil","Perfil",List.of("Recepção","Triagem"),"Recepção"))
         .append(Telas.entrada("local","Destino exibido no painel","text",40,true,""))
         .append(Telas.btn("Criar conta")).append("</form></details>");
        for (String chave : new TreeSet<>(p.stringPropertyNames())) if (chave.startsWith("operador.perfil.")) {
            String u = chave.substring("operador.perfil.".length());
            boolean ativo = Equipe.ativo(p,u);
            b.append(Telas.form(s,"estadoOperador")).append(Telas.hidden("login",u))
             .append(Telas.hidden("estado",ativo ? "suspender" : "reativar"))
             .append(Telas.e(u+" · "+destino(p,u)+" · ")).append(Telas.btn(ativo ? "Suspender conta" : "Reativar conta")).append("</form>");
        }
        return b.append("</section>").toString();
    }
    static String criar(Properties p, Map<String,String> f, String hash) {
        String u = Fila.campo(f,"login",30,true);
        Fila.exigir(u.matches("[a-z][a-z0-9_]{2,29}") && !u.startsWith("medico") && !p.containsKey("hash."+u),409,"Escolha um login individual disponível.");
        String perfil = Fila.opcao(f,"perfil",List.of("Recepção","Triagem"));
        p.setProperty("operador.perfil."+u,perfil.equals("Recepção") ? "R" : "C");
        p.setProperty("operador.local."+u,Fila.campo(f,"local",40,true));
        p.setProperty("hash."+u,hash);
        return "Conta criada.";
    }
    static String estado(Properties p, Map<String,String> f) {
        String u = Fila.campo(f,"login",30,true);
        Fila.exigir(p.containsKey("operador.perfil."+u),404,"Operador não encontrado.");
        boolean suspender = Fila.opcao(f,"estado",List.of("suspender","reativar")).equals("suspender");
        if (suspender) {
            String fase = posto(p,u);
            Fila.exigir(Fila.atual(p,fase,u)==0 && Fila.atual(p,"X"+fase,u)==0,409,"Resolva as senhas deste operador antes da suspensão.");
        }
        p.setProperty("equipe.ativo."+u,suspender ? "não" : "sim");
        return "Situação da conta atualizada.";
    }
}
