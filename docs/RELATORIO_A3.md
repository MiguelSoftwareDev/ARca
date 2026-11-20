# Relatorio tecnico A3 - ARca

## Problema e cenario

Uma unidade hospitalar precisa emitir senhas em totens, organizar a recepcao, encaminhar pacientes para triagem e permitir chamadas por consultorio. A fila estritamente por ordem de chegada ignora preferencias e classificacoes de risco. A fila estritamente por prioridade pode provocar *starvation*, deixando casos de menor prioridade esperando enquanto chegam novos casos mais urgentes.

O ARca demonstra uma abordagem de filas de prioridade em Java 17, com uma base central para os postos e interfaces web. Trata-se de um prototipo academico: as regras de prioridade clinica e os SLAs deste documento sao parametros de simulacao, nao um protocolo assistencial validado.

## Objetivos

- Aplicar ordenacao por prioridade em um contexto verificavel.
- Incorporar tempo de espera a selecao do proximo atendimento.
- Visualizar SLAs por fase e registrar violacoes.
- Registrar insercoes e transicoes com exportacao SQL reproduzivel.
- Separar responsabilidades de dominio, interface, acesso, persistencia e comunicacao.

## Regras de negocio e transicoes

- Recepcao: `G` (aguarda) -> `R` (em atendimento). Pode concluir em `F` ou encaminhar a `T` (aguarda triagem).
- Triagem: `T` -> `C` -> `M` (aguarda consulta). A triagem registra `P1`, `P2`, `P3`, `P5` ou `P8` e define a sala.
- Consulta: `M` -> `A` -> `F`. A fila medica seleciona somente os candidatos da sala do profissional.
- Ausencia: `R` -> `XR`, `C` -> `XC`, `A` -> `XA`. O retorno a fila conserva o primeiro horario de entrada na etapa.
- Preferencias administrativas: 80+ (5 pontos base), outras preferencias (3), doador de sangue isoladamente (1), sem preferencia (0). Condicoes acumuladas usam o maior valor.
- Dentro da mesma pontuacao e tempo, prevalece a entrada anterior na etapa; depois, o ID numerico.

## Politica de prioridade e justica

### Recepcao e triagem

A funcao `Prioridade.ordem` calcula uma pontuacao dinamica:

```text
pontuacao = 6 * classe_administrativa + minutos_aguardados
```

O candidato com maior pontuacao e chamado primeiro. Portanto, um paciente comum aguardando 31 minutos supera um paciente 80+ que acabou de entrar (31 > 30). Essa simulacao permite demonstrar envelhecimento (*aging*) sem depender do horario de registro do sistema.

O tempo de espera usa `entradaG` ou `entradaT`, conservado na mesma etapa mesmo apos ausencia e retorno. Empates consideram classe, instante original e identificador.

### Consultorio

As classificacoes `P1` e `P2` sao protegidas e passam antes de `P3`, `P5` e `P8`, independentemente do tempo. Dentro de uma mesma classe critica, utiliza-se a preferencia administrativa e a ordem de entrada.

Para `P3`, `P5` e `P8`, o valor e:

```text
P3: 240 + minutos_aguardados
P5: 120 + minutos_aguardados
P8:   0 + minutos_aguardados
```

Esse envelhecimento reduz a probabilidade de postergacao ilimitada em atendimento nao emergencial. A segregacao das filas por sala e a capacidade operacional limitada podem continuar produzindo espera excessiva, e uma entrada constante de casos criticos pode postergar outros pacientes. Para uso clinico real seria obrigatoria revisao assistencial e supervisao da reclassificacao.

### Complexidade

`Fila.lista` percorre os `N` registros do turno para filtrar os candidatos, aplica o comparador e ordena os `K` selecionados: aproximadamente `O(N + K log K)` por consulta. O banco serializado e regravado a cada alteracao, portanto o tempo de gravacao cresce com o volume de dados. O prototipo nao tem indice SQL transacional como banco primario.

## SLA e indicadores

| Etapa | Limite simulado |
|---|---:|
| Recepcao G | 30 min |
| Triagem T | 20 min |
| Consulta P1 | 5 min |
| Consulta P2 | 15 min |
| Consulta P3 | 60 min |
| Consulta P5 | 120 min |
| Consulta P8 | 240 min |

`Sla.minutos` compara o instante atual com a entrada da fase. `Sla.vencido` verifica se o tempo atingiu o limite. A area autenticada mostra a maior espera, a quantidade de pacientes acima do SLA e o valor atual de espera/limite em cada senha.

A transicao de uma fase de espera para atendimento grava `espera_min`, `limite_sla_min` e `sla_vencido` no evento de auditoria. Esses limites sao metas didaticas e **nao garantias de atendimento**. Para estudos com cenarios reais, devem ser substituidos por parametros institucionais.

## Auditoria e persistencia

`Fila.etapa` registra cada transicao em `Auditoria.registrar`. Os eventos ficam no mesmo `Properties` em memoria que as senhas. `Base.alterar` grava a nova versao completa da base com AES-GCM em `fila.enc` antes de publicar a versao em memoria. A partir da base persistida, `Auditoria.exportar` recria `logs.sql` por substituicao atomica. Se a exportacao falhar, os eventos permanecem na base criptografada e a exportacao e refeita na proxima alteracao ou reinicializacao.

O SQL nao inclui nome, CPF, telefone ou conteudo clinico. Registra identificador numerico da senha, horarios de transicao, etapas e tempos de SLA. `auditoria/schema.sql` define a tabela; `auditoria/logs.sql` e um exemplo ficticio; o arquivo real fica em `%USERPROFILE%\\.arca-hospital\\logs.sql` na configuracao padrao.

**Limite:** a exportacao SQL e uma projecao de auditoria a partir do estado serializado, e nao uma transacao ACID de dois sistemas de armazenamento. A consistencia do SQL pode ficar temporariamente atrasada se sua escrita falhar. Na aplicacao, a base principal e a fonte de verdade.

## Orientacao a objetos

`Arca` centraliza rotas HTTP e chama os servicos; `Atendimento` gerencia a transicao da equipe; `Fila` encapsula operacoes de senhas; `Prioridade` gera comparadores; `Sla` calcula tempos; `Base` executa persistencia; `Auditoria` registra a trilha; `Acesso` valida sessoes. Nao ha heranca entre `Fila` e `Prioridade`. Existe dependencia de uso, com metodos estaticos. O diagrama em `MODELAGEM_UML.md` mostra essas relacoes.

## Limites operacionais

- Ambiente demonstrativo, servidor unico, Java 17+, navegador na rede local.
- Regras clinicas e politicas de prioridade sujeitas a validacao da unidade.
- A fila nao e distribuida; avisos P2P nao substituem o servidor central.
- O armazenamento principal possui limite documentado de 16 MiB serializados por turno.
- Crescimento historico, disponibilidade do servidor e seguranca em rede precisam de validacao antes de implantacao real.

## Roteiro de apresentacao de 20 minutos

1. **3 min**: problema, criterios de prioridade e riscos de starvation.
2. **7 min**: emitir senhas, mostrar aging e prioridades protegidas, observar indicadores SLA, gerar `logs.sql` e consultar com SQLite, executar testes automatizados.
3. **10 min**: cada integrante explica classes, polimorfismo quando presente, encapsulamento, composicao/uso, estrutura de dados e complexidade, incluindo limitacoes conhecidas.
