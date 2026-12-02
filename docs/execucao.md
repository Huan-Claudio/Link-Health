# Guia de execução no Windows e Android

[Voltar ao índice](../README.md)

## 1. Preparar o computador

- Tenha um clone atualizado da branch combinada com a equipe. Abra o PowerShell na raiz do clone e confirme com `Get-Item .\testar.cmd`. Nessa pasta também ficam `App`, `backend` e `scripts`.
- No Android Studio, instale **Android SDK Platform 37** e **Platform-Tools** no SDK Manager e aceite as licenças. Para usar emulador, instale Android Emulator e crie um dispositivo no Device Manager. O celular físico deve ter Android 8 (API 26) ou superior.
- O script procura Java 17+ no JBR do Android Studio, em `JAVA_HOME` ou no `PATH`. O build Android solicita **JDK 25** para o daemon Gradle. Tenha essa toolchain instalada ou permita seu download. A primeira compilação pode baixar dependências.
- Instale PostgreSQL 14 ou superior. Em uma instalação personalizada, defina `LINK_HEALTH_PG_BIN` com a pasta que contém `initdb.exe` e `pg_ctl.exe`. O script cria o próprio banco e gera suas chaves.

## 2. Emulador ou celular conectado por USB

~~~powershell
.\testar.cmd api
~~~

Aguarde **API de testes pronta** e o retorno ao prompt. Em seguida:

~~~powershell
.\testar.cmd app
~~~

O script usa um aparelho autorizado ou inicia um emulador configurado. Nesse modo, ADB encaminha `127.0.0.1:8080` do Android à porta efetiva da API. Mantenha o cabo conectado se usar um aparelho físico.

## 3. Celular por Wi-Fi, sem cabo após a instalação

1. Execute `.\testar.cmd api -Rede` em um PowerShell normal. Aguarde **API de testes pronta**. Anote o endereço impresso. A faixa de seleção da API começa na porta 18080 e a porta efetiva pode variar.
2. Conecte celular e computador à mesma rede. O PC pode estar por Ethernet e o celular por Wi-Fi do mesmo roteador. Mantenha o PC ligado e sem suspensão. Redes de convidados e VPNs podem impedir a comunicação.
3. Execute `.\testar.cmd diagnostico`. Se houver necessidade de ajuste, abra outro PowerShell como administrador. Em uma rede de confiança, use o `Set-NetConnectionProfile` indicado para definir perfil privado se estiver público. Consulte a regra com o `Get-NetFirewallRule` exibido. Se faltar uma regra adequada, use o `New-NetFirewallRule` impresso, restrito à porta TCP da API, perfil **Private** e origem **LocalSubnet**. Mantenha o firewall ativo e o banco restrito ao PC.
4. Para instalar por USB, ative a **Depuração USB** nas opções do desenvolvedor, conecte um cabo de dados e autorize o computador com a tela desbloqueada. Na raiz, execute `.\testar.cmd app -Rede -Celular`. Retire o cabo após a confirmação. Para instalar por arquivo desde o início, execute `.\testar.cmd apk -Rede`, transfira o `app-rede.apk` indicado e abra-o no aparelho. Conceda autorização à fonte de instalação se o Android solicitar.
5. Com o cabo retirado, abra no navegador do celular o endereço impresso com `/api/v1/health` ao final. Use o prefixo `http://`. **HTTP 401** é esperado sem a chave e confirma que o celular alcançou a API. Tempo esgotado ou conexão recusada indica falha de conectividade. Abra o app e conceda acesso à rede local/Dispositivos próximos se solicitado no Android 17 ou superior.

Quando houver várias interfaces, informe `-Endereco <IPv4 privado do PC>` no `api` e no `app` ou `apk`. Para vários dispositivos autorizados, use `-Serial <identificador ADB>`. O APK carrega o endereço compilado. Reinstale se mudar IP, porta ou código Android. Nos próximos usos, basta iniciar `.\testar.cmd api -Rede` se o endereço e o APK continuarem válidos.

## 4. Conferir login e persistência

| Perfil escolhido | E-mail de demonstração | Senha pública de teste |
| --- | --- | --- |
| Paciente | `paciente@linkhealth.test` | `TesteApp123!` |
| Nutricionista | `nutricionista@linkhealth.test` | `TesteApp123!` |

As contas têm vínculo ativo e dados de exemplo. Entre como paciente, abra o resumo, registre água e consulte o registro após reabrir o app. Reinicie o ambiente no mesmo modo e faça nova consulta para conferir persistência no servidor. Entre como nutricionista e abra a ficha do paciente vinculado. Para cadastro e convites, use contas fictícias separadas e siga os [roteiros de teste](qualidade.md).

## 5. Acompanhar e resolver falhas

~~~powershell
.\testar.cmd status
.\testar.cmd diagnostico
.\testar.cmd parar
~~~

`status` mostra a situação do ambiente. `diagnostico` mostra a rede, a URL e os comandos de firewall. `parar` encerra a API e o PostgreSQL de testes preservando os dados. Logs, APKs e dados ficam em `%LOCALAPPDATA%\LinkHealth\Testes\<identificador-do-clone>`. O arquivo `.url.txt` ao lado do APK registra o endereço compilado.

| Sintoma | O que conferir |
| --- | --- |
| `testar.cmd` não encontrado | Abra a raiz que contém `App` e `backend`. |
| Java, PostgreSQL ou SDK ausente | Confira os caminhos, a API 37, a toolchain JDK 25 e as licenças do SDK. |
| Celular `unauthorized` ou só carregando | Desbloqueie, use cabo de dados e aceite o diálogo. Se preciso, revogue as autorizações de depuração e reconecte. |
| Funciona com cabo e para sem ele | Confirme `api -Rede` e reinstale o APK de rede. O APK ADB depende de encaminhamento. |
| Navegador não conecta | Confira escuta da API, IP/porta, firewall e isolamento ou VPN. |
| Navegador responde 401, app falha | Confira a URL do APK, a permissão de rede local e o perfil/credenciais escolhidos. |
| Falha de porta, banco ou build | Leia `api-error.log`, `postgres.log`, `backend-build.log` ou `android-build.log` conforme a etapa. |
| Emulador travado ou com tela preta | Use Cold Boot no Device Manager e repita `app`. |

Ao pedir ajuda, informe o comando, a etapa, o erro e a saída de `status` e `diagnostico`. Oculte dados pessoais, tokens e segredos. Mantenha `ambiente.json` e `.env` sob acesso restrito.

Para desenvolvimento sem o script, veja a [configuração manual do backend e do APK](operacao.md).
