import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

public final class Arca {
    final A3SistemaDeFila.Server.config rede;
    final Postos postos = new Postos();
    final byte[] script;
    final Base base; final Acesso acesso; final int porta;
    final byte[] logo,css;
    final Map<String,byte[]> artes;
    Arca(Base b,int porta) throws Exception{
        base=b; acesso=new Acesso(b);this.porta=porta;
        script = recurso("postos.js");
        logo=recurso("arca.jpg");css=recurso("estilo.css");
        artes=Map.of("/categorias.png",recurso("categorias.png"));
        rede = RedeJava.iniciar();
    }
    static byte[] recurso(String nome) throws IOException{
        try(InputStream in=Arca.class.getResourceAsStream("/"+nome)){
            if(in==null)throw new IOException("Recurso ausente no JAR.");return in.readAllBytes();}
    }
    public static void main(String[] args){
        try{
            if (args.length > 0 && args[0].equals("--restaurar")) { Instalacao.restaurar(args); return; }
            int porta=Integer.parseInt(System.getProperty("arca.porta","8080"));
            Fila.exigir(porta>=1 && porta<=65535,400,"Porta inválida.");
            Path dir=Path.of(System.getProperty("arca.dados",Path.of(System.getProperty("user.home"),".arca-hospital").toString()));
            System.setProperty("sun.net.httpserver.maxReqTime","20");
            System.setProperty("sun.net.httpserver.maxRspTime","30");
            HttpServer http=Instalacao.servidor(porta);
            Base base=new Base(dir); Arca app=new Arca(base,porta);
            var backups = Instalacao.copias(base);
            base.abrirTurno(Arrays.asList(args).contains("--retomar"));
            String protocolo = http instanceof HttpsServer ? "https://" : "http://";
            String local = protocolo + (Instalacao.host().isBlank() ? "127.0.0.1" : Instalacao.host()) + ":" + porta;
            http.createContext("/",app::atender);
            http.setExecutor(new ThreadPoolExecutor(4,8,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64),new ThreadPoolExecutor.CallerRunsPolicy()));
            Runtime.getRuntime().addShutdownHook(new Thread(()->{http.stop(1);if(backups != null) backups.shutdownNow();if(app.rede != null) app.rede.close();try{base.close();}catch(IOException e){System.err.println("Falha ao liberar a base.");}}));
            http.start();System.out.println("ARca aberto em "+local+"\nAcessos da equipe: "+dir.resolve("acessos-iniciais.txt"));
            for (NetworkInterface placa : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!placa.isUp() || placa.isLoopback()) continue;
                for (InetAddress ip : Collections.list(placa.getInetAddresses()))
                    if (ip instanceof Inet4Address) System.out.println("Na mesma rede: "+protocolo + ip.getHostAddress() + ":" + porta);
            }
            if(Arrays.asList(args).contains("--abrir")){
                try{java.awt.Desktop.getDesktop().browse(URI.create(local));}
                catch(Exception e){System.out.println("Abra o endereço acima no navegador.");}
            }
        }catch(Exception e){
            System.err.println("Inicialização interrompida ["+e.getClass().getSimpleName()+"] "+(e instanceof IOException && e.getMessage()!=null ? e.getMessage() : diagnostico(e)));System.exit(1);
        }
    }
    static String diagnostico(Exception e){
        if(e instanceof BindException)return "Porta ocupada. Feche a outra instância ou altere arca.porta.";
        if(e instanceof java.security.GeneralSecurityException)return "Falha de integridade ou chave incorreta. Preserve a base e consulte a recuperação.";
        if(e instanceof AccessDeniedException)return "Acesso ao disco negado. Confira as permissões da pasta.";
        if(e instanceof FileSystemException)return "Falha no disco. Confira espaço, permissões e suporte à troca atômica.";
        if(e instanceof IOException && e.getClass()==IOException.class && e.getMessage()!=null && (e.getMessage().startsWith("Outra instância") || e.getMessage().startsWith("Chave ") || e.getMessage().startsWith("Base ") || e.getMessage().startsWith("Formato ") || e.getMessage().startsWith("Limite ")))return e.getMessage();
        return "Confira a configuração, as permissões, o espaço em disco e a base local.";
    }
    void atender(HttpExchange x){
        String caminho=x.getRequestURI().getPath();
        try{
            Headers h=x.getResponseHeaders();h.set("Cache-Control","no-store");h.set("X-Content-Type-Options","nosniff");
            h.set("Referrer-Policy","same-origin");h.set("X-Frame-Options","DENY");
            h.set("Content-Security-Policy","default-src 'none'; img-src 'self'; style-src 'self'; font-src 'self'; script-src 'self'; connect-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'");
            String host=x.getRequestHeaders().getFirst("Host");
            Fila.exigir(("127.0.0.1:"+porta).equals(host)||("localhost:"+porta).equals(host)|| (!Instalacao.host().isBlank() && (Instalacao.host()+":"+porta).equalsIgnoreCase(host)) || (x.getLocalAddress().getAddress().getHostAddress()+":"+porta).equals(host),403,"Endereço de acesso inválido.");
            boolean post=x.getRequestMethod().equals("POST");
            Fila.exigir(post||x.getRequestMethod().equals("GET"),405,"Método não permitido.");
            if (Totem.restrito(x) && !Totem.permitido(caminho, post)) {
                if (post) throw new Fila.Aviso(403,"Ação indisponível no totem.");
                h.set("Location","/totem");
                x.sendResponseHeaders(303,-1);
                return;
            }
            if (servirRecurso(x, caminho, host, post)) return;
            Fila.exigir(post?caminho.equals("/acao"):Publico.rota(caminho)||List.of("/","/recibo","/login","/posto","/historico","/console","/equipe","/privacidade").contains(caminho),404,"Página não encontrada.");
            String id=cookie(x);Acesso.Sessao sessao=acesso.sessao(id);
            if(sessao==null){
                Fila.exigir(!post,403,"Sua sessão expirou. Abra o posto e entre novamente.");
                sessao=new Acesso.Sessao();id=acesso.criar(sessao);cookie(x,id);
            }
            synchronized(sessao){
                Fila.exigir(acesso.sessao(id)==sessao,403,"Sessão encerrada. Abra a página novamente.");
                if(post){
                    enviarFormulario(x, host, id, sessao);
                } else {
                    abrirPagina(x, caminho, id, sessao);
                }
            }
        }catch(Fila.Aviso e){erro(x,e.status,e.getMessage());}
        catch(Exception e){
            String ref=UUID.randomUUID().toString().substring(0,8);
            String linha=Instant.now()+" ref="+ref+" "+e.getClass().getSimpleName()+" "+diagnostico(e);
            System.err.println(linha);
            try{Files.writeString(base.dir.resolve("erros.log"),linha+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(IOException falha){System.err.println("Log indisponível no disco.");}
            erro(x,500,"Falha ao processar a solicitação. Confira o estado no posto. Referência "+ref+".");
        }finally{x.close();}
    }
    boolean servirRecurso(HttpExchange x, String caminho, String host, boolean post) throws IOException {
        Headers h = x.getResponseHeaders();
        if (post && caminho.equals("/rede")) {
            sinalizar(x, host);
            return true;
        }
        if (!post && caminho.equals("/postos.js")) {
            enviar(x, 200, "application/javascript; charset=UTF-8", script);
            return true;
        }
        if(!post && caminho.equals("/arca.jpg")){enviar(x,200,"image/jpeg",logo);return true;}
        if(!post && caminho.equals("/estilo.css")){enviar(x,200,"text/css; charset=UTF-8",css);return true;}
        if(!post && artes.containsKey(caminho)){enviar(x,200,"image/png",artes.get(caminho));return true;}
        if(!post && caminho.equals("/painel")){
            h.set("Refresh","5");html(x,200,base.painel());return true;
        }
        return false;
    }

    void enviarFormulario(HttpExchange x, String host, String id, Acesso.Sessao sessao) throws Exception {
        Headers h = x.getResponseHeaders();
        String origem=x.getRequestHeaders().getFirst("Origin");
        String site=x.getRequestHeaders().getFirst("Sec-Fetch-Site");
        boolean local="same-origin".equals(site);
        Fila.exigir((site==null || local) && (origem==null || origem.equals(Instalacao.protocolo(x)+host) || ("null".equals(origem) && local)),403,"Abra o sistema pelo endereço local indicado no terminal e envie o formulário novamente.");
        Map<String,String> f=form(x);String csrf=f.get("csrf");
        Fila.exigir(csrf!=null && sessao.formularios.contains(csrf),409,"Formulário expirado ou já enviado. Volte ao posto para conferir a situação.");
        String destino=acao(x,id,sessao,f);
        sessao.formularios.remove(csrf);h.set("Location",destino);x.sendResponseHeaders(303,-1);
    }

    void abrirPagina(HttpExchange x, String caminho, String id, Acesso.Sessao s) throws IOException {
        Headers h = x.getResponseHeaders();
        if(!base.ler(p->Equipe.ativo(p,s.usuario))){
            acesso.remover(id);cookie(x,"");
            throw new Fila.Aviso(403,"Conta inativa. Abra o posto e entre com outro usuário.");
        }
        if(List.of("/equipe","/console","/posto","/historico").contains(caminho) && s.usuario.isEmpty()){h.set("Location","/login");x.sendResponseHeaders(303,-1);return;}
        String pagina=base.ler(p->{
            Fila.exigir(Equipe.ativo(p,s.usuario),403,"Conta inativa. Entre com outro usuário.");
            Fila.exigir(!caminho.equals("/console") || Operadores.recepcao(p,s.usuario),403,"Console restrito à recepção.");
            Fila.exigir(!caminho.equals("/equipe") || s.usuario.equals("funcionario123"),403,"Gestão de contas restrita ao responsável.");
            String tela = Telas.pagina(caminho,p,s);
            if (caminho.equals("/console")) {
                String estado = "<section><h2>Operação</h2><p>Backup externo: " + Telas.e(Instalacao.estadoBackup())
                    + "</p><p>Conexão deste posto: " + (x instanceof HttpsExchange ? "HTTPS" : "HTTP de demonstração")
                    + "</p><p>Base local: " + base.uso() + " do limite de 16 MiB.</p></section>";
                tela = tela.replace("</main>", estado + "</main>");
            }
            return tela;
        });
        if (rede != null && caminho.equals("/posto"))
            pagina = pagina.replace("</main>", RedeJava.painel(rede, s) + "</main>");
        html(x, 200, pagina);
        s.aviso = "";
    }

    void sinalizar(HttpExchange x, String host) throws IOException {
        Acesso.Sessao s = acesso.consultar(cookie(x), false);
        Fila.exigir(s != null && !s.usuario.isEmpty() && base.ler(p -> Equipe.ativo(p, s.usuario)), 403, "Entre no posto.");
        Headers h = x.getRequestHeaders();
        Fila.exigir("posto".equals(h.getFirst("X-ARca")) && (Instalacao.protocolo(x) + host).equals(h.getFirst("Origin")), 403, "Origem inválida.");
        String resposta = postos.trocar(s, form(x));
        enviar(x, 200, "text/plain; charset=UTF-8", resposta.getBytes(StandardCharsets.UTF_8));
    }
    String acao(HttpExchange x,String id,Acesso.Sessao s,Map<String,String> f)throws Exception{
        String a=f.getOrDefault("acao",""),u=s.usuario;
        if (Totem.restrito(x)) Fila.exigir(Set.of("ajuda","emitir").contains(a),403,"Ação indisponível no totem.");
        if(a.equals("entrar")){
            String user=Fila.campo(f,"usuário",40,true),pass=Fila.campo(f,"senha",128,true);
            Fila.exigir(acesso.entrar(user,pass,x.getRemoteAddress().getAddress().getHostAddress()),401,"Usuário ou senha incorretos.");
            Acesso.Sessao nova=new Acesso.Sessao();nova.usuario=user;acesso.remover(id);cookie(x,acesso.criar(nova));return "/posto";
        }
        if(a.equals("sair")){acesso.remover(id);cookie(x,"");return "/";}
        if(a.equals("ajuda")){
            base.alterar(p->{if(!p.containsKey("ajuda"))p.setProperty("ajuda",Instant.now().toString());return null;});
            s.aviso="Pedido enviado à recepção. Aguarde junto ao totem.";return "/totem";
        }
        if(a.equals("emitir")){s.recibo=base.alterar(p->Fila.emitir(p,f));return "/recibo";}
        Fila.exigir(!u.isEmpty(),403,"Entre com uma conta da equipe.");
        if (a.equals("novoOperador") || a.equals("estadoOperador")) {
            Fila.exigir(u.equals("funcionario123"),403,"Gestão de contas restrita ao responsável.");
            if (a.equals("novoOperador")) {
                String senha = Fila.campo(f,"senha",128,true);
                Fila.exigir(senha.length() >= 12,422,"Use pelo menos 12 caracteres.");
                String hash = Acesso.credencial(senha);
                s.aviso = base.alterar(p -> Operadores.criar(p,f,hash));
            } else {
                s.aviso = base.alterar(p -> Operadores.estado(p,f));
                acesso.encerrar(f.get("login"));
            }
            return "/console";
        }
        if (a.equals("senha")) {
            String atual = Fila.campo(f,"atual",128,true);
            Fila.exigir(acesso.entrar(u,atual,x.getRemoteAddress().getAddress().getHostAddress()),403,"Senha atual incorreta.");
            String nova = Fila.campo(f,"nova",128,true);
            Fila.exigir(nova.length() >= 12 && !nova.equals(atual),422,"Escolha uma nova senha com pelo menos 12 caracteres.");
            String hash = Acesso.credencial(nova);
            base.alterar(p -> p.setProperty("hash."+u,hash));
            acesso.encerrar(u);
            cookie(x,"");
            return "/login";
        }
        if (a.equals("catalogo")) {
            s.aviso = base.alterar(p -> {
                Fila.exigir(Operadores.recepcao(p,u) && Equipe.ativo(p,u),403,"Console restrito à recepção.");
                return Catalogo.alterar(p,u,f);
            });
            return "/console";
        }
        if (a.equals("recado")) {
            Fila.exigir(base.ler(p -> Equipe.ativo(p, u)), 403, "Conta inativa.");
            s.aviso = RedeJava.enviar(rede, f);
            return "/posto";
        }
        if(a.equals("novoMedico") || a.equals("editarMedico")){
            Fila.exigir(u.equals("funcionario123"),403,"Gestão de contas restrita ao responsável.");
            boolean novo=a.equals("novoMedico");String senha=novo?Fila.campo(f,"senha",128,true):"";
            Fila.exigir(!novo || senha.length()>=12,422,"A senha deve ter pelo menos 12 caracteres.");
            String hash=novo?Acesso.credencial(senha):"";
            s.aviso=base.alterar(p->{ Fila.exigir(Equipe.ativo(p,u),403,"Conta suspensa."); return Equipe.salvar(p,f,novo,hash); });return "/equipe";
        }
        s.aviso = base.alterar(p -> Atendimento.executar(p, u, a, f));
        return "/posto";
    }
    static Map<String,String> form(HttpExchange x)throws IOException{
        String tipo=x.getRequestHeaders().getFirst("Content-Type");
        Fila.exigir(tipo!=null && tipo.split(";",2)[0].equalsIgnoreCase("application/x-www-form-urlencoded"),415,"Formato de formulário inválido.");
        byte[] bytes=x.getRequestBody().readNBytes(16385);Fila.exigir(bytes.length<=16384,413,"Formulário muito grande.");
        Map<String,String> f=new HashMap<>();
        try{for(String par:new String(bytes,StandardCharsets.UTF_8).split("&")){
            String[] kv=par.split("=",2);Fila.exigir(kv.length==2,400,"Campo incompleto.");
            String k=URLDecoder.decode(kv[0],StandardCharsets.UTF_8),v=URLDecoder.decode(kv[1],StandardCharsets.UTF_8);
            if(k.equals("grupo")){Fila.exigir(Fila.GRUPOS.contains(v),422,"Preferência inválida.");f.merge(k,v,(b,c)->b+"|"+c);}
            else Fila.exigir(f.putIfAbsent(k,v)==null,400,"Campo duplicado.");
        }}catch(IllegalArgumentException e){throw new Fila.Aviso(400,"Codificação de formulário inválida.");}
        return f;
    }
    static void cookie(HttpExchange x,String id){x.getResponseHeaders().set("Set-Cookie","arca="+id+"; Path=/; HttpOnly; SameSite=Strict"+(x instanceof HttpsExchange ? "; Secure" : "")+(id.isEmpty()?"; Max-Age=0":""));}
    static String cookie(HttpExchange x){
        for(String linha:x.getRequestHeaders().getOrDefault("Cookie",List.of()))for(String c:linha.split(";"))
            if(c.trim().startsWith("arca="))return c.trim().substring(5);return "";
    }
    static void enviar(HttpExchange x,int status,String tipo,byte[] dados)throws IOException{
        x.getResponseHeaders().set("Content-Type",tipo);x.sendResponseHeaders(status,dados.length);x.getResponseBody().write(dados);
    }
    static void html(HttpExchange x,int status,String t)throws IOException{enviar(x,status,"text/html; charset=UTF-8",t.getBytes(StandardCharsets.UTF_8));}
    static void erro(HttpExchange x,int status,String msg){
        String volta = Totem.restrito(x) ? "/totem" : "/"; 
        try { html(x,status,Publico.documento("Aviso","","<main><section><h1>"+Telas.e(msg)+"</h1><a href='"+volta+"'>Voltar</a></section></main>")); }
        catch(IOException ignored){  }
    }
}
