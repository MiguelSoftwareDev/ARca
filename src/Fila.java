import java.time.*;
import java.util.*;
import java.util.stream.*;

final class Fila {
    static final List<String> SERVICOS=List.of("Consulta geral","Oftalmologia","Endocrinologia","Urologia","Nutrição","Exame de sangue","Exame de vista","Exame de imagem","Vacinas e prevenção","Procedimentos","Outros serviços");
    static final List<String> GRUPOS=SystemPriority.Prioridade.GRUPOS;
    static final List<String> NIVEIS=SystemPriority.Prioridade.NIVEIS;
    static final List<String> SIM=List.of("Não informado","Sim","Não");
    static final Map<String,String> SALAS=Map.of("medico01","Sala 01","medico02","Sala 02");
    static class Aviso extends RuntimeException {
        final int status;
        Aviso(int status,String msg){ super(msg); this.status=status; }
    }
    static void exigir(boolean ok,int status,String msg){ if(!ok) throw new Aviso(status,msg); }
    static String campo(Map<String,String> f,String k,int max,boolean obrigatorio){
        String v=f.getOrDefault(k,"").strip();
        exigir(v.length()<=max && (!obrigatorio || !v.isEmpty()) && v.chars().noneMatch(Character::isISOControl),422,"Confira o campo "+k+" e o limite de "+max+" caracteres.");
        return v;
    }
    static String opcao(Map<String,String> f,String k,List<String> itens){
        String v=f.get(k); exigir(v!=null && itens.contains(v),422,"Selecione uma opção válida em "+k+"."); return v;
    }
    static String obter(Properties p,int id,String k){return p.getProperty(id+"."+k,"");}
    static void por(Properties p,int id,String k,String v){p.setProperty(id+"."+k,v);}
    static int numero(Properties p,String k){return Integer.parseInt(p.getProperty(k,"0"));}
    static int proximo(Properties p,String k){int n=Math.incrementExact(numero(p,k)); p.setProperty(k,""+n);return n;}
    static String senha(int n,String prefixo){return prefixo+"-"+String.format(Locale.ROOT,"%03d",n);}
    static List<Integer> lista(Properties p,String fase,String sala){
        Comparator<Integer> ordem=SystemPriority.Prioridade.ordem(p, fase);
        return IntStream.rangeClosed(1,numero(p,"total")).boxed().filter(id->fase.equals(obter(p,id,"fase")))
            .filter(id->sala==null || sala.equals(obter(p,id,"sala")))
            .sorted(ordem)
            .toList();
    }
    static String fase(Properties p,int id){return obter(p,id,"fase");}
    static void etapa(Properties p,int id,String fase,String usuario){
        String agora = Instant.now().toString();
        if (List.of("G", "T", "M").contains(fase)) {
            p.putIfAbsent(id + ".entrada" + fase, p.getProperty(id + ".hora" + fase, agora));
        }
        Auditoria.registrar(p,id,obter(p,id,"fase"),fase,usuario);
        proximo(p, id + ".revisao");
        por(p, id, "fase", fase);
        por(p, id, "hora" + fase, agora);
        por(p, id, "autor" + fase, usuario);
    }
    static boolean simples(Properties p,int id){return Catalogo.FLUXOS.get(1).equals(obter(p,id,"fluxo"));}
    static int emitir(Properties p,Map<String,String> f){
        int id=proximo(p,"total");
        Catalogo.atribuir(p,id,f,true); por(p,id,"grupo",preferencia(f));
        etapa(p,id,"G","totem");return id;
    }
    static String preferencia(Map<String,String> f){
        List<String> grupos=Arrays.asList(f.getOrDefault("grupo","Sem preferência").split("\\|",-1));
        exigir(!grupos.isEmpty() && GRUPOS.containsAll(grupos),422,"Preferência inválida.");
        return grupos.stream().distinct().sorted(Comparator.<String>comparingInt(SystemPriority.Prioridade::preferencia).reversed()).collect(Collectors.joining(" · "));
    }
    static int atual(Properties p,String fase,String usuario){
        return lista(p,fase,null).stream().filter(id->usuario.equals(obter(p,id,"autor"+fase))).findFirst().orElse(0);
    }
    static String chamar(Properties p,String usuario,String origem,String destino){
        exigir(atual(p,destino,usuario)==0,409,"Já existe uma senha em atendimento neste posto.");
        String sala=Equipe.sala(p,usuario);
        if(origem.equals("M")) exigir(!pausa(p,usuario),409,"Retome a disponibilidade da sala.");
        List<Integer> fila=lista(p,origem,origem.equals("M")?sala:null);
        exigir(!fila.isEmpty(),409,"A fila está vazia. Atualize quando houver novas senhas.");
        int id=fila.get(0); etapa(p,id,destino,usuario);
        if(destino.equals("A"))por(p,id,"profissional",Equipe.nome(p,usuario));
        return "Chamada registrada.";
    }
    static boolean pausa(Properties p,String u){return "sim".equals(p.getProperty("pausa."+u));}
    static void data(String v,String nome,int dias){
        try{ LocalDate d=LocalDate.parse(v), hoje=LocalDate.now();
            exigir(!d.isAfter(hoje) && !d.isBefore(hoje.minusDays(dias)),422,"Confira a data de "+nome+".");
        }catch(java.time.format.DateTimeParseException e){throw new Aviso(422,"Data de "+nome+" inválida.");}
    }
    static void recepcao(Properties p,int id,Map<String,String> f){
        for(String k:List.of("alergias","observação"))por(p,id,k,nota(f,k,300));
        por(p,id,"nome",campo(f,"nome",100,true));
        String nasc=campo(f,"nascimento",10,true); data(nasc,"nascimento",48000); por(p,id,"nascimento",nasc);
        salvarContato(p, id, f);
        salvarPagamento(p, id, f);
        salvarPreferencia(p, id, f, nasc);
    }

    private static void salvarContato(Properties p, int id, Map<String,String> f) {
        String cpf=campo(f,"CPF",14,false).replace(".","").replace("-","");
        exigir(cpf.isEmpty() || cpfValido(cpf),422,"Confira os dígitos do CPF.");por(p,id,"CPF",cpf);
        String tel=campo(f,"telefone",18,false);
        exigir(tel.isEmpty() || tel.matches("[0-9()+ -]+") && tel.replaceAll("[^0-9]","").matches("[0-9]{10,13}"),422,"Confira o telefone com DDD.");
        por(p,id,"telefone",tel);por(p,id,"endereço",campo(f,"endereço",150,false));
    }

    private static void salvarPagamento(Properties p, int id, Map<String,String> f) {
        String forma = campo(f,"pagamento",70,false);
        exigir(forma.isEmpty() || Pagamento.formas(p).contains(forma),422,"Forma de pagamento indisponível.");
        por(p,id,"pagamento",forma);
        String valor=campo(f,"valor",12,false).replace(',','.');
        exigir(valor.isEmpty() || !Pagamento.formas(p).isEmpty() && valor.matches("[0-9]{1,7}([.][0-9]{1,2})?"),422,"Valor de atendimento inválido.");por(p,id,"valor",valor);
        Catalogo.atribuir(p,id,f,false);
    }

    private static void salvarPreferencia(Properties p, int id, Map<String,String> f, String nasc) {
        String g=preferencia(f); int idade=Period.between(LocalDate.parse(nasc),LocalDate.now()).getYears();
        exigir((!g.contains("80 anos") || idade>=80) && (!g.contains("60 a 79") || idade>=60),422,"A preferência etária diverge da data de nascimento.");
        if(g.contains("Doador de sangue")) {String d=campo(f,"doação",10,true);data(d,"doação",120);por(p,id,"doação",d);}
        if(idade>=80 && g.contains("60 a 79 anos"))g=g.replace("60 a 79 anos","80 anos ou mais");
        if(idade>=80 && !g.contains("80 anos")) g="80 anos ou mais"+(g.equals("Sem preferência")?"":" · "+g);
        else if(idade>=60 && idade<80 && !g.contains("60 a 79")) g="60 a 79 anos"+(g.equals("Sem preferência")?"":" · "+g);
        por(p,id,"grupo",g);
    }
    static String nota(Map<String,String> f,String k,int max){
        String v=f.getOrDefault(k,"").replace("\r\n","\n").strip();
        exigir(v.length()<=max && v.chars().noneMatch(c->Character.isISOControl(c) && c!='\n'),422,"Confira o campo "+k+" (até "+max+" caracteres).");
        return v;
    }
    static boolean cpfValido(String s){
        if(!s.matches("[0-9]{11}") || s.chars().distinct().count()==1) return false;
        for(int n=9;n<=10;n++){int soma=0;for(int i=0;i<n;i++) soma+=(s.charAt(i)-'0')*(n+1-i);
            int dig=(soma*10)%11;if(dig%10!=s.charAt(n)-'0') return false;}return true;
    }
    static void triagem(Properties p,int id,Map<String,String> f){
        por(p,id,"nivel",opcao(f,"nível",NIVEIS));String medico=f.get("medico");
        var disponiveis=Equipe.usuarios(p).stream().filter(u->Equipe.ativo(p,u)&&!pausa(p,u)).toList();
        if(medico==null)medico=disponiveis.stream().filter(u->Equipe.sala(p,u).equals(f.get("sala"))).findFirst().orElse("");
        exigir(disponiveis.contains(medico),409,"O profissional está indisponível. Atualize a triagem e escolha outro médico.");
        por(p,id,"sala",Equipe.sala(p,medico));
        for(String k:List.of("diabetes","hipertensão")) por(p,id,k,opcao(f,k,SIM));
        for(String k:List.of("alergias","observação")) por(p,id,k,nota(f,k,300));
        for(String k:List.of("peso","altura")){
            String v=campo(f,k,8,false).replace(',','.');
            exigir(v.isEmpty() || v.matches("[0-9]{1,3}([.][0-9]{1,2})?") && Double.parseDouble(v)>0 && Double.parseDouble(v)<=(k.equals("peso")?700:300),422,"Confira "+k+" e a unidade indicada.");
            por(p,id,k,v);
        }
        int n=proximo(p,"med");por(p,id,"ordemMed",""+n);por(p,id,"med",senha(n,"F"));
    }
}
