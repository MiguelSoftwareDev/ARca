# Testes e demonstracao A3

## Rodar testes unitarios em Windows

Abra o Prompt de Comando na pasta do ARca e execute:

```bat
Testar-A3.bat
```

Requer JDK 17+. Os testes compilam os fontes em pasta temporaria e verificam: aging administrativo, metas de SLA, prioridade P1/P2 protegida, aging de P3/P5/P8, registro de transicao, exportacao SQL sem login de funcionario e ordenacao de 3.000 senhas sem duplicatas.

## Demonstração de fairness

- Insira na fila do guiche uma senha comum com horario de entrada 45 min antes do momento atual, e uma senha 80+ recem-criada. O comparador seleciona a senha comum devido ao aging.
- No consultorio, um P8 com 260 min supera um P3 recem-chegado. Se houver P1 ou P2, o caso critico passa primeiro.
- Essas situacoes sao reproduzidas automaticamente pelo teste sem alterar o relogio do computador.

## Executar o SQL no SQLite

O arquivo `auditoria/logs.sql` e uma amostra ficticia. O ARca gera um `logs.sql` atualizado no seu diretorio de dados. Exemplo:

```powershell
sqlite3 arca-a3.db ".read auditoria/schema.sql"
sqlite3 arca-a3.db ".read auditoria/logs.sql"
sqlite3 arca-a3.db "SELECT id_evento, atendimento_id, etapa_origem, etapa_destino, espera_min, sla_vencido FROM eventos_fila ORDER BY id_evento;"
```

Para utilizar eventos reais de teste, substitua o segundo comando por `.read` com o caminho completo do `logs.sql` gerado. Nao publique eventos reais ou copias da base no GitHub.

## Teste de volume

O `TesteCargaA3.java` fornece uma medida local de filtragem e ordenacao de 3.000 senhas. Ainda nao e um benchmark de chamadas HTTP concorrentes ou de persistencia; o manual tambem pede demonstracao de teste de estresse ao vivo. Para a apresentacao, pode-se gerar diversas senhas com um roteiro de requisicoes autenticadas e medir tempos e contagem de espera. Documente numero de senhas, ambiente e resultado; nao afirme capacidade de producao sem esses numeros.
