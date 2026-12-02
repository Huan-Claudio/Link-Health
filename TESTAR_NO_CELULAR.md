# Etapa 1 — emulador e celular pela rede local

> Consulte o [guia de execução vigente](docs/execucao.md) para instalar o APK
> e validar o acesso por Wi-Fi. As verificações datadas abaixo são históricas.

Preparação na branch `back-end`, a partir da `fix`. As telas foram preservadas.
O sistema continua usando Android Java, Spring Boot e PostgreSQL. Não há migração
para outro banco nem necessidade de Docker, servidor público ou abertura de portas no roteador.

## Pré-requisitos

- Windows, Android Studio/JBR, SDK 37, Platform-Tools, licenças aceitas e PostgreSQL instalado.
- Emulador configurado, ou celular Android 8.0/API 26 ou superior.
- Para instalar pelo USB: Depuração USB ativada, autorização do computador aceita
  no celular e drivers do fabricante quando necessários. O cabo pode ser retirado depois.
- Para usar sem cabo: celular e computador na mesma rede local. O PC pode estar
  por Ethernet e o celular por Wi-Fi do mesmo roteador. Evite rede de convidados
  ou isolamento de clientes, que impede dispositivos de se comunicarem.
- Computador acordado, PostgreSQL e API em execução enquanto estiver testando.
- Permissão de administrador no Windows somente para ajustar perfil/firewall.
  Os comandos normais do projeto não precisam ser executados como administrador.

## 1. Iniciar o banco e o servidor

Abra PowerShell e execute:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health"
.\testar.cmd api -Rede
```

Aguarde **API de testes pronta** e o retorno ao prompt. O comando inicia ou reutiliza
o PostgreSQL isolado, aplica as migrações Flyway e inicia Spring Boot. Na primeira
execução prepara as contas de demonstração; nas seguintes preserva os registros.

O terminal informa o **IP do computador e a porta da API**, por exemplo
`http://192.168.1.6:18080`. Use o endereço mostrado na sua execução. A porta é
escolhida a partir de 18080 e guardada; não é necessariamente 8080 ou 18080.

Se houver duas redes ativas, escolha o IPv4 do computador na mesma rede do celular:

```powershell
# Exemplo: substitua pelo IPv4 real mostrado por ipconfig.
.\testar.cmd api -Rede -Endereco 192.168.1.6
```

O script aceita apenas IPv4 privado atribuído ao próprio PC. Não use o IP do celular,
do roteador, `localhost`, `127.0.0.1` ou `10.0.2.2` como endereço do servidor no celular.

## 2. Liberar somente a API no firewall

No PowerShell normal, na raiz do clone:

```powershell
.\testar.cmd diagnostico
```

O diagnóstico mostra o perfil da rede e imprime comandos com o índice da interface,
nome da regra e porta reais. Abra **PowerShell como administrador**, copie os comandos
mostrados e execute-os:

1. Se sua rede doméstica/de confiança estiver como **Public**, use o comando
   `Set-NetConnectionProfile ... -NetworkCategory Private` impresso pelo diagnóstico.
2. Consulte a regra indicada com `Get-NetFirewallRule`. Se ela não existir, execute
   o `New-NetFirewallRule` impresso. Ele libera **TCP apenas na porta da API**, no
   perfil **Private**, com origem **LocalSubnet**.
3. Se a regra já existir, confira seus filtros antes de criar outra. Não substitua
   regras de outros programas. Estes comandos permitem inspecionar uma regra pelo nome:

```powershell
# Use o nome exato impresso pelo diagnóstico.
Get-NetFirewallRule -Name 'LinkHealth-Testes-6d1c6bc05f55' | Get-NetFirewallPortFilter
Get-NetFirewallRule -Name 'LinkHealth-Testes-6d1c6bc05f55' | Get-NetFirewallAddressFilter
```

O script não executa essas alterações automaticamente. Não desligue o firewall,
não crie regra para a porta do banco e não configure redirecionamento no roteador.
Em computador administrado pela instituição, peça ao responsável a liberação dessa
porta TCP para a sub-rede local; políticas corporativas podem prevalecer.

## 3. Instalar o aplicativo no celular

Conecte o celular por USB uma vez, desbloqueie-o e aceite a Depuração USB. No
PowerShell normal, na raiz do clone:

```powershell
.\testar.cmd app -Rede -Celular
```

Esse comando grava a URL completa do PC no APK debug, instala e abre o app. O modo
de rede não depende de `adb reverse`. Depois de instalar, **retire o cabo**.
`-Celular` impede escolher/abrir um emulador. Se o aparelho estiver como
`unauthorized`, o comando para e explica que falta aceitar a autorização no celular;
não instala no emulador como alternativa. Não é necessário abrir o Android Studio.

Se a confirmação não aparecer no Samsung, em **Configurações → Opções do desenvolvedor**,
use **Revogar autorizações de depuração USB**, desative/reative **Depuração USB** e
reconecte o cabo com a tela desbloqueada. Aceite **Permitir depuração USB?** quando
aparecer. Na notificação de USB, pode selecionar **Transferência de arquivos / Android Auto**.
Isso não exige apagar dados do aplicativo ou do banco.

Com `-Celular`, um único aparelho físico autorizado é escolhido mesmo se houver
emulador aberto. Se houver vários celulares, use `-Serial` com o identificador
informado. Para escolher explicitamente um emulador, omita `-Celular`:

```powershell
.\testar.cmd app -Rede -Serial emulator-5554
```

Se escolheu uma rede manualmente no passo 1, repita também `-Endereco` no comando
`app`/`apk`. Isso evita escolher outra rede quando houver mais de uma.

### Alternativa: gerar o APK sem dispositivo conectado

```powershell
.\testar.cmd apk -Rede
```

Copie para o celular o arquivo **app-rede.apk** cujo caminho aparece no terminal.
Abra-o no celular e, se solicitado, permita instalar apps dessa fonte. Não é preciso
manter ADB ou depuração sem fio ativos para o app se comunicar com a API.

Os APKs ficam em `%LOCALAPPDATA%\LinkHealth\Testes\<identificador-do-clone>`;
o arquivo `.url.txt` ao lado registra qual servidor foi gravado em cada APK.
Use `app-rede.apk` para Wi-Fi e `app-adb.apk` para o modo ADB. Ambos instalam o mesmo
aplicativo: a instalação mais recente determina o modo de conexão daquele dispositivo.

## 4. Conferir sem cabo

1. Desconecte o USB e confirme que o Wi-Fi do celular está ligado à mesma rede do PC.
2. No navegador do celular, abra a URL mostrada pelo diagnóstico com `/api/v1/health`.
   Uma resposta **HTTP 401 / autenticação necessária** é esperada: prova que o
   celular chegou à API, mas a rota de saúde é protegida. Não copie a chave
   administrativa para o celular. Timeout/conexão recusada é falha de rede/servidor.
3. Abra o app. No Android 17/API 37 ou superior, permita **Dispositivos próximos /
   rede local** quando solicitado ao entrar ou cadastrar. Se negar, pode conceder
   em Configurações do Android → Apps → Link Health/NutriApp → Permissões.
4. Entre como paciente com `paciente@linkhealth.test`, senha de demonstração
   `TesteApp123!`. Confira o resumo e a lista de compras. Como nutricionista, use
   `nutricionista@linkhealth.test`, mesma senha, e abra a ficha do paciente.
5. Para uma conferência manual de persistência, registre um consumo de água na conta
   de teste, feche/reabra o app e consulte o registro. Esse passo altera o banco de
   demonstração deliberadamente; não é necessário apagar dados para testar.

## Emulador e uso diário

O modo anterior continua disponível, sem depender do IP da rede ou de regra de firewall:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health"
.\testar.cmd api
.\testar.cmd app
```

Aqui o Android usa `127.0.0.1:8080`, encaminhado por ADB à porta real da API. Para testar
emulador e celular juntos, mantenha **api -Rede** em execução e instale o emulador
com `app -Serial ...` (ADB) e o celular com `app -Rede -Serial ...`.

- `api -Rede` expõe somente a API às interfaces do PC. PostgreSQL de testes continua
  restrito a `127.0.0.1`, com autenticação e senha gerada.
- `api` sem `-Rede` reinicia a API em loopback, encerrando o acesso do celular por Wi-Fi.
- `status` mostra a escuta da API, porta do banco, última URL instalada e pasta dos logs.
- `parar` encerra somente os processos desse ambiente, mantendo dados e chaves.
- Na etapa 2, os tokens válidos são persistidos no PostgreSQL por até 30 dias.
  Reiniciar a API preserva a sessão; sair da conta, expirar o token ou trocar
  e-mail/senha exige novo login.
- Se o IP do PC mudar, gere/instale novamente o APK de rede. Se IP/porta continuarem
  iguais, basta iniciar `api -Rede`; não é preciso reinstalar diariamente.
- Um Run comum no Android Studio pode substituir o APK por outra configuração.
  Para estes testes, prefira os comandos documentados.

## Banco e ambiente habitual

Os testes rápidos usam `link_health_testes`, em instância própria, com arquivos em
`%LOCALAPPDATA%\LinkHealth\Testes\<identificador-do-clone>`. Não leem/modificam
`backend/.env` nem o serviço PostgreSQL habitual. O código contém migrações **V1 a V13**;
Flyway aplica as pendentes e Hibernate valida as tabelas. Não edite migrações aplicadas,
não recrie tabelas e não apague registros para resolver uma falha.

O ambiente habitual continua em `backend/.env` (ignorado pelo Git). Ele pode ter
contas/dados diferentes. No computador conferido, é PostgreSQL em `localhost:5432`,
banco `link_health`. Essa etapa não altera sua senha, chave de fotos ou escuta de rede.

Para executar esse ambiente pelo caminho tradicional, após iniciar seu serviço
PostgreSQL, em um terminal próprio:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health\backend"
$env:SERVER_ADDRESS = '0.0.0.0'
$env:PORT = '8080'
..\App\gradlew.bat bootRun
```

Nesse caso a porta/banco são os do ambiente habitual: a regra de firewall precisa
cobrir **8080** e o APK precisa apontar para `http://IP-DO-PC:8080`. Os comandos
`testar.cmd app/apk` apontam para o **ambiente isolado**, não para esse servidor.
Para compilar manualmente, defina `LINK_HEALTH_BACKEND_URL` no mesmo terminal do Gradle:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health\App"
# Exemplo: substitua pelo IPv4 real do PC.
$env:LINK_HEALTH_BACKEND_URL = 'http://192.168.1.6:8080'
.\gradlew.bat assembleDebug
```

`LINK_HEALTH_BACKEND_URL` tem prioridade sobre `LINK_HEALTH_BACKEND_HOST` e
`LINK_HEALTH_BACKEND_PORT` (padrão 8080). Sem configurações explícitas, o build debug
procura o IP local; sem rede usa `10.0.2.2`, específico do emulador. URLs com
credenciais, caminhos ou parâmetros são rejeitadas. Release continua sem URL
de implantação; a liberação de HTTP e a permissão de rede local permanecem exclusivas do debug.

## Diagnóstico rápido

| Sintoma | Conferência |
| --- | --- |
| Funciona com cabo e para sem ele | Instale com `app -Rede`; o APK ADB depende do encaminhamento. |
| Comando instalou no emulador em vez do celular | Use `app -Rede -Celular`. Desbloqueie o aparelho e aceite a autorização USB; `unauthorized` não permite instalar. |
| Celular não alcança a API | Confira `api -Rede`, IP/porta, rede Private e regra TCP/LocalSubnet. |
| PC alcança seu próprio IP, mas celular não | Isso não prova passagem pelo firewall. Confira isolamento do Wi-Fi, VPN e perfil da rede. |
| HTTP 401 na rota de saúde | A rede chegou à API; essa rota exige autenticação. Faça login no aplicativo. |
| Falha só no app em Android 17+ | Confira a permissão Dispositivos próximos/rede local e a URL do APK. |
| Credenciais não funcionam | Confira banco, perfil selecionado e senha. Sessão expirada/revogada exige novo login. |
| Múltiplas redes/dispositivos | Informe `-Endereco` e/ou `-Serial`; não escolha IP ao acaso. |
| Porta ocupada | O script não encerra outros programas. Confira `status` e os logs antes de agir. |
| Emulador com tela preta ou janela sem foco | Use Cold Boot no Device Manager e repita. Não use Wipe Data para resolver um problema de renderização. |

Logs: `api.log`, `api-error.log`, `postgres.log`, `android-build.log` e
`backend-build.log`. Não compartilhe `ambiente.json` ou `.env`: contêm segredos.

## Validação desta etapa — 27/11/2026

- Branch `back-end` criada do commit `134657a` da `fix`, preservando `main` e `fix`.
- 24 verificações do script de rede passaram no Windows PowerShell 5.1: seleção de
  interface, IP inválido/externo, múltiplas redes, porta dinâmica e bloqueio de APK
  de rede quando a API está em loopback.
- 15 verificações da seleção de dispositivos passaram: celular não autorizado
  junto de emulador pronto, destino explícito, múltiplos dispositivos e ausência
  de aparelho físico. `-Celular` nunca abre/escolhe emulador.
- Backend: **68 testes aprovados**, incluindo **27 PostgreSQL**, zero falhas ou
  ignorados. Foi criado um banco exclusivo para essas fixtures; o banco habitual
  e os registros da demonstração não receberam essas fixtures.
- Android: compilação dos APKs de rede e ADB, **3 testes JVM aprovados** e Lint
  com **0 erros e 138 avisos**.
- Emulador Android 17/API 37: **2 testes de conexão aprovados em cada modo**.
  Verificaram acesso HTTP, autenticação preservada, login pela tela e consulta real
  do resumo. No modo rede, foi usado o IP do PC e a lista de `adb reverse` estava vazia.
- A primeira execução do teste de login falhou porque a janela do emulador não
  recebeu foco. Após inicialização a frio, os dois cenários passaram. Isso não foi
  tratado como aprovação da tentativa anterior.
- Geração de `app-rede.apk` sem selecionar dispositivo, rejeição de URL com
  credenciais e alternância entre API em rede e loopback conferidas.
- PostgreSQL isolado com **V1–V13 aplicadas**, restrito a `127.0.0.1`.
  Contagens dos registros de demonstração comparadas entre os modos para conferir preservação.
- O banco habitual foi apenas consultado: **V1–V12 aplicadas** e V13 pendente para
  sua próxima inicialização normal. Sua configuração de autenticação permite
  conexões locais; nenhuma regra do banco ou chave de fotos foi alterada nesta etapa.
- **Não testado em celular físico** e não validada a passagem de outro aparelho
  pelo firewall/roteador. O Wi-Fi do Windows estava como Public e a sessão não tinha
  privilégios de administrador; a regra de rede Private/LocalSubnet ficou para
  execução manual conforme o passo 2.

Conferência posterior em 28/11/2026: o Wi-Fi do notebook estava como **Private**,
a regra da API estava ativa em TCP 18080 com origem **LocalSubnet** e a API estava
pronta no modo de rede. A instalação e o uso sem cabo no celular físico continuam
pendentes: o aparelho apareceu sem autorização USB e depois ficou indisponível.
O [README de inicialização](README_INICIALIZACAO.md) reúne os passos básicos.

Para repetir as verificações do script, na raiz do clone:

```powershell
powershell.exe -NoProfile -File scripts\tests\rede-local.Tests.ps1
```

O teste Android `ConexaoServidorTest` é opt-in: exige argumento `networkSmoke=true`
e `expectedBackendUrl` igual à URL compilada no APK. Usa somente as contas públicas
do ambiente `testar.cmd`, faz login e leitura, sem cadastrar/remover dados. É preciso
iniciar a API e o emulador antes de executá-lo. A suíte PostgreSQL usa as variáveis
`LINK_HEALTH_TEST_DB_*` apontando para banco exclusivo de testes, nunca o habitual.

Referências: [permissão de rede local no Android](https://developer.android.com/privacy-and-security/local-network-permission),
[ADB](https://developer.android.com/tools/adb),
[regra de firewall restrita no Windows](https://learn.microsoft.com/en-us/powershell/module/netsecurity/new-netfirewallrule).
