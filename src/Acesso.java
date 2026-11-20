import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class Acesso {
    static final List<String> USUARIOS=List.of("funcionario123","triagem01","medico01","medico02");
    static final class Sessao {
        String usuario="", aviso="";
        int recibo;
        String formularioAtual;
        volatile long uso=System.currentTimeMillis();
        final Set<String> formularios=new LinkedHashSet<>();
        void abrirPagina(){
            if(formularios.size()>=64) formularios.remove(formularios.iterator().next());
            formularioAtual=Base.token(); formularios.add(formularioAtual);
        }
    }
    final Map<String,Sessao> sessoes=new HashMap<>();
    private final Map<String,ArrayDeque<Long>> falhas=new HashMap<>();
    final Base base;
    Acesso(Base base) throws Exception {
        this.base=base;
        if(base.ler(p->p.containsKey("hash.funcionario123"))) return;
        Map<String,String> registros=new HashMap<>();
        StringBuilder acesso=new StringBuilder("ARca • acessos locais da demonstração\nGuarde em local privado. Pode apagar após anotar.\n");
        for(String u:USUARIOS){
            String senha=Base.token().substring(0,18);
            registros.put("hash."+u, credencial(senha));
            acesso.append(u).append("  ").append(senha).append('\n');
        }
        Base.gravar(base.dir.resolve("acessos-iniciais.txt"),acesso.toString().getBytes(StandardCharsets.UTF_8));
        base.alterar(p->{p.putAll(registros);return null;});
    }
    static byte[] hash(String senha,byte[] sal) throws GeneralSecurityException{
        PBEKeySpec spec=new PBEKeySpec(senha.toCharArray(),sal,310000,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
    }
    static String credencial(String senha) throws GeneralSecurityException{
        byte[] sal=Base.random(16);
        return Base64.getEncoder().encodeToString(sal)+"."+Base64.getEncoder().encodeToString(hash(senha,sal));
    }
    synchronized Sessao sessao(String id){
        return consultar(id, true);
    }
    synchronized Sessao consultar(String id, boolean renovar){
        long agora=System.currentTimeMillis();
        sessoes.values().removeIf(s->agora-s.uso>900_000);
        Sessao s=sessoes.get(id);if(s!=null && renovar)s.uso=agora;return s;
    }
    synchronized String criar(Sessao s){
        Fila.exigir(sessoes.size()<1024,503,"Muitas sessões abertas. Aguarde e tente novamente.");
        String id=Base.token();sessoes.put(id,s);return id;
    }
    synchronized void encerrar(String u){ sessoes.values().removeIf(s -> s.usuario.equals(u)); }
    synchronized void remover(String id){sessoes.remove(id);}
    synchronized boolean entrar(String u,String senha,String ip) throws GeneralSecurityException{
        long agora=System.currentTimeMillis();
        ArrayDeque<Long> erros=falhas.computeIfAbsent(ip,k->new ArrayDeque<>());
        while(!erros.isEmpty() && agora-erros.peekFirst()>60_000) erros.removeFirst();
        Fila.exigir(erros.size()<6,429,"Muitas tentativas. Aguarde um minuto.");
        boolean conhecido=base.ler(p->p.containsKey("hash."+u) && Equipe.ativo(p,u));
        String[] partes=base.ler(p->p.getProperty("hash."+(conhecido?u:USUARIOS.get(0)))).split("[.]");
        boolean valido=MessageDigest.isEqual(Base64.getDecoder().decode(partes[1]),hash(senha,Base64.getDecoder().decode(partes[0]))) && conhecido;
        if(!valido) erros.addLast(agora);return valido;
    }
}
