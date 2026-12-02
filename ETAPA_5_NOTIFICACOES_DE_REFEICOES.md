# Notificações de refeições e aceite de convites

O paciente recebe lembretes das refeições do próprio plano publicado. A opção
**Perfil → Notificações** passa a ser salva por conta no PostgreSQL e no aparelho.
Desativá-la cancela os alarmes e os avisos de refeições daquele aparelho imediatamente;
reativá-la agenda as próximas refeições, sem enviar avisos de horários já passados.
O nutricionista recebe somente **Convite aceito**, com o nome do paciente que
aceitou seu convite. A mesma opção no perfil dele controla esses avisos. Convites
pendentes, recusas, cancelamentos e alterações no plano não geram avisos para ele.

O layout das telas foi preservado. Os únicos diálogos novos orientam sobre as
permissões que o Android exige para exibir notificações e agendar alarmes precisos.

## Iniciar e instalar

Requisitos: Android 8 ou posterior, Java/Android SDK e PostgreSQL conforme o
[README de inicialização](README_INICIALIZACAO.md). Para testar no emulador,
execute na raiz do projeto:

```powershell
.\testar.cmd api
.\testar.cmd app
```

Para instalar no celular físico e depois retirar o cabo:

```powershell
.\testar.cmd api -Rede
.\testar.cmd app -Rede -Celular
```

Mantenha o computador ligado, a API iniciada e o celular na mesma rede para login
e sincronização das alterações do plano e dos aceites. O banco continua acessível apenas pelo
computador. Consulte o guia de inicialização para depuração USB, escolha do
dispositivo, IP e firewall. Não é necessário um comando adicional para os alarmes:
o próprio aplicativo os agenda após entrar e consultar o plano.

## Permissões no celular

1. Entre com uma conta de paciente ou nutricionista. No Android 13 ou posterior, aceite a solicitação
   de **Notificações**.
2. **Somente para o paciente:** no Android 12 ou posterior, quando o aplicativo oferecer, abra **Alarmes e
   lembretes** e permita ao Link Health agendar alarmes exatos. Volte ao aplicativo.
3. Para conferir manualmente: **Configurações do Android → Aplicativos → Link Health
   → Notificações**. Ative as notificações e o canal **Lembretes de refeições** para
   o paciente ou **Aceites de convites** para o nutricionista.
   **Alarmes e lembretes** costuma ficar em **Acesso especial a apps** ou nas
   informações do aplicativo; o caminho varia conforme o fabricante.
4. Confira também **Perfil → Notificações** dentro do Link Health. A preferência da
   conta e a permissão do Android são controles diferentes: ambos precisam permitir
   o aviso. Se o Android bloqueou o canal, desligue e ligue a opção do perfil para
   abrir a orientação de permissões.

Se a permissão de alarmes exatos for recusada, o app usa o agendamento que o
Android permite, com possível atraso. Se a permissão de notificações for recusada,
o app não exibe os avisos. Esses requisitos seguem a documentação oficial de
[permissão de notificações](https://developer.android.com/develop/ui/compose/notifications/notification-permission)
e [alarmes do Android](https://developer.android.com/develop/background-work/services/alarms).

## Roteiro para testar com duas contas

1. Vincule um paciente a um nutricionista. Pelo nutricionista, salve uma refeição
   para alguns minutos à frente. Use o horário de Brasília/São Paulo.
2. Entre como paciente, abra **Meu plano alimentar** e confira o nome e o horário.
   Deixe **Perfil → Notificações** ativado e confira as permissões acima.
3. Volte para a tela inicial do celular, sem forçar a parada do aplicativo. Espere
   o horário. Deve aparecer **Hora da sua refeição**, com nome e horário da refeição.
   Tocar no aviso abre o plano alimentar.
4. Cadastre outra refeição futura. Sincronize abrindo o plano do paciente, desligue
   as notificações no perfil e feche o app. O aviso não deve chegar. Reabra: a opção
   deve continuar desligada. Ligue-a e teste uma próxima refeição.
5. Pelo nutricionista, altere um horário, inclua uma refeição e exclua outra.
   Abra novamente o plano do paciente para sincronizar imediatamente. O horário
   antigo e a refeição excluída não devem gerar avisos; o novo horário e a nova
   refeição devem funcionar.
6. Saia da conta. Os alarmes e avisos de refeições devem ser cancelados. Entre com
   outro paciente, com um plano diferente: ele só deve receber os próprios lembretes.
7. Entre como nutricionista, altere a opção, feche e reabra o app: a preferência
   deve permanecer. Ele não recebe lembretes de refeições.

## Testar o aviso de aceite do nutricionista

1. Use duas contas, de preferência em dois aparelhos/emuladores para manter ambas
   conectadas. O paciente deve estar disponível para receber o convite.
2. No nutricionista, deixe **Perfil → Notificações** ligado e permita o canal
   **Aceites de convites** no Android. Não é necessário permitir alarmes exatos
   para esse perfil.
3. Envie o convite. Enquanto ele estiver pendente, não deve aparecer um aviso de
   aceite. Pelo paciente, aceite o convite.
4. Mantendo o app do nutricionista aberto, aguarde a consulta automática, feita a
   cada 30 segundos enquanto uma tela está ativa, ou reabra o app para consultar.
   Deve aparecer **Convite aceito**, seguido do nome do paciente. Tocar no aviso
   abre a lista de pacientes do nutricionista.
5. Reabra ou atualize novamente: o mesmo aceite não deve produzir outro aviso.
   Sair da conta cancela os avisos visíveis; eles não reaparecem em outra conta.
6. Desative a opção no perfil do nutricionista, espere a preferência sincronizar
   com a API e repita com outro paciente disponível. O aceite continua criando o
   vínculo, mas não deve gerar notificação. Ative novamente e teste um novo convite.
7. Se o Android bloquear notificações, mas a opção do perfil continuar ligada, o
   aceite fica pendente no servidor. Permita as notificações, volte ao app e aguarde
   a consulta. Esse comportamento também foi testado no emulador.

Com um só aparelho, aceite como paciente e depois entre como nutricionista. O aviso
fica salvo para o destinatário; não depende de manter a tela dele aberta no momento
do aceite. Convites aceitos antes desta atualização não geram avisos retroativos.

## Como funciona e limites

- O servidor fornece somente as refeições do plano publicado e do vínculo ativo
  do paciente autenticado. Rascunhos, planos antigos e registros avulsos do diário
  não geram lembretes. A preferência é alterada somente pelo titular autenticado.
- A migração Flyway **V17** cria `notification_preferences`; não reescreve as
  tabelas anteriores. Contas sem uma preferência salva começam com a opção ligada,
  como a configuração anteriormente exibida na tela.
- A migração **V18** acrescenta `invitation_acceptance_notices`, sem alterar os
  vínculos existentes. O aviso é salvo na mesma transação que aceita o convite,
  com unicidade por convite. Se o armazenamento do aviso falhar, o aceite também
  é revertido e pode ser tentado novamente, preservando a consistência.
- Somente o nutricionista destinatário consulta e confirma seus avisos. O app
  mantém um comprovante por conta/servidor e confirma o consumo na API. Reconsultas,
  reaberturas e novas tentativas de confirmação não repetem o aviso. Desligar a
  preferência cancela os avisos locais e descarta os aceites pendentes ao sincronizar;
  aceites novos enquanto a preferência estiver desligada no servidor são consumidos
  sem notificar. Ligar novamente permite os próximos aceites.
- O Android mantém um alarme para o próximo horário. Refeições diferentes no mesmo
  horário são entregues juntas pelo alarme. Cada refeição pode produzir um aviso
  por dia, identificado pela conta, data e identificador lógico da refeição. Trocar
  somente o horário de uma refeição já avisada não gera um segundo aviso no mesmo dia.
- O cálculo usa **America/Sao_Paulo**, o mesmo fuso do diário do projeto, inclusive
  ao virar o dia ou mudar o fuso do aparelho. Os alarmes são recompostos após reiniciar
  o dispositivo, atualizar o APK ou alterar o relógio/permissão, quando o Android
  permite executar o app. Não são enviados avisos para refeições de dias anteriores.
- Os alarmes locais funcionam com a tela do app fechada e usam uma cópia cifrada do
  último plano sincronizado, com a infraestrutura de segurança já usada na sessão.
  O app consulta o servidor brevemente antes do aviso, quando possível, para evitar
  um lembrete de refeição excluída ou com horário alterado.
- Alterações remotas são consultadas ao abrir/retornar ao app e ao plano, no disparo
  do alarme e por uma tarefa periódica de sincronização. Essa tarefa é configurada
  para intervalos de 15 minutos, mas o Android pode adiá-la por falta de rede,
  economia de bateria ou restrições do fabricante. Não existe infraestrutura de push
  no projeto: **uma refeição nova ou uma mudança de horário feita enquanto o app está
  fechado pode não chegar imediatamente ao aparelho**. Para testar uma alteração
  próxima do horário, abra o plano do paciente antes.
- Para o nutricionista, o app consulta aceites ao abrir/retornar às telas e a cada
  30 segundos enquanto uma tela está ativa. Com o app fechado, usa a tarefa
  periódica de 15 minutos, sujeita aos mesmos atrasos do Android. **O aviso de aceite
  não é um push instantâneo:** depende de o aparelho conseguir consultar a API.
  Se o computador/API estiver desligado ou fora da rede, o aceite permanece salvo
  no PostgreSQL até uma sincronização possível.
- Sem conexão, vale o último plano sincronizado. Mudanças feitas pelo nutricionista
  só serão conhecidas quando a conexão voltar. Desligar a opção no próprio aparelho
  funciona imediatamente mesmo sem rede; a preferência fica pendente de envio ao
  servidor. A preferência em outros aparelhos só é atualizada quando sincronizam.
- O Android pode atrasar alarmes por bateria, modo Não perturbe ou restrições do
  fabricante. Se houver atraso de até 30 minutos, o app aceita o disparo pendente;
  depois disso, descarta o aviso antigo e agenda o próximo. Essa janela não faz
  envio retroativo ao reativar a opção.
- **Forçar parada**, limpar dados ou desinstalar é diferente de fechar a tela. Após
  uma parada forçada, reabra o app para retomar os alarmes. O Android 15 cancela os
  `PendingIntent`s ao forçar parada, conforme a
  [documentação do estado de aplicativo parado](https://developer.android.com/about/versions/15/behavior-changes-all).
  A conta também precisa ter uma sessão válida; sair ou trocar de conta cancela os
  alarmes locais. Ao expirar a sessão, entre novamente para retomar.

## Validação automatizada

Os testes de servidor usam os perfis local e PostgreSQL. Os testes Android de
integração são opt-in (`mealReminderTests=true`) e usam contas inéditas em um banco
separado. `MealReminderIntegrationTest` verifica a integração real; as fases
`prepare`/`verify` permitem encerrar normalmente o processo entre o agendamento e
o disparo para verificar a execução pelo Android. As fases `disabledPrepare` e
`disabledReopen` verificam a preferência desligada após reiniciar o processo.
`inexact` verifica o agendamento com acesso a alarmes exatos recusado.

`InvitationAcceptanceNotificationTest` é opt-in com `acceptanceNotificationTests=true`.
As fases `prepare`/`verify` verificam o aviso com o processo fechado; o roteiro
de validação aciona a tarefa real com `cmd jobscheduler run -f`, sem esperar a janela
periódica natural. A API também foi reiniciada entre o aceite e essa consulta para
conferir a persistência. A fase `blocked` verifica permissão de notificações recusada;
`foreground` aguarda a consulta automática real de 30 segundos com a mesma tela aberta.

Resultados desta entrega:

- **164 testes do servidor aprovados**, incluindo **80 com PostgreSQL**, com
  autenticação, isolamento de contas, preferência dos dois perfis, plano publicado,
  mudança de horário, inclusão/exclusão, encerramento do vínculo, migrações V17/V18,
  aceite, destinatário, confirmação idempotente e rollback em falha do aviso.
- **10 testes JVM do aplicativo aprovados**, incluindo as regras de calendário.
- **16 verificações dos lembretes e regressões no emulador**: 12 execuções da integração de lembretes
  (algumas divididas em preparo e reabertura), duas regressões do plano/diário e
  duas verificações de conexão/login contra o ambiente normal de `testar.cmd`.
  Foram recebidos dois avisos reais, de refeições distintas no mesmo horário,
  com o processo anteriormente encerrado por `am kill`, sem parada forçada.
  A repetição da entrega não publicou novamente os avisos. Também passaram
  desativação/reativação, reabertura com a preferência desligada, permissões
  recusadas, alterações no plano, troca de paciente e desativação sem conexão
  seguida de sincronização ao reiniciar a API.
- **8 verificações dos avisos de aceite no emulador**: aceite/recusa/pendência,
  preferência do perfil, isolamento entre contas, consulta automática com a tela
  aberta, preparo/recuperação pelo JobScheduler com o processo fechado e
  preparo/recuperação após conceder a permissão de notificações.
- APK e APK de testes compilados; lint sem erros e com os mesmos 144 avisos
  anteriores, sem novos avisos nesta etapa.
- Migração conferida primeiro em cópia isolada do banco e depois no ambiente
  normal de testes, com backup. Na V18, as 19 tabelas anteriores mantiveram assinaturas
  completas idênticas antes/depois; o arquivo local de configuração foi preservado.

Não foram executados testes em celular físico, restrições específicas de fabricantes,
reinicialização completa do aparelho nem uma medição prolongada da periodicidade
natural da sincronização. O intervalo de 15 minutos é uma configuração da tarefa,
e não uma promessa de execução pontual pelo Android.

Os testes de calendário cobrem fuso, virada do dia, horário de verão histórico,
horários simultâneos e descarte de horários antigos. A validação em celular físico
deve seguir o roteiro acima, incluindo as permissões e restrições do fabricante.
