# Inicialização do Link Health

> Consulte o [guia de execução vigente](docs/execucao.md) para instalar e testar
> em emulador ou celular. O roteiro abaixo registra a preparação original.

Este é o roteiro básico para testar o projeto da branch `back-end` no emulador
ou no celular. O sistema utiliza Android Java, Spring Boot e PostgreSQL.

## Como funciona no celular

**Aplicativo no celular → Wi-Fi → API no notebook → PostgreSQL no notebook.**

A instalação coloca o aplicativo no celular. Para fazer login, consultar e salvar
dados, o servidor precisa estar funcionando no notebook. Depois de instalar a
versão de rede, o cabo pode ser retirado; o notebook continua sendo o servidor.

Durante o teste, mantenha o notebook ligado, sem suspensão, e o celular na mesma
rede local. Android Studio e emulador podem ficar fechados ao usar o celular.

## O que precisa estar instalado

- No computador: Windows, Android Studio com Java/JBR, SDK 37, Platform-Tools,
  licenças do SDK aceitas e PostgreSQL.
- Para o emulador: um dispositivo configurado no Device Manager do Android Studio.
- Para o celular: Android 8 ou superior, cabo de dados, Depuração USB ativada e
  autorização do computador aceita na tela do aparelho para instalar por USB.
- Internet na primeira compilação, para baixar as dependências.

Os comandos preparam um PostgreSQL de testes separado. Não é necessário criar
banco, tabelas ou contas manualmente, nem informar a senha do banco habitual.

## Abra o PowerShell na pasta do projeto

No computador do Felipe:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health"
```

Nos outros computadores, use o caminho do próprio clone. É a pasta que contém
`testar.cmd`, `App` e `backend`. Execute os comandos abaixo nessa raiz.

## Testar no emulador

```powershell
.\testar.cmd api
```

Aguarde **API de testes pronta** e o comando terminar. Depois execute:

```powershell
.\testar.cmd app
```

O segundo comando abre o emulador, compila, instala e inicia o aplicativo. Se houver
dispositivos conectados, informe `-Serial <identificador>` para escolher um.
Esse modo usa ADB para encaminhar a conexão do Android ao servidor no computador.

## Instalar no celular e retirar o cabo

1. Coloque o computador e o celular na mesma rede local e inicie o servidor:

   ```powershell
   .\testar.cmd api -Rede
   ```

   Aguarde **API de testes pronta**. Esse comando inicia o banco e a API, ou
   reutiliza o ambiente já iniciado, preservando seus dados.

2. Na primeira configuração de rede, execute:

   ```powershell
   .\testar.cmd diagnostico
   ```

   Confira o IP e a porta informados. Se necessário, execute os comandos de
   perfil/firewall que ele mostra em outro **PowerShell como administrador**.
   Use rede **Privada** somente em sua rede de confiança; a regra libera apenas
   a porta TCP da API para a sub-rede local. O PostgreSQL de testes fica restrito
   ao computador. O script não muda o firewall automaticamente.

3. Conecte o celular por USB, desbloqueie a tela e aceite **Permitir depuração USB?**.
   No PowerShell normal da pasta do projeto, execute:

   ```powershell
   .\testar.cmd app -Rede -Celular
   ```

   O comando compila, instala e abre o app no aparelho físico. `-Celular` impede
   instalar em um emulador por engano. Se aparecer `unauthorized`, falta aceitar
   a autorização no celular; o comando não fará a instalação enquanto isso.

4. Retire o cabo e abra o app pelo ícone no celular. No Android 17 ou superior,
   permita acesso à rede local/Dispositivos próximos quando solicitado.

5. Entre com uma das contas de demonstração abaixo. Confira o resumo, registre
   água e reabra o app para conferir se o registro foi salvo.

## Depois que o aplicativo já estiver instalado

Ao voltar a testar, execute no notebook:

```powershell
.\testar.cmd api -Rede
```

Aguarde a confirmação e abra o aplicativo no celular, sem cabo. Não é preciso
reinstalar a cada teste. Se o IP do notebook mudar ou houver alterações no código
Android, execute novamente `app -Rede -Celular` para atualizar a instalação.
As sessões válidas ficam no PostgreSQL por até 30 dias e sobrevivem ao reinício
da API. Ao sair explicitamente, trocar e-mail/senha ou expirar o token, entre
novamente. Detalhes: [cadastro, login e perfil](ETAPA_2_CADASTRO_LOGIN_PERFIL.md).

Com o notebook desligado ou suspenso, o app permanece instalado, mas login,
consultas e salvamentos ficam indisponíveis. Este ambiente é local, sem servidor
público na internet.

## Contas de demonstração

| Perfil | E-mail | Senha pública de teste |
| --- | --- | --- |
| Paciente | `paciente@linkhealth.test` | `TesteApp123!` |
| Nutricionista | `nutricionista@linkhealth.test` | `TesteApp123!` |

Essas contas pertencem ao banco isolado de testes. As contas e os registros do
ambiente habitual podem ser diferentes. Os exemplos são preparados uma vez;
reiniciar o ambiente preserva as alterações feitas durante os testes.

## Conferir, parar ou gerar o instalador

```powershell
.\testar.cmd status
.\testar.cmd parar
```

`status` informa se a API está pronta, sua porta e a pasta dos logs. `parar` encerra
a API e o PostgreSQL desse ambiente, preservando os dados. Para voltar a usar o
celular, execute `api -Rede`.

Para gerar um APK sem precisar de dispositivo conectado:

```powershell
.\testar.cmd apk -Rede
```

Inicie antes `api -Rede`. O terminal mostra o caminho de `app-rede.apk` para copiar
e instalar no celular. A URL do notebook fica gravada no APK; confira o arquivo
`.url.txt` ao lado dele. Não compartilhe `.env` ou `ambiente.json`, que contêm segredos.

Detalhes de rede, firewall, autorização USB e solução de erros estão em
[TESTAR_NO_CELULAR.md](TESTAR_NO_CELULAR.md). O roteiro do modo ADB está em
[TESTAR_EM_2_COMANDOS.md](TESTAR_EM_2_COMANDOS.md).

Se o aplicativo ficar preto no emulador, feche a janela do aparelho e execute
`.\testar.cmd app` novamente. O comando inicia o Android sem restaurar o estado
de Quick Boot; os dados continuam preservados. Pelo Android Studio, use
Device Manager → menu do aparelho → **Cold Boot Now**. Essa recuperação não
exige reinstalar o projeto nem apagar os dados do dispositivo.
