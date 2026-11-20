# ARca | Instalação e operação

## Abertura do turno

Iniciar.bat (ou Iniciar-Producao.bat) arquiva a fila anterior em %USERPROFILE%\.arca-hospital\turnos antes de zerar senhas, chamadas e guichês. As contas, os serviços e os ajustes ficam na base. Abrir ou atualizar uma página no navegador mantém o turno atual.

Após uma interrupção, execute Retomar.bat para continuar a fila gravada. Se já abriu um turno vazio por engano, feche o servidor e execute Retomar.bat antes de emitir outra senha ou registrar um pedido de ajuda. Se já houve movimento, Retomar continua o turno atual. Turnos anteriores podem ser recuperados em outra pasta pelo comando de restauração abaixo. Guarde os arquivos de turnos e a chave no backup da unidade.

## Tablet e postos na rede

Abra o endereço exibido no anfitrião, com /totem no final, no navegador do tablet. Por padrão qualquer dispositivo remoto abre somente o totem, inclusive em modo desktop. Para autorizar um computador adicional da equipe ou uma TV de painel, reserve seu IP na rede e inclua-o na variável ARCA_POSTOS do servidor antes de iniciar, por exemplo 192.168.1.20,192.168.1.21. Mantenha o tablet fora dessa lista. O computador anfitrião acessa a equipe pelo endereço de loopback. Com HTTPS, use o nome do certificado e inclua o IP do anfitrião na lista se necessário.

## Primeiro acesso

Extraia o ZIP em um PC Windows com Java 17 ou superior. Execute Iniciar.bat para avaliação com dados fictícios. A janela informa o endereço que os dispositivos na mesma rede devem abrir. Mantenha apenas uma instância para a unidade. Cada dispositivo usa o navegador. A primeira execução cria as credenciais em %USERPROFILE%\.arca-hospital\acessos-iniciais.txt. Em uma base existente, valem as contas já cadastradas. Entregue as senhas individualmente, altere-as no posto e remova a folha inicial após a entrega.

## Console do atendente

Em Acesso da equipe, abra Console de serviços. Adicione um serviço, defina em qual categoria do totem ele aparece e escolha o destino após a recepção. Em Concluir no guichê, a senha emitida pelo totem pode ser concluída sem ficha de identificação ou dados clínicos. Triagem e consulta segue o fluxo completo. O nível clínico é atribuído por um profissional.

Suspenda um serviço para interromper novas emissões desse item. Para interromper todas, mude Emissão para Suspensa. A operação pode continuar chamando e concluindo as senhas anteriores. O nome e o fluxo solicitados ficam registrados na senha. No atendimento clínico, a recepção também pode selecionar expressamente outro serviço ativo. Para reabrir, volte a Ativo ou Aberta. Se outro operador salvar primeiro, atualize o console antes de reenviar.

A conta responsável funcionario123 cria operadores individuais de recepção e triagem. Informe um destino de chamada reconhecível no painel, como Guichê 02. As contas de recepção podem operar o catálogo. O console identifica o autor e a data das alterações e mostra as 20 mais recentes. Cada pessoa pode alterar a própria senha no posto. Os logins médicos são gerenciados em Gerenciar médicos.

## HTTPS e operação contínua no Windows

Reserve um endereço para o PC anfitrião. Configure no DNS da unidade um nome acessível pelos dispositivos e obtenha um certificado PKCS#12 com chave privada, cadeia completa e esse nome no campo SAN. Os aparelhos precisam confiar na autoridade que o emitiu. Restrinja os arquivos da instalação, da chave e do certificado à conta de operação e à equipe responsável.

Configure estas variáveis no ambiente da conta que iniciará o programa. Os valores abaixo são exemplos.

| Variável | Valor esperado |
|---|---|
| ARCA_HOST | Nome no certificado e no DNS, por exemplo fila.clinica.example |
| ARCA_CERTIFICADO | Caminho completo do arquivo .p12 |
| ARCA_SENHA_CERTIFICADO | Senha do arquivo .p12 |
| ARCA_BACKUP | Pasta gravável em outro equipamento ou volume protegido, preferencialmente um caminho UNC |

Execute Iniciar-Producao.bat e acesse https://NOME-DO-HOST:8080. Esta execução exige as quatro configurações. Uma falha na leitura do certificado ou na cópia inicial impede a inicialização. No firewall privado permita o acesso à porta da aplicação a partir das redes da unidade. Teste primeiro o login e depois a troca de avisos entre dois postos. O canal direto requer que a rede permita comunicação entre clientes. O painel e a fila usam a conexão com o anfitrião.

Para iniciar automaticamente, crie uma tarefa no Agendador de Tarefas do Windows que execute Iniciar-Producao.bat com o argumento --retomar ao iniciar o computador, com a mesma conta de operação, mesmo quando ela estiver desconectada. Configure reinício em caso de falha e selecione a opção de não iniciar outra instância. Valide o acesso após reiniciar o Windows. Mudanças na conta do Windows alteram a pasta padrão da base.

## Backup e recuperação

O programa copia o banco criptografado na inicialização e a cada cinco minutos. Cada dia usa um arquivo fila-AAAA-MM-DD.enc, substituído atomicamente pela cópia mais recente daquele dia. Veja a hora da última cópia no console. A pasta de destino deve suportar renomeação atômica. Defina com a unidade a retenção e o espaço para essas cópias. Guarde uma cópia de chave.local em local separado, com acesso restrito. Para abrir um backup, a chave deve ser a da instalação que o gerou.

Para restaurar, use a cópia e a chave em um novo diretório. O comando confere a integridade e encerra sem alterar a base em operação.

    java -jar ARca.jar --restaurar "X:\backup\fila-AAAA-MM-DD.enc" "Y:\cofre\chave.local" "C:\ARca\restaurado"

Para iniciar a base restaurada com as configurações HTTPS já carregadas, encerre o processo anterior e execute:

    java "-Darca.dados=C:\ARca\restaurado" -jar ARca.jar --retomar

Confirme o acesso de um operador, o catálogo e a última senha conhecida. Documente a hora da cópia e reconcilie com a recepção as senhas emitidas depois dela. Para atualizar o aplicativo, reserve uma janela, faça uma cópia da base e da chave, encerre a instância, substitua o pacote e abra com o mesmo diretório de dados. Preserve o pacote anterior e a cópia da base anterior para reversão.

## Alcance da versão

A instalação atende uma unidade por base. O banco local regrava um arquivo criptografado a cada alteração e comporta até 16 MiB de dados serializados. O console exibe o tamanho do arquivo criptografado como referência. Atingir o limite interrompe novas gravações. Avalie crescimento e latência com o volume da unidade antes de assumir prazo de operação. O pacote não possui arquivamento automático nem alta disponibilidade.

Para aceitar a instalação, execute no Android e no Windows da unidade a emissão simultânea, a suspensão de um serviço com senhas pendentes, a queda e a volta do Wi-Fi, os avisos entre os postos e a recuperação do backup em outro computador. Para o fluxo clínico, valide o protocolo de prioridade, o uso dos registros e as permissões com o responsável da clínica. As formas de pagamento começam vazias. Configure-as em Console de serviços > Pagamento, uma por linha.
