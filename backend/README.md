# API do Link-Health

API REST em Java 17, Spring Boot, Spring Security e Spring Data JPA. O perfil padrão é `postgres`, com PostgreSQL e migrações Flyway. O perfil explícito `local` mantém os dados de domínio em memória para desenvolvimento.

| Área | Documento |
| --- | --- |
| Iniciar a API e o banco de demonstração | [Guia de execução](../docs/execucao.md) |
| Rodar manualmente e configurar variáveis | [Configuração e operação](../docs/operacao.md) |
| Consultar rotas, autenticação e erros | [Referência REST](../docs/api.md) |
| Entender os dados e as migrações | [Arquitetura](../docs/arquitetura.md) |
| Executar testes locais e PostgreSQL | [Testes e manutenção](../docs/qualidade.md) |

Com a API ativa, `/swagger-ui.html` abre a interface interativa e `/api-docs` fornece o contrato gerado. A rota `/api/v1/health` requer chave administrativa. O app usa sessão Bearer.

[Voltar ao índice do projeto](../README.md)
