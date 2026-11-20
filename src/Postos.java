import java.util.*;

final class Postos {
    private record Posto(Acesso.Sessao sessao, List<String> sinais, long visto) {}
    private final Map<String, Posto> online = new HashMap<>();

    synchronized String trocar(Acesso.Sessao sessao, Map<String,String> form) {
        long agora = System.currentTimeMillis();
        online.values().removeIf(p -> agora - p.visto() > 25000);
        String id = form.getOrDefault("posto", "");
        Fila.exigir(id.matches("[a-f0-9]{24}"), 422, "Posto inválido.");
        Posto posto = online.get(id);
        Fila.exigir(posto == null || posto.sessao() == sessao, 403, "Posto em uso.");
        Fila.exigir(posto != null || online.size() < 128, 503, "Limite de postos atingido.");
        List<String> sinais = posto == null ? new ArrayList<>() : posto.sinais();
        online.put(id, new Posto(sessao, sinais, agora));
        if (form.containsKey("destino")) {
            sinalizar(id, form);
            return "";
        }
        StringBuilder resposta = new StringBuilder();
        online.forEach((outro, p) -> {
            if (!outro.equals(id)) resposta.append("posto ").append(outro).append(' ').append(p.sessao().usuario).append('\n');
        });
        sinais.forEach(s -> resposta.append(s).append('\n'));
        sinais.clear();
        return resposta.toString();
    }

    private void sinalizar(String origem, Map<String,String> form) {
        Posto destino = online.get(form.get("destino"));
        String sinal = form.getOrDefault("sinal", "");
        Fila.exigir(destino != null, 409, "O posto saiu da rede.");
        Fila.exigir(sinal.matches("[A-Za-z0-9+/=]{1,12000}"), 422, "Sinal inválido.");
        Fila.exigir(destino.sinais().size() < 128, 429, "Posto ocupado.");
        destino.sinais().add("sinal " + origem + " " + sinal);
    }
}
