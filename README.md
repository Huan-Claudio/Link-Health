# Link-Health

Aplicativo Android para acompanhamento nutricional. Pacientes consultam o plano alimentar, registram sua rotina e acompanham a evolução corporal. Nutricionistas gerenciam vínculos e planos e acompanham os registros dos pacientes vinculados.

## Primeira execução

No Windows, prepare o Android Studio com SDK 37, Java/JBR e PostgreSQL. Abra o PowerShell na raiz do clone, na pasta que contém `testar.cmd`.

~~~powershell
.\testar.cmd api
~~~

Aguarde **API de testes pronta**. Em seguida, para abrir no emulador ou num aparelho conectado por ADB:

~~~powershell
.\testar.cmd app
~~~

Para usar um celular por Wi-Fi sem cabo, siga o [guia de execução](docs/execucao.md). Ele cobre instalação por USB ou APK, configuração de rede, contas de demonstração e solução de problemas.

## Documentação

| Seção | Conteúdo |
| --- | --- |
| [Execução local](docs/execucao.md) | Pré-requisitos, emulador, celular por Wi-Fi, diagnóstico e encerramento |
| [Guia funcional](docs/produto.md) | Perfis, convites, planos, registros, evolução e notificações |
| [Arquitetura e dados](docs/arquitetura.md) | Componentes, fluxo de dados, persistência e estrutura do repositório |
| [Referência da API](docs/api.md) | Autenticação, rotas, uploads, erros e exemplo de integração |
| [Configuração e operação](docs/operacao.md) | Variáveis, execução manual, segurança, backup e requisitos de implantação |
| [Testes e manutenção](docs/qualidade.md) | Suítes automatizadas, roteiro de aceitação e cuidados ao evoluir o sistema |

Os roteiros históricos por etapa estão vinculados na seção de testes. A aplicação Android fica em `App/`, a API em `backend/` e a automação Windows em `scripts/`.
