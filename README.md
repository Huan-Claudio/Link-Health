# Link-Health

Para começar, leia o [README de inicialização](README_INICIALIZACAO.md): ele explica
como iniciar o banco e a API, instalar o aplicativo e usar o celular sem cabo,
mantendo o notebook ligado como servidor na mesma rede.

Cadastro, validação do perfil no login, sessão automática e edição de dados/imagem:
[roteiro da etapa 2](ETAPA_2_CADASTRO_LOGIN_PERFIL.md).

Busca de pacientes, envio e aceite de convites e vínculo com o nutricionista:
[roteiro da etapa 3](ETAPA_3_CONVITES_E_VINCULO.md).

Edição do plano, marcações, anotações e histórico por data:
[roteiro da etapa 4](ETAPA_4_PLANO_ALIMENTAR_E_HISTORICO.md).

Fotos de evolução nas quatro vistas, recuperação por data e compatibilidade
com registros anteriores: [roteiro da etapa 5](ETAPA_5_FOTOS_DE_EVOLUCAO.md).

Lembretes de refeições para o paciente, avisos de aceite para o nutricionista e permissões do Android:
[roteiro de notificações de refeições](ETAPA_5_NOTIFICACOES_DE_REFEICOES.md).

## Como rodar os testes no seu computador

No GitHub Desktop, receba as alterações pela branch combinada com a equipe: **Fetch origin** e depois **Pull origin**, quando aparecer.

### 1. Abra o PowerShell na raiz do projeto

É a pasta **Link-Health**, onde estão `testar.cmd`, `App` e `backend`:

```text
Link-Health/
├── testar.cmd
├── scripts/
├── App/
├── backend/
├── README.md
└── TESTAR_EM_2_COMANDOS.md
```

Os comandos abaixo são executados nessa pasta, acima de `App` e `backend`.

**No computador do Felipe**, o `cd` é:

```powershell
cd "C:\Users\felip\OneDrive\Documents\api\Link-Health"
```

**Nos outros computadores**, use o caminho do próprio clone. Por exemplo, se clonou em `C:\Projetos\Link-Health`:

```powershell
cd "C:\Projetos\Link-Health"
```

Para confirmar a pasta atual, execute `dir testar.cmd`. O arquivo deve aparecer na listagem. Se aparecer “arquivo não encontrado”, confira o caminho usado no `cd`.

### 2. Inicie o ambiente e depois o aplicativo

No mesmo PowerShell, execute:

```powershell
.\testar.cmd api
```

Aguarde a mensagem **API de testes pronta** e o comando terminar. Ele prepara o PostgreSQL separado, as tabelas, a API e as contas de demonstração. Depois execute, na mesma pasta:

```powershell
.\testar.cmd app
```

O segundo comando abre o emulador, compila, instala e inicia o app. Se já houver um dispositivo conectado e autorizado, ele é utilizado. A primeira execução pode levar alguns minutos para baixar dependências e compilar.

### 3. Entre com uma conta de teste

| Perfil no login | E-mail | Senha de demonstração |
| --- | --- | --- |
| Paciente | `paciente@linkhealth.test` | `TesteApp123!` |
| Nutricionista | `nutricionista@linkhealth.test` | `TesteApp123!` |

As contas já têm vínculo ativo, meta de água de 3 litros e exemplos para testar compras, produtos e refeições. Fotos e peso podem ser registrados pela interface. Os dados ficam no computador de quem está testando.

## Pré-requisitos da primeira instalação

- Windows com Android Studio e Java/JBR.
- SDK 37, Platform-Tools e licenças do SDK aceitas; emulador configurado no Device Manager ou celular por USB com Depuração USB autorizada.
- PostgreSQL instalado. O script usa os executáveis para criar uma instância própria, sem pedir a senha do banco normal.
- Internet para baixar dependências na primeira compilação.

Com essas ferramentas preparadas, os scripts fazem a configuração local: não é necessário criar banco ou contas nem editar `.env` manualmente.

## Conferir ou encerrar

Execute também na raiz do projeto:

```powershell
.\testar.cmd status
.\testar.cmd parar
```

`status` mostra se a API está pronta. `parar` encerra a API e o PostgreSQL de testes, preservando os dados. Para voltar a testar, repita `api` e `app`.

O roteiro completo, incluindo testes dentro do app e solução de erros, está em [TESTAR_EM_2_COMANDOS.md](TESTAR_EM_2_COMANDOS.md), nesta mesma pasta.

## Celular na mesma rede, sem cabo após instalar

Na raiz do clone, inicie a API com `.\testar.cmd api -Rede` e instale com
`.\testar.cmd app -Rede -Celular`. O USB é necessário apenas para essa instalação;
depois o aplicativo acessa o IP do computador pelo Wi-Fi. O computador e a API
precisam continuar ligados. O PostgreSQL de testes permanece acessível somente no PC.
`-Celular` seleciona somente o aparelho físico e exige autorização de Depuração USB;
um emulador aberto não será utilizado em seu lugar.

Execute `.\testar.cmd diagnostico` para conferir IP, porta e os comandos de
firewall que exigem um PowerShell como administrador. O script não muda o firewall
nem o perfil da rede automaticamente. `.\testar.cmd apk -Rede` gera o APK sem
precisar conectar um dispositivo ao computador.

Pré-requisitos, instalação, teste sem cabo e solução de problemas:
[TESTAR_NO_CELULAR.md](TESTAR_NO_CELULAR.md). Esta preparação está na branch `back-end`.
