# ARca | Sistema de filas e atendimento

O ARca organiza o atendimento de uma unidade desde a retirada da senha até a conclusão no guichê ou no consultório. Um computador Windows executa o servidor Java e guarda a fila. O tablet da entrada funciona como totem, os profissionais usam o navegador em seus postos e uma tela na sala de espera mostra a senha chamada e o destino.

## Sumário

- [Entrega A3](#entrega-a3)

- [Como executar](#como-executar)
- [Arquitetura e rede local](#arquitetura-e-rede-local)
- [Fluxo de atendimento](#fluxo-de-atendimento)
- [Prioridade e ordem de chegada](#prioridade-e-ordem-de-chegada)
- [Telas e permissões](#telas-e-permissões)
- [Serviços e pagamento](#serviços-e-pagamento)
- [Comunicação entre postos](#comunicação-entre-postos)
- [Gravação e concorrência](#gravação-e-concorrência)
- [Turnos, backup e recuperação](#turnos-backup-e-recuperação)
- [Mapa dos arquivos](#mapa-dos-arquivos)
- [Compilar a partir do código](#compilar-a-partir-do-código)
- [Roteiro de demonstração](#roteiro-de-demonstração)
- [Diagnóstico e limites](#diagnóstico-e-limites)

## Entrega A3

Este repositório contém somente o ARca. A prioridade é implementada em `SystemPriority/Prioridade.java` e usada por `src/Fila.java`, não existe um segundo aplicativo independente. O objetivo acadêmico é demonstrar prioridade, aging, medição de SLA e auditoria em SQL dentro de uma aplicação de atendimento. O sistema é uma demonstração e não possui validação para operação clínica real.

- [Relatório técnico e justificativa algorítmica](docs/RELATORIO_A3.md)
- [UML, relações entre classes e dicionário de métodos](docs/MODELAGEM_UML.md)
- [Testes e instruções de auditoria](docs/TESTES.md)
- [Esquema SQL](auditoria/schema.sql) e [logs SQL fictícios](auditoria/logs.sql)

**Para rodar:** Windows, Java 17 ou superior, `Iniciar.bat` e `http://127.0.0.1:8080`. **Para testar o algoritmo:** JDK 17 ou superior e `Testar-A3.bat`.

## Como executar

1. Extraia o projeto no computador que vai hospedar a fila. Instale Java 17 ou superior e confira a versão com `java -version`.
2. Para abrir um **novo turno** de demonstração, execute `Iniciar.bat` na pasta que contém `ARca.jar`. Mantenha a janela aberta durante o atendimento.
3. No anfitrião, abra `http://127.0.0.1:8080`. A porta padrão é `8080`. Em uma instalação nova, os logins e as senhas iniciais ficam em `%USERPROFILE%\.arca-hospital\acessos-iniciais.txt`.
4. No tablet, conecte-se à rede da unidade e abra o endereço indicado por **Na mesma rede**, acrescentando `/totem`. Se o anfitrião for `192.168.1.50`, por exemplo, use `http://192.168.1.50:8080/totem`.
5. Para **continuar um turno após uma interrupção**, execute `Retomar.bat`. Atualizar uma página no navegador mantém o turno em andamento.

O comando equivalente para abrir um novo turno no anfitrião é `java -jar ARca.jar --abrir`. A base padrão pertence ao usuário do Windows que iniciou o processo. Usar outra conta do Windows pode abrir uma base diferente.

## Arquitetura e rede local

```mermaid
flowchart TD
    T[Tablet do totem] -->|Emite senha| S[Servidor Java]
    R[Recepção] -->|Chama e cadastra| S
    C[Triagem e consultórios] -->|Classificam e atendem| S
    S -->|Senha e destino| P[Painel de chamadas]
    S -->|Grava alterações| B[Base criptografada]
    B -->|Cópia periódica configurada| X[Backup externo]
    R <-->|Avisos por WebRTC| C
```

O servidor usa `HttpServer` ou `HttpsServer` do JDK. O Java gera o HTML e entrega as imagens e folhas de estilo incluídas no JAR. O JavaScript atende à comunicação entre postos. Um único anfitrião mantém a ordem das senhas para todos os dispositivos.

**Tablet e PCs remotos.** Um dispositivo remoto começa com acesso de totem. Para habilitar um computador adicional da equipe ou uma TV de painel, inclua o IP desse equipamento em `ARCA_POSTOS` antes de iniciar o servidor. Mantenha o tablet fora da lista. Mesmo em navegador com modo desktop, um IP remoto fora da lista continua restrito. O servidor também verifica os indicadores de dispositivo móvel enviados pelo navegador. Uma requisição de página restrita volta ao totem. Ações de equipe enviadas pelo totem são bloqueadas no servidor.

Exemplo no PowerShell do anfitrião, para a sessão atual:

```powershell
$env:ARCA_POSTOS = '192.168.1.20,192.168.1.21'
.\Iniciar.bat
```

| Configuração | Finalidade |
|---|---|
| `ARCA_POSTOS` | IPs dos equipamentos remotos autorizados a abrir páginas além do totem. As páginas da equipe ainda exigem login. |
| `ARCA_HOST` | Nome do anfitrião correspondente ao DNS e ao certificado da unidade. |
| `ARCA_CERTIFICADO` | Caminho do certificado PKCS#12 com sua chave privada. |
| `ARCA_SENHA_CERTIFICADO` | Senha para abrir o certificado. |
| `ARCA_BACKUP` | Diretório externo com permissão de escrita e suporte a substituição atômica de arquivo. |
| `-Darca.porta=8080` | Propriedade Java para escolher a porta da aplicação. |
| `-Darca.dados=CAMINHO` | Propriedade Java para escolher a pasta da base. |

Para HTTPS, `Iniciar-Producao.bat` exige `ARCA_HOST`, `ARCA_CERTIFICADO`, `ARCA_SENHA_CERTIFICADO` e `ARCA_BACKUP`. Os dispositivos precisam confiar no certificado e conseguir resolver o nome configurado. O procedimento de instalação no Windows está em [OPERACAO.md](OPERACAO.md).

## Fluxo de atendimento

```mermaid
flowchart TD
    T[Paciente escolhe serviço e preferência] --> G[Senha G na fila do guichê]
    G --> R[Recepção chama a senha]
    R --> D{Fluxo do serviço}
    D -->|Administrativo| F[Concluído]
    D -->|Triagem e consulta| C[Triagem chama e classifica]
    C --> M[Senha F na fila da sala escolhida]
    M --> A[Médico chama e registra atendimento]
    A --> F
```

1. **Emissão.** O paciente escolhe a categoria, o serviço e as preferências. O totem exibe uma senha como `G-001`. Depois de cinco segundos, o recibo volta à seleção de serviços. O botão **Preciso de ajuda** envia um pedido à recepção.
2. **Guichê.** O atendente chama a próxima senha. O painel indica aonde o paciente deve ir. Um serviço configurado como **Concluir no guichê** termina ali. No fluxo clínico, a recepção registra a identificação e encaminha à triagem. Também existe cadastro direto no balcão quando o operador está livre e a fila de recepção está vazia.
3. **Triagem.** O profissional registra informações como alergias, condições relatadas, peso, altura e observações, escolhe o nível clínico e o consultório disponível. O encaminhamento gera uma senha médica como `F-001`, vinculada ao mesmo atendimento.
4. **Consultório.** O médico chama a próxima senha da própria sala, consulta os dados da triagem e registra a evolução. Pode salvar a anotação, concluir ou concluir e chamar o próximo paciente.
5. **Ausência e revisão.** O posto pode marcar ausência e devolver a senha à espera da mesma etapa. O retorno preserva a entrada original naquela fila. A recepção pode revisar a preferência de uma senha em espera e a triagem pode revisar o nível de uma senha que aguarda consulta. A revisão registra autor, motivo, valor anterior e novo valor.

### Estados internos

Os códigos de estado descrevem onde está um atendimento. Os prefixos impressos em `G-001` e `F-001` identificam as senhas exibidas. Assim, um paciente pode estar no estado `M` enquanto aguarda ser chamado pela senha `F-001`.

| Etapa | Em espera | Em atendimento | Ausente | Destino normal |
|---|---|---|---|---|
| Recepção | `G` | `R` | `XR` | `T` para triagem ou `F` para conclusão administrativa |
| Triagem | `T` | `C` | `XC` | `M` na sala escolhida |
| Consulta | `M` | `A` | `XA` | `F` para conclusão |

## Prioridade, aging e SLA

`Fila.lista` filtra os candidatos pela fase e pela sala, quando há consultório selecionado. Em seguida, aplica `Prioridade.ordem`. O comparador usa a preferência e o tempo decorrido desde a entrada na etapa, conservado mesmo após retorno de ausência.

| Preferência administrativa | Pontuação base |
|---|---:|
| Pessoa com 80 anos ou mais | 5 |
| Demais grupos cadastrados, incluindo 60-79, gestantes e PcD | 3 |
| Doador de sangue como maior preferência | 1 |
| Sem preferência | 0 |

Na recepção (`G`) e na triagem (`T`), a fórmula é `pontuação = 6 × preferência + minutos aguardados`. Ganha a maior pontuação; empates consideram classe administrativa, horário original e identificador. Esse envelhecimento temporal (*aging*) evita que uma fila administrativa comum fique permanentemente atrás de sucessivas chegadas preferenciais.

No consultório (`M`), `P1` e `P2` sempre permanecem antes das demais classificações. Para `P3`, `P5` e `P8` aplica-se aging com bases de 240, 120 e 0 pontos, respectivamente, mais um ponto por minuto de espera. A fila é separada por sala. Ainda pode existir espera longa quando há demanda clínica crítica contínua ou capacidade insuficiente; o sistema não garante automaticamente que toda meta será cumprida.

A tela do posto mostra a maior espera e quantas senhas ultrapassaram o SLA. Os limites usados no projeto são didáticos: guichê 30 min, triagem 20 min, consulta P1 5 min, P2 15 min, P3 60 min, P5 120 min e P8 240 min. Ao chamar um paciente, registra-se a duração da espera e se ultrapassou a meta. [Detalhes no relatório técnico](docs/RELATORIO_A3.md).

## Auditoria SQL

Cada transição de fase (`entrada`, `chamada`, `ausência`, `retorno` ou `conclusão`) gera um evento em `Auditoria.registrar`. Os eventos são persistidos junto com a base criptografada; em seguida, `Auditoria.exportar` escreve `logs.sql` no diretório de dados. O arquivo é regenerado no início e após alterações, de forma que uma falha temporária na exportação possa ser recuperada. O arquivo SQL não contém nome, CPF, telefone ou evolução clínica.

O repositório tem [`auditoria/schema.sql`](auditoria/schema.sql) e [`auditoria/logs.sql`](auditoria/logs.sql), com dados fictícios para avaliação. A exportação real fica em `%USERPROFILE%\.arca-hospital\logs.sql` e não deve ser enviada ao GitHub. Para consultar em SQLite, veja [os testes](docs/TESTES.md).

## Telas e permissões

| Caminho | Quem usa | Função |
|---|---|---|
| `/` | Anfitrião ou equipamento autorizado | Central de acesso. Em dispositivo restrito, encaminha para `/totem`. |
| `/totem` | Paciente | Categorias disponíveis e pedido de ajuda. |
| `/totem/consultas`, `/totem/exames` e outras categorias | Paciente | Escolha de um serviço ativo. |
| `/totem/preferencia/<id>` | Paciente | Seleção de preferências e confirmação da emissão. |
| `/recibo` e `/privacidade` | Paciente | Senha da sessão e informações sobre os dados utilizados. |
| `/painel` | Tela autorizada da sala de espera | Chamadas de guichê e consultório, destino e últimas chamadas. Atualiza a cada cinco segundos. |
| `/login` e `/posto` | Equipe | Login e área de trabalho conforme o perfil. |
| `/historico` | Equipe | Registros recentes das chamadas do próprio posto. |
| `/console` | Recepção | Catálogo, emissão, pagamento, alterações e situação do backup. |
| `/equipe` | Responsável pela gestão | Cadastro, sala, especialidade e disponibilidade dos médicos. |
| `POST /acao` | Navegador | Recebe formulários, verifica a sessão e aplica as permissões da ação. |
| `POST /rede` | Postos autenticados | Descoberta e sinalização dos canais WebRTC. |

A primeira instalação cria `funcionario123` para a recepção responsável, `triagem01` para a triagem e `medico01` e `medico02` para os consultórios. As senhas iniciais são geradas na instalação. A conta responsável cria ou suspende operadores individuais e gerencia os médicos. Cada operador pode alterar sua própria senha. No painel público aparecem senha e destino; os dados da ficha ficam na área autenticada.

## Serviços e pagamento

No **Console de serviços**, a recepção cadastra o nome, a categoria, o fluxo e a situação de cada serviço. Alterar a situação para **Suspenso** bloqueia novas emissões, inclusive em formulários de totem abertos antes da alteração. A opção **Emissão suspensa** aplica esse bloqueio a todo o catálogo. As senhas já emitidas seguem disponíveis para chamada.

Por exemplo, cadastre **Entrega de documentos** em **Outros serviços** e selecione **Concluir no guichê**. O paciente recebe uma senha e a recepção pode encerrar o atendimento sem preencher a ficha clínica. Para uma consulta, escolha **Triagem e consulta**. O registro guarda o nome e o fluxo solicitados no momento da emissão.

**Pagamento começa vazio.** Para habilitar os campos na ficha, abra **Console de serviços > Pagamento**, escreva uma forma por linha e salve. Forma e valor são registros opcionais. O projeto não processa cobranças nem utiliza uma API de pagamento.

## Comunicação entre postos

A fila continua centralizada no Java. O P2P atende aos **avisos operacionais** entre postos, como “Sala disponível” e “Solicito apoio da recepção”.

- **Navegadores.** A página `/posto` carrega `postos.js`. Cada aba autenticada anuncia a presença em `/rede`. O identificador menor inicia a negociação para evitar duas ofertas simultâneas. O servidor encaminha oferta e resposta, e os navegadores abrem um `RTCDataChannel` para enviar os avisos. O código utiliza candidatos locais, sem servidor externo de STUN ou TURN. A rede precisa permitir a comunicação direta entre os equipamentos.
- **Postos Java.** O modo opcional é ativado com `-Darca.posto=NomeDoPosto`. Usa broadcast UDP na porta `45454` para encontrar pares e TCP na porta `45455` para entregar o aviso e receber confirmação. Essa opção pertence à comunicação entre instâncias Java. Para compartilhar uma fila de atendimento, os navegadores da unidade devem acessar o mesmo anfitrião.

## Gravação e concorrência

`Base.java` mantém os dados em `Properties` e grava a base com AES-GCM. Contas, serviços e senhas de atendimento usam a mesma base. As senhas de login são representadas por hashes derivados com PBKDF2 e sal individual. O arquivo `servidor.lock` impede duas instâncias de usarem simultaneamente a mesma pasta de dados.

Ao alterar uma ficha, `Base.alterar` executa a operação sobre uma cópia dos dados, grava o novo conteúdo em arquivo temporário e substitui o arquivo principal de forma atômica. Só então publica a nova versão em memória. As alterações passam pelo mesmo bloqueio. Assim, quando dois guichês chamam ao mesmo tempo, a segunda operação consulta a fila já atualizada pela primeira.

Os formulários carregam um token da sessão. Operações sobre uma ficha também verificam seu identificador e sua revisão. Se outra aba já atualizou a senha, o servidor rejeita o formulário antigo e orienta o usuário a reabrir o posto. Falhas inesperadas recebem uma referência para consulta no log local.

## Turnos, backup e recuperação

| Situação | O que executar | Resultado |
|---|---|---|
| Início de um novo turno | `Iniciar.bat` ou `Iniciar-Producao.bat` | Com movimento anterior, arquiva a base do turno e limpa os registros da fila, os contadores e o pedido de ajuda. Mantém usuários, serviços e configurações. |
| Queda ou interrupção do servidor | `Retomar.bat` | Continua o turno gravado, inclusive o atendimento em andamento. |
| Novo turno aberto por engano, ainda sem movimento | Fechar o servidor e executar `Retomar.bat` | Recupera os registros da fila do último turno arquivado. Se já houve emissão ou pedido de ajuda, retoma o turno atual. |
| Recuperar um turno mais antigo ou outra instalação | `--restaurar` com a cópia e a chave correspondente | Valida a base e restaura em um diretório novo. |

### Arquivos gerados durante o uso

| Arquivo na pasta de dados | Conteúdo |
|---|---|
| `fila.enc` | Estado atual criptografado. |
| `fila.anterior.enc` | Versão imediatamente anterior à última gravação. |
| `turnos/turno-*.enc` | Base arquivada na abertura de um novo turno com movimento anterior. |
| `chave.local` | Chave da instalação usada para ler a base e as cópias. |
| `acessos-iniciais.txt` | Credenciais entregues na primeira instalação. |
| `servidor.lock` e `erros.log` | Trava da base e referências de falhas, respectivamente. |
| `logs.sql` | Projeção SQL reconstruível da auditoria do turno corrente (não publicar). |

Com `ARCA_BACKUP` configurada, o sistema copia a base atual na inicialização e a cada cinco minutos. Cada dia usa um arquivo `fila-AAAA-MM-DD.enc`. Preserve a chave separadamente e inclua os arquivos de `turnos` na rotina de cópias da unidade. A base, a chave, as credenciais, os certificados e as cópias **devem ficar fora do repositório Git**.

Exemplo de recuperação no PowerShell, a partir da pasta do JAR:

```powershell
java -jar ARca.jar --restaurar 'X:\backup\fila-2026-11-20.enc' 'Y:\cofre\chave.local' 'C:\ARca\restaurado'
java '-Darca.dados=C:\ARca\restaurado' -jar ARca.jar --retomar
```

O primeiro comando exige um destino que ainda não exista. Para executar o segundo na mesma porta, encerre a instância anterior. `--retomar` abre a fila recuperada sem iniciar um novo turno.

## Mapa dos arquivos

Os caminhos abaixo partem da pasta que contém o JAR. Ao publicar o projeto, coloque este README nessa mesma pasta para manter os links relativos.

| Arquivo | Responsabilidade |
|---|---|
| [ARca.jar](ARca.jar) | Aplicação compilada com as classes Java e os recursos da interface. |
| [Iniciar.bat](Iniciar.bat) | Inicia um novo turno e abre o navegador no Windows. |
| [Retomar.bat](Retomar.bat) | Inicia com `--retomar` e reutiliza a configuração de produção quando indicada no ambiente. |
| [Iniciar-Producao.bat](Iniciar-Producao.bat) | Confere as variáveis exigidas para HTTPS e backup antes de executar o JAR. |
| [OPERACAO.md](OPERACAO.md) | Procedimentos de instalação, operação no Windows, cópias e recuperação. |
| [src/Arca.java](src/Arca.java) | Ponto de entrada. Inicializa a aplicação, recebe requisições, valida formulários e encaminha ações. |
| [src/Base.java](src/Base.java) | Leitura, criptografia, exclusão mútua, gravação atômica, arquivo de turno e retomada. |
| [src/Acesso.java](src/Acesso.java) | Contas iniciais, hashes, autenticação, sessões e limitação de tentativas de login. |
| [src/Fila.java](src/Fila.java) | Emissão, busca de candidatos, chamada, validação dos dados da ficha e mudança de etapa. |
| [SystemPriority/Prioridade.java](SystemPriority/Prioridade.java) | Classes, pontuações e comparador com aging da próxima senha. |
| [src/Sla.java](src/Sla.java) | Calcula espera, limites e violação de SLA. |
| [src/Auditoria.java](src/Auditoria.java) | Registra transições e exporta auditoria executável em SQL. |
| [src/Atendimento.java](src/Atendimento.java) | Ações da equipe sobre a senha, incluindo reclassificação, ausência, retorno, pausa e conclusão. |
| [src/Catalogo.java](src/Catalogo.java) | Cadastro de serviços, categorias, fluxos, suspensão, revisão do catálogo e console da recepção. |
| [src/Pagamento.java](src/Pagamento.java) | Configuração das formas de pagamento e geração dos campos opcionais. |
| [src/Equipe.java](src/Equipe.java) | Médicos, especialidades, consultórios e disponibilidade. |
| [src/Operadores.java](src/Operadores.java) | Perfis de recepção e triagem, contas individuais e destino exibido no painel. |
| [src/Telas.java](src/Telas.java) | HTML da central, login, posto, ficha, recibo e histórico. |
| [src/Publico.java](src/Publico.java) | Categorias e navegação do totem, seleção do serviço e painel público. |
| [src/Totem.java](src/Totem.java) | Decide quais rotas um dispositivo restrito pode acessar. |
| [src/Postos.java](src/Postos.java) | Presença dos navegadores e troca de sinalização para WebRTC. |
| [src/RedeJava.java](src/RedeJava.java) | Integra o modo opcional de comunicação Java à página do posto. |
| [src/Instalacao.java](src/Instalacao.java) | HTTP/HTTPS, cópia externa agendada, estado do backup e comando de restauração. |
| [Server/Machines.java](Server/Machines.java) | Identificação e validação do nome de um posto Java. |
| [Server/config.java](Server/config.java) | Descoberta UDP, entrega TCP e comandos do modo P2P Java. |
| [assets/postos.js](assets/postos.js) | Gerencia conexões WebRTC, destinos, reconexão e avisos no navegador. |
| [assets/estilo.css](assets/estilo.css) | Layout e estilos do totem, do painel e das telas da equipe. |
| [assets/arca.jpg](assets/arca.jpg) e [assets/categorias.png](assets/categorias.png) | Marca do sistema e ícones das categorias. |
| [Testar-A3.bat](Testar-A3.bat) e [tests/TesteA3.java](tests/TesteA3.java) | Executam testes automáticos de prioridade, SLA e auditoria. |
| [docs/RELATORIO_A3.md](docs/RELATORIO_A3.md) e [docs/MODELAGEM_UML.md](docs/MODELAGEM_UML.md) | Relatório técnico, UML e dicionário de métodos. |
| [auditoria/schema.sql](auditoria/schema.sql) e [auditoria/logs.sql](auditoria/logs.sql) | Modelo SQL e eventos fictícios para demonstração. |

## Compilar a partir do código

Para executar a versão entregue, utilize o JAR incluído. Para gerar outro JAR a partir dos fontes, use um **JDK 17 ou superior** com `javac` e `jar` disponíveis. No PowerShell, execute o bloco na pasta que contém `src`, `Server`, `SystemPriority` e `assets`. A saída fica em uma pasta temporária nova, preservando o JAR entregue.

```powershell
$saida = Join-Path $env:TEMP ('arca-build-' + [guid]::NewGuid())
$classes = Join-Path $saida 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$fontes = (Get-ChildItem -Path src,Server,SystemPriority -Filter '*.java' -Recurse).FullName
javac --release 17 -encoding UTF-8 -d $classes $fontes
if ($LASTEXITCODE -ne 0) { throw 'Falha na compilação.' }
$jarArca = Join-Path $saida 'ARca.jar'
jar --create --file $jarArca --main-class Arca -C $classes . -C assets .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao gerar o JAR.' }
Write-Output $jarArca
```

O argumento `-C assets .` coloca imagens, CSS e JavaScript na raiz do JAR. `Arca.recurso` procura esses arquivos nesse local ao iniciar.

## Roteiro de demonstração

| Passo | Ação | O que observar |
|---|---|---|
| 1 | Abra um novo turno de teste, o tablet em `/totem` e uma tela autorizada em `/painel`. | O painel aguarda a primeira chamada. O tablet abre direto nas categorias. |
| 2 | Emita duas senhas do mesmo serviço, primeiro uma comum e depois uma de 80+. | As senhas seguem a sequência de emissão. Sem espera acumulada suficiente para aging, a recepção recebe primeiro a de maior preferência. |
| 3 | Com uma conta de recepção, chame, preencha a ficha com dados fictícios e encaminhe. | A senha deixa o guichê e passa para a fila da triagem. |
| 4 | Entre como triagem, chame, selecione um nível e uma sala. Entre como médico dessa sala e chame. | A senha médica aparece no painel com o consultório de destino. |
| 5 | No console, suspenda o serviço e depois reative. | A emissão acompanha o estado do catálogo. As senhas anteriores continuam acessíveis. |
| 6 | Feche o processo durante um atendimento e abra `Retomar.bat`. | O mesmo atendimento continua associado ao posto. Depois abra um novo turno e confira o arquivo em `turnos`. |

Para acompanhar uma chamada no código, siga a ação `chamar` de `Arca.acao` para `Atendimento.executar`, depois `Fila.chamar`, `Fila.lista` e `Prioridade.ordem`. Em seguida, observe `Fila.etapa` registrar a mudança e `Base.alterar` persistir o resultado. Esse caminho liga o botão do atendente à ordem da fila e ao painel que o paciente vê.

### Demonstração da A3

Execute `Testar-A3.bat` para exibir 10 verificações automáticas de aging, SLA, prioridade protegida e SQL, além da ordenação de 3.000 senhas sintéticas. Para demonstrar SQL, utilize `auditoria/logs.sql` com `auditoria/schema.sql` em SQLite. Os arquivos `docs/RELATORIO_A3.md` e `docs/MODELAGEM_UML.md` contêm o relatório e os diagramas exigidos pelo manual.

## Diagnóstico e limites

| Sintoma | O que verificar |
|---|---|
| O tablet não abre o totem | Use o IP do anfitrião, confira a porta, a rede local e a permissão de entrada no firewall do Windows. `127.0.0.1` no tablet aponta para o próprio tablet. |
| O PC da recepção abre só o totem | Confira seu IP em `ARCA_POSTOS` no ambiente do servidor. Reinicie com retomada para aplicar a variável durante o turno. |
| A fila parece vazia depois de reiniciar | Confira a conta do Windows, a pasta de dados e se foi usado **Iniciar** ou **Retomar**. |
| A fila funciona, mas os avisos P2P não chegam | Abra `/posto` com duas sessões autenticadas e confira se a rede permite comunicação direta entre equipamentos. |
| O backup externo falha | Confira o status no console, as permissões da conta do servidor, o espaço no destino e o suporte a substituição atômica. |

A instalação mantém uma base por unidade e depende do anfitrião para emitir e chamar senhas. O limite atual é **16 MiB de dados serializados por base**. Cada alteração regrava a base ativa, e os arquivos dos turnos arquivados ocupam espaço adicional no disco. A operação contínua exige acompanhar esse crescimento, definir a retenção dos arquivos e testar a recuperação em outro computador.
