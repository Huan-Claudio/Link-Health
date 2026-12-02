# Etapa 3 — convites e vínculo

Fluxo na branch `back-end`, com Android Java, Spring Boot e PostgreSQL. As telas
mantêm os layouts e o estilo existentes.

## Fluxo e correções

- O nutricionista usa **+ Novo Paciente** para pesquisar uma conta de paciente
  cadastrada. CPF funciona com ou sem pontos e traço; e-mail ignora maiúsculas e
  espaços nas extremidades. A busca por início do nome/e-mail já existente foi
  preservada.
- Foi corrigida a busca que aproveitava os números de um e-mail como filtro de
  CPF. Isso podia devolver outro paciente junto do resultado esperado.
- O botão **+** envia um convite `PENDENTE`, associado aos IDs reais das duas
  contas. A tela mostra **Convite pendente** e bloqueia novos envios para esse par.
- Em **Convites**, o paciente vê o nome do nutricionista e responde pelo botão
  **+** ou pelo cartão. **Aceitar** muda o mesmo registro para `ATIVO`;
  **Recusar** mantém o histórico como `RECUSADO`.
- Um paciente com vínculo `ATIVO` fica indisponível para novos convites de qualquer
  nutricionista. A busca informa **Paciente já vinculado** e desabilita o envio;
  o servidor também aplica a restrição. Ao aceitar um convite, os outros convites
  pendentes desse paciente passam a `INATIVO`, mantendo o histórico.
- Tanto o paciente quanto o nutricionista podem encerrar o vínculo ativo em
  **Convites / Acompanhamentos e convites**. O botão existente no cartão mostra
  **×**, no mesmo lugar, tamanho e estilo, e pede confirmação. O estado passa a
  `INATIVO`, o antigo nutricionista perde acesso e o paciente fica disponível para
  um novo convite. Registros e planos anteriores continuam preservados.
- O servidor valida o perfil autenticado, a identidade informada e o destinatário
  real do convite. Um paciente não aceita o convite de outro e um nutricionista
  não aceita em nome do paciente.
- A lista **Meus Pacientes** consulta os vínculos ativos do nutricionista
  autenticado. O vínculo fica no PostgreSQL e é carregado novamente ao entrar ou
  reabrir a home.
- Ao voltar à busca, os estados são consultados novamente. Depois de enviar ou
  responder, o app incorpora o resultado confirmado e atualiza a lista completa.
  Em caso de erro, consulta o estado do servidor antes de liberar outra operação.
  Isso também cobre uma resposta já realizada em outro aparelho.
- Se a atualização falhar, o app mantém os dados visíveis, apresenta o erro e
  bloqueia ações até uma consulta bem-sucedida. O texto de erro permite tentar
  novamente.

## Consistência e banco

A tabela `follow_ups` e o índice único parcial da migração V7 já atendem ao fluxo.
A unicidade continua sendo por par `(nutritionist_id, patient_id)` enquanto o
estado for `PENDENTE` ou `ATIVO`. Convites recusados e acompanhamentos encerrados
ficam no histórico e permitem um novo convite, conforme a regra existente.

A exclusividade do paciente é garantida pelo serviço dentro de transação,
bloqueando primeiro a linha do paciente e depois o convite. Isso serializa também
convites de nutricionistas diferentes, inclusive entre instâncias da API. A
disponibilidade é conferida novamente após obter o bloqueio. O encerramento
valida o participante autenticado e aceita somente um identificador: paciente
ou nutricionista.

As alterações usam transações e leitura com bloqueio da linha no PostgreSQL.
Se duas respostas disputarem o mesmo convite, a segunda consulta o estado
confirmado pela primeira e é recusada. Aceitar, recusar, atualizar detalhes e
encerrar usam o mesmo bloqueio para evitar sobrescrever o estado com dados
antigos. Uma falha provoca rollback da transação.

Não foi necessária uma nova migração. Os registros anteriores e as configurações
de banco e criptografia continuam preservados.

Referências técnicas: [transações do Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/jpa/transactions.html)
e [bloqueio de registros](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html).

## Como testar com duas contas novas

Na raiz do projeto, execute na ordem e aguarde cada comando terminar:

```powershell
.\testar.cmd api
.\testar.cmd app
```

Para celular na mesma rede, use `api -Rede` e `app -Rede -Celular`, conforme o
[README de inicialização](README_INICIALIZACAO.md). O computador e a API precisam
ficar ligados. O script usa um banco separado e preserva seus cadastros.

1. Crie um **Paciente** pelo aplicativo. Anote o e-mail e o CPF exatamente como
   cadastrados e depois use **Perfil → Sair do app**.
2. Crie um **Nutricionista** com outro e-mail e CRN. Na home, abra
   **+ Novo Paciente**.
3. Pesquise o e-mail do paciente. Confira o nome. Pesquise também pelo CPF,
   com ou sem máscara, e confirme que é a mesma conta.
4. Toque no **+**. Deve aparecer **Convite pendente**, com o envio bloqueado.
   O paciente ainda não aparece em **Meus Pacientes**, pois falta o aceite.
5. Volte à home e saia da conta do nutricionista. Entre como **Paciente**, abra
   **Convites** e confira o nome do nutricionista que enviou.
6. Toque no **+** do convite e em **Aceitar**. O estado deve passar a **ATIVO**.
7. Saia e entre como **Nutricionista**. O paciente deve aparecer uma vez em
   **Meus Pacientes**. Feche e reabra o app: ele deve continuar na lista.
8. Volte à busca e pesquise o mesmo paciente. Deve aparecer **Vinculado**, sem
   permitir outro convite para esse par. Em outra conta de paciente, o convite
   não deve aparecer.
9. Para conferir persistência no servidor, reinicie a API e reabra o app. O
   vínculo ativo deve permanecer. Se o aceite acontecer em outro aparelho,
   saia e volte à tela de busca/convites para atualizar os dados.
10. Entre com um **segundo nutricionista** e pesquise o paciente que já está
    vinculado. Deve aparecer **Paciente já vinculado**, com o **+** desabilitado.
11. Entre como paciente, abra **Convites** e toque no **×** do vínculo ativo.
    Confirme **Encerrar**. O histórico deve mostrar `INATIVO`.
12. Volte ao segundo nutricionista e pesquise de novo: agora o convite pode ser
    enviado. Confira também o encerramento pelo nutricionista em
    **Acompanhamentos e convites**. **Cancelar** no diálogo mantém o vínculo ativo.

As contas de demonstração já possuem vínculo ativo. Use contas novas para
percorrer o envio e o aceite desde o início.

## Validação

O servidor foi validado com 101 testes aprovados, incluindo 46 com PostgreSQL,
sem falhas ou testes ignorados. Os casos cobrem busca por CPF/e-mail, associação
das contas e nomes, autorização, duplicidade, convites simultâneos, disputa entre
aceite e recusa e rollback. O complemento cobre exclusividade entre nutricionistas,
encerramento pelos dois participantes, acesso indevido, convites antigos e disputa
entre convites/aceites de nutricionistas diferentes.

No Android, passaram:

- 7 testes de interface: fluxo completo com troca real de contas, CPF e e-mail,
  bloqueio de envio repetido, lista atualizada ao voltar à busca, resposta já
  aceita em outro aparelho, recuperação da consulta com erro e o teste de aceite
  que já existia no projeto, encerramento pelo paciente e pelo nutricionista,
  cancelamento da confirmação e liberação para novo convite.
- 2 execuções por fases: preparação do vínculo pela interface e conferência após
  encerrar o processo do app e reiniciar a API, mantendo a sessão do nutricionista.
- 3 testes unitários. APK e APK de testes compilados; lint sem erros, com os
  144 avisos ainda presentes no projeto.
- 2 testes finais de conexão no ambiente dos dois comandos: abertura pela entrada
  principal, login e leitura real do resumo na API atualizada.

A validação de escrita usou bancos exclusivos, sem criar fixtures no banco
habitual nem no banco das contas de demonstração.
As contagens de contas, vínculos, água e refeições desse ambiente permaneceram
iguais às registradas antes da etapa. O arquivo `.env` pessoal foi preservado.

O celular físico não esteve disponível nesta validação. O teste no aparelho e
na rede dele continua sendo uma verificação manual.
