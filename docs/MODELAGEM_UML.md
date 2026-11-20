# Modelagem UML e dicionario de classes - ARca

## Diagrama de classes (Mermaid)

```mermaid
classDiagram
    direction LR
    class Arca {
      -Base base
      -Acesso acesso
      -int porta
      +main(String[] args)
      -acao(...)
      -atender(...)
    }
    class Base {
      -Properties dados
      -Path banco
      +ler(Function)
      +alterar(Function)
      +abrirTurno(boolean)
      +close()
    }
    class Atendimento {
      +executar(Properties,String,String,Map) String
      -revisar(...)
      -atualizar(...)
      -retornar(...)
    }
    class Fila {
      +lista(Properties,String,String) List~Integer~
      +chamar(Properties,String,String,String) String
      +emitir(Properties,Map) int
      +etapa(Properties,int,String,String)
      +recepcao(...)
      +triagem(...)
    }
    class Prioridade {
      +GRUPOS List~String~
      +NIVEIS List~String~
      +preferencia(String) int
      +ordem(Properties,String) Comparator~Integer~
    }
    class Sla {
      +limite(Properties,int,String) int
      +minutos(Properties,int,String,Instant) long
      +vencido(Properties,int,String,Instant) boolean
    }
    class Auditoria {
      +registrar(Properties,int,String,String,String)
      +exportar(Path,Properties)
    }
    class Acesso {
      +entrar(...)
      +consultar(...)
    }
    class Telas {
      +pagina(...)
      +posto(...)
      +historico(...)
    }
    class Publico {
      +totem(...)
      +painel(Properties) String
    }
    class Catalogo {
      +atribuir(...)
      +alterar(...)
    }
    class Equipe {
      +sala(...)
      +usuarios(...)
    }
    class Postos {
      +trocar(...)
    }
    Arca *-- Base : coordena
    Arca *-- Acesso : autentica
    Arca ..> Atendimento : delega
    Arca ..> Publico : exibe
    Arca ..> Telas : exibe
    Atendimento ..> Fila : manipula
    Fila ..> Prioridade : ordena
    Fila ..> Sla : mede
    Fila ..> Auditoria : registra
    Base ..> Auditoria : exporta
    Atendimento ..> Equipe : consultorios
    Fila ..> Catalogo : servicos
    Arca ..> Postos : sinais P2P
```

As setas pontilhadas representam dependencia. Nao se afirma heranca entre as classes principais: o sistema utiliza composicao e delegacao. `Base` e `Acesso` sao instancias mantidas por `Arca`; as classes utilitarias usam principalmente metodos estaticos.

## Dicionario de classes e metodos

| Classe/arquivo | Metodos centrais | Responsabilidade |
|---|---|---|
| `Arca` / `src/Arca.java` | `main`, `acao`, `abrirPagina`, `enviarFormulario` | Entrada da aplicacao, despacho HTTP, autorizacao de rotas |
| `Base` / `src/Base.java` | `ler`, `alterar`, `abrirTurno`, `gravar` | Fonte de verdade, consistencia por lock, persistencia atomica criptografada |
| `Fila` / `src/Fila.java` | `lista`, `chamar`, `emitir`, `etapa`, `recepcao`, `triagem` | Validacao e transicoes de senhas, filtragem por fase e sala |
| `Prioridade` / `SystemPriority/Prioridade.java` | `preferencia`, `ordem`, `espera` | Pontuacao administrativa, envelhecimento e comparador clinico |
| `Sla` / `src/Sla.java` | `limite`, `minutos`, `vencido` | Metas e indicadores temporais por etapa |
| `Auditoria` / `src/Auditoria.java` | `registrar`, `exportar` | Evento de transicao e geracao do arquivo SQL |
| `Atendimento` / `src/Atendimento.java` | `executar`, `revisar`, `direto`, `retornar`, `atualizar` | Comandos autorizados de recepcao, triagem e consulta |
| `Telas` / `src/Telas.java` | `pagina`, `posto`, `historico`, `grupos` | Renderizacao HTML e historico visual |
| `Publico` / `src/Publico.java` | `totem`, `painel`, `categoria` | Totem e painel de chamadas publico |
| `Acesso` / `src/Acesso.java` | `entrar`, `consultar`, `credencial` | Credenciais, sessoes e limitacao de tentativas |
| `Catalogo` / `src/Catalogo.java` | `todos`, `obter`, `alterar`, `atribuir` | Catalogo editavel, disponibilidade e fluxo do servico |
| `Equipe` / `src/Equipe.java` | `usuarios`, `sala`, `salvar`, `situacao` | Cadastro e disponibilidade de consultorios |
| `Operadores` / `src/Operadores.java` | `posto`, `recepcao`, `criar`, `estado` | Perfis de recepcao e triagem |
| `Pagamento` / `src/Pagamento.java` | `formas` | Campos opcionais sem cobranca |
| `Postos` / `src/Postos.java` | `trocar` | Negociacao de comunicacao entre abas WebRTC |
| `RedeJava` / `src/RedeJava.java` | `iniciar`, `enviar`, `painel` | Integra P2P Java opcional |
| `Totem` / `src/Totem.java` | `restrito` | Restringe acesso das estacoes nao autorizadas |
| `Instalacao` / `src/Instalacao.java` | `servidor`, `copias`, `restaurar` | HTTP/HTTPS, backups e restauracao |
| `Machines` / `Server/Machines.java` | Consulte o codigo-fonte | Identificacao de postos Java |
| `config` / `Server/config.java` | Consulte o codigo-fonte | Descoberta UDP e avisos TCP opcionais |

## Estruturas de dados utilizadas

- `Properties`: dados das senhas, configuracoes, sessoes persistidas e auditoria; todas as gravacoes passam pelo lock de `Base`.
- `List<Integer>`: colecao de IDs das senhas candidatas apos filtro por fase e consultorio.
- `Comparator<Integer>`: ordenacao de prioridades usando aging, nivel e desempates.
- `Map<String,String>`: parametros de formularios HTTP validados.
- `Set`: verificacoes de autorizacao e valores permitidos.
- `PriorityQueue<Chamada>`: selecao de ultimas chamadas no painel publico.
- `FileLock`: impede dois processos de escrever na mesma base.

## Fluxo de uma chamada

```mermaid
sequenceDiagram
    participant U as Atendente
    participant A as Arca
    participant T as Atendimento
    participant F as Fila
    participant P as Prioridade
    participant S as Sla
    participant B as Base
    participant Q as Auditoria
    U->>A: POST /acao (chamar)
    A->>B: alterar(acao)
    B->>T: executar
    T->>F: chamar
    F->>P: ordem(dados, fase)
    P-->>F: Comparator
    F->>F: filtrar, ordenar, selecionar
    F->>Q: registrar transicao
    Q->>S: minutos e limite
    B->>B: persistir fila.enc
    B->>Q: exportar logs.sql
    A-->>U: proximo posto
```
