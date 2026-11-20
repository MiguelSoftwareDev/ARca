import java.util.*;

final class Pagamento {
    static List<String> formas(Properties p) {
        return p.getProperty("pagamento.formas","").lines().toList();
    }

    static String campos(Properties p) {
        List<String> formas = formas(p);
        if (formas.isEmpty()) return "";
        var b = new StringBuilder("<label>Forma de pagamento<select name='pagamento'><option value=''></option>");
        for (String forma : formas) b.append("<option>").append(Telas.e(forma)).append("</option>");
        return b.append("</select></label>").append(Telas.entrada("valor","Valor em R$","text",12,false,"")).toString();
    }

    static String editor(Properties p,Acesso.Sessao s) {
        return "<section><details><summary>Pagamento</summary>" + Catalogo.formulario(p,s)
            + Telas.hidden("operacao","pagamento") + Telas.area("formas","Formas de pagamento (uma por linha)",p.getProperty("pagamento.formas",""),1200)
            + Telas.btn("Salvar") + "</form></details></section>";
    }

    static String configurar(Properties p, Map<String,String> f) {
        List<String> itens = Fila.nota(f,"formas",1200).lines().map(String::strip).filter(s -> !s.isEmpty()).distinct().toList();
        Fila.exigir(itens.size() <= 30 && itens.stream().allMatch(s -> s.length() <= 70),422,"Use até 30 formas de até 70 caracteres.");
        p.setProperty("pagamento.formas",String.join("\n",itens));
        return "Formas de pagamento atualizadas.";
    }
}
