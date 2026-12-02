# Etapa 2 — cadastro, login e perfil

Implementação na branch `back-end`, mantendo Android Java, Spring Boot, PostgreSQL
e o estilo das telas existentes.

A base continua sendo `f49e50f`. A branch `fix` tem separadamente o commit
`77346bd`, sobre os botões de pacientes em Acompanhamentos e convites. Essa
atualização foi preservada na própria branch; não houve merge nesta etapa.

## O que foi corrigido

- Cadastro dos dois perfis pela interface, com gravação de conta e perfil no banco
  existente. E-mail e documento duplicados são recusados pelas regras já adotadas;
  senhas continuam protegidas com BCrypt. Data de nascimento deve ser anterior a
  hoje, quando preenchida. O Android valida data estritamente, sem converter datas
  inválidas para outro dia.
- O login móvel envia o perfil selecionado e o servidor exige que ele corresponda
  à conta. E-mail/senha corretos com o perfil errado não geram sessão.
- A sessão passa a ser persistida: o servidor guarda somente o hash do token, com
  validade de 30 dias; o Android guarda a sessão criptografada com AES-GCM e uma
  chave do Android Keystore. A senha não é persistida pelo aplicativo. O token fica
  associado à URL do servidor desse APK e é excluído dos backups do Android.
- Ao reabrir o app, o perfil é consultado com o token salvo e a home correta é
  aberta automaticamente. Falha de rede mantém a sessão guardada e permite tentar
  novamente. Token expirado/revogado exige novo login. Reiniciar a API no perfil
  PostgreSQL preserva as sessões válidas.
- Sair da conta apaga imediatamente a sessão local e revoga o token no servidor.
  Se não houver rede, a revogação fica numa fila criptografada e é repetida ao
  reabrir/reconectar. Essa fila não permite restaurar o login da conta que saiu.
- A edição permite nome, nascimento, e-mail, telefone e senha. A troca de e-mail
  ou senha exige a senha atual e revoga as sessões da conta, pedindo novo login.
  O nome atualizado é refletido nas telas que já o utilizam.
- CPF/CRN aparecem somente para leitura na edição; tentativas de trocar o
  documento ou o tipo da conta pelo contrato do servidor são recusadas.
- O botão de editar foto oferece galeria, câmera e avatar. A galeria usa o seletor
  de arquivos de imagem do Android; a câmera usa o FileProvider/cache privado já
  existente. A escolha é salva na conta e reaparece ao entrar novamente.
- Os bonequinhos reutilizam o ícone de pessoa existente, em azul, verde ou lilás.
  Também é possível voltar às iniciais. Foto/avatar ocupam o mesmo círculo e os
  mesmos espaços que já existiam nas telas.

## Banco e segurança dos arquivos

A migração **V14** acrescenta `mobile_sessions` e `profile_images`. Não modifica
migrações anteriores, não recria contas e não apaga registros existentes.
No perfil `local`, os repositórios continuam em memória; a persistência entre
reinícios do servidor usa o perfil `postgres`.

A foto do perfil é validada como JPEG/PNG, limitada a 5 MB no servidor e preparada
pelo Android antes do envio. O servidor recorta o centro para uma imagem de até
512 × 512, recodifica em JPEG e criptografa os bytes com o mecanismo AES-GCM já
existente. O download exige a sessão do dono da conta e não usa cache HTTP público.
Escolher um avatar substitui a foto do perfil, sem afetar fotos de evolução corporal.

Novas rotas autenticadas: `POST /api/v1/me/profile-image`,
`GET /api/v1/me/profile-image/content` e `PATCH /api/v1/me/avatar`.
O login móvel exige `email`, `password` e `role`; atualize o APK antes de testar
contra esta versão da API. A chave administrativa continua fora do aplicativo.

## Como preparar o teste

Pré-requisitos: Android Studio/SDK e Java 17 ou superior já configurados no
notebook, PostgreSQL instalado e um emulador ou celular Android 8 ou superior.
O Android Studio não precisa ficar aberto ao usar os comandos abaixo. O banco e
a API precisam continuar rodando no notebook para acessar os dados do aplicativo.

Na raiz do clone:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health"
```

Para o emulador, execute na ordem, aguardando cada comando terminar:

```powershell
.\testar.cmd api
.\testar.cmd app
```

Para o celular na mesma rede do notebook:

```powershell
.\testar.cmd api -Rede
.\testar.cmd diagnostico
.\testar.cmd app -Rede -Celular
```

No celular, aceite a autorização de Depuração USB para instalar. Depois pode
retirar o cabo, mantendo o notebook ligado e os dois aparelhos na mesma rede.
O diagnóstico orienta a configuração de rede Privada/firewall quando necessária.
Para gerar só o instalador: `.\testar.cmd apk -Rede`. Também é possível copiar
esse APK para o celular e abri-lo no gerenciador de arquivos, autorizando a
instalação desse arquivo quando o Android solicitar. Nesse caso, a Depuração USB
não é necessária. Se o IP do notebook mudar, gere e instale novamente o APK.

O modo rápido usa um banco separado para testes. Cadastros novos permanecem
nesse banco entre reinícios; não são transferidos automaticamente para o banco
habitual de desenvolvimento. As instruções do ambiente habitual continuam no
README de inicialização. Preserve as configurações e a chave de criptografia
existentes ao reiniciar a API.

## Roteiro simples dentro do aplicativo

1. **Paciente novo:** escolha Paciente e Criar conta. Use um e-mail ainda não
   cadastrado, preencha os dados e finalize. A home deve abrir sem preparação
   administrativa de conta. Pode estar sem vínculo, meta ou plano alimentar.
2. **Persistência:** feche o aplicativo e abra pelo ícone. Deve voltar à conta
   sem pedir senha. Repita após reiniciar a API e após remover o app dos recentes.
3. **Perfil:** abra Perfil → Dados de contato. Altere nome, nascimento ou telefone
   e salve. Confira o nome no perfil e nas demais telas que o exibem. Reabra a
   edição e confira os dados. CPF deve estar preenchido e desabilitado.
4. **Imagem:** toque no lápis da foto. Escolha um bonequinho e reabra o app. Depois
   teste uma imagem da galeria e uma captura da câmera. Cancele uma escolha para
   conferir que a imagem anterior é mantida. Reabra a conta e confira persistência.
5. **Saída:** toque em Sair do app. Feche/reabra: a tela de login deve aparecer.
6. **Perfil incorreto:** com as credenciais do paciente, selecione Nutricionista.
   A entrada deve ser recusada. Selecionando Paciente, deve funcionar. Faça também
   uma tentativa com senha incorreta.
7. **Nutricionista novo:** repita o cadastro, fechamento/reabertura, edição e imagem
   com Nutricionista. CRN deve permanecer somente para leitura. Após sair, tente
   entrar selecionando Paciente e confira a recusa.
8. **Validações:** tente repetir um e-mail/documento já cadastrado, usar e-mail
   inválido ou senha curta. As informações existentes devem ser preservadas.
9. **E-mail/senha:** na edição, informe a senha atual e altere o e-mail ou a senha.
   Salve e entre novamente com o dado atualizado. A senha anterior deve deixar
   de funcionar após uma troca de senha.

Para uma nova conta, não é necessário usar os e-mails de demonstração. Convites,
planos e registros seguem as permissões e vínculos já existentes.

## Verificação automatizada e limites

Validação executada em 28/11/2026:

- **Servidor:** 80 testes aprovados, incluindo 33 com PostgreSQL; nenhuma falha,
  erro ou teste ignorado na execução final.
- **Android:** 3 testes unitários e uma regressão com 10 testes de interface
  aprovados. Cadastro, login por perfil, edição, documento bloqueado, avatar e
  envio de imagem foram exercitados com contas novas e API real.
- **Sessão:** 8 execuções por fases no emulador, com encerramento real do processo
  e reinício da API, para paciente com foto e nutricionista com avatar. A saída
  sem rede também foi verificada, incluindo a revogação posterior no servidor.
- **Rede local:** 2 testes aprovados usando `http://192.168.1.6:18080`, sem
  encaminhamento `adb reverse`: login pela tela e leitura real do resumo.
- **Câmera/galeria:** captura pelo aplicativo de câmera do emulador e seleção pelo
  seletor de imagens/arquivos verificadas. Cancelar cada seletor manteve a imagem
  anterior, sem deixar a captura temporária no cache.
- **Build e lint:** APK e APK de testes compilados; lint sem erros, com 145 avisos
  ainda presentes no projeto.

A abertura pelo ícone também foi conferida após corrigir a restauração de um
estado travado do emulador. O comando `app` agora inicia o Android sem carregar
ou salvar snapshots de Quick Boot, preservando apps e arquivos. Os dois comandos
completaram com o emulador fechado inicialmente; três aberturas consecutivas
mostraram o login, e os dois testes de conexão por ADB passaram. As 15 verificações
de seleção de dispositivo e 24 de rede também passaram.

Os testes de escrita usaram bancos exclusivos, sem inserir fixtures no banco
habitual ou no banco das contas de demonstração. A migração V14 foi aplicada no
ambiente rápido e suas contagens anteriores foram mantidas: 2 contas, 5 registros
de água, 1 refeição e nenhuma avaliação. O arquivo `.env` pessoal foi preservado.

Os testes `AuthProfileTest` e `PostgresAuthProfileTest` cobrem cadastro dos dois
perfis, duplicidade, dados inválidos, perfil errado, documento/tipo imutáveis,
revogação, foto criptografada, avatar e autorização de acesso.

No Android, `AuthProfileIntegrationTest` é opt-in (`authProfileTests=true`) e usa
contas novas. `SessionRestartTest` executa fases separadas por encerramento real
do processo e reinício da API; não grava senhas para reabrir a conta.

O aparelho físico do Felipe ficou indisponível durante a validação desta etapa.
Permissões, câmera/galeria e conexão sem cabo ainda precisam ser conferidas nele.
A automação não publica um servidor na internet nem habilita login sem API.

Referências: [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
e [seletor de arquivos do Android](https://developer.android.com/training/data-storage/shared/documents-files).
