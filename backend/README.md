# Link Health API

Revisão atual de uso: [água, objetivo e avaliação com três fotos e peso](../MELHORIAS_AGUA_E_EVOLUCAO.md).

Backend REST do Link Health, separado do aplicativo Android em `App/`.

Entrega atual da parte do Felipe: [integração completa](../INTEGRACAO_ETAPA_3_ESCOPO_COMPLETO.md). Roteiro de testes e resultados: [TESTES_ESCOPO_FELIPE.txt](TESTES_ESCOPO_FELIPE.txt).

## Recursos implementados

- API HTTP com Spring Boot;
- validação de requisições e respostas de erro JSON consistentes;
- documentação OpenAPI em `/swagger-ui.html` e contrato JSON em `/api-docs`;
- perfil `postgres` preparado por variáveis de ambiente, sem conexão ativada por padrão;
- lista de compras e produtos recomendados por paciente.
- registros de água, refeições realizadas e peso por paciente.
- fotos de evolução corporal: registro, envio, consulta e exclusão criptografados.

No perfil `local` (padrão), os dados ficam somente em memória para permitir a integração inicial sem banco. Ao ativar o perfil `postgres`, a API usa PostgreSQL e executa as migrações do Flyway.

## Rotas da etapa 2

As rotas usam o identificador do paciente até que a autenticação e o vínculo nutricionista-paciente sejam entregues pela parte responsável.

| Método | Rota | Função |
| --- | --- | --- |
| `GET` | `/api/v1/patients/{patientId}/shopping-items` | Lista itens de compra |
| `POST` | `/api/v1/patients/{patientId}/shopping-items` | Adiciona item |
| `PATCH` | `/api/v1/patients/{patientId}/shopping-items/{itemId}` | Edita item |
| `PATCH` | `/api/v1/patients/{patientId}/shopping-items/{itemId}/purchase-status` | Marca/desmarca como comprado |
| `DELETE` | `/api/v1/patients/{patientId}/shopping-items/{itemId}` | Remove item |
| `GET` | `/api/v1/patients/{patientId}/recommended-products` | Lista produtos recomendados |
| `POST` | `/api/v1/patients/{patientId}/recommended-products` | Adiciona produto |
| `PATCH` | `/api/v1/patients/{patientId}/recommended-products/{productId}` | Edita produto |
| `DELETE` | `/api/v1/patients/{patientId}/recommended-products/{productId}` | Remove produto |
| `GET/POST` | `/api/v1/patients/{patientId}/water-intakes` | Consulta/registra consumo de água |
| `PATCH/DELETE` | `/api/v1/patients/{patientId}/water-intakes/{intakeId}` | Edita/remove registro de água |
| `GET/POST` | `/api/v1/patients/{patientId}/meal-records` | Consulta/registra refeições realizadas |
| `PATCH/DELETE` | `/api/v1/patients/{patientId}/meal-records/{recordId}` | Edita/remove registro de refeição |
| `GET/POST` | `/api/v1/patients/{patientId}/weight-records` | Consulta/registra peso |
| `PATCH/DELETE` | `/api/v1/patients/{patientId}/weight-records/{recordId}` | Edita/remove registro de peso |

O endpoint de água aceita opcionalmente `?date=yyyy-MM-dd`, com a data interpretada em UTC.

As avaliações atuais enviam as quatro vistas e o peso juntos por
`evolution-assessments`. Veja o [roteiro da etapa 5](../ETAPA_5_FOTOS_DE_EVOLUCAO.md).
As rotas abaixo continuam disponíveis para registros avulsos anteriores.
A API aceita JPEG/PNG reais, de até 5 MB, e mantém o conteúdo criptografado
fora do repositório. O status muda de PENDING_UPLOAD para STORED após o envio.

## Rotas de fotos avulsas

| Método | Rota | Função |
| --- | --- | --- |
| GET | /api/v1/patients/{patientId}/evolution-photos | Lista os registros das fotos |
| POST | /api/v1/patients/{patientId}/evolution-photos | Cria o registro pendente |
| POST | /api/v1/patients/{patientId}/evolution-photos/{photoId}/content | Envia o campo multipart file |
| GET | /api/v1/patients/{patientId}/evolution-photos/{photoId}/content | Exibe a imagem enviada |
| DELETE | /api/v1/patients/{patientId}/evolution-photos/{photoId} | Remove o registro e o arquivo |

As fotos são criptografadas com AES-256-GCM antes de ir para o armazenamento.
No perfil local, ficam fora do projeto na pasta AppData/Local/LinkHealth/evolution-photos.
No perfil postgres, os bytes criptografados ficam na tabela evolution_photo_files.

Veja SEGURANCA_BACKEND_EXPLICADA.md para entender, em linguagem simples, cada
camada de proteção, o efeito para o usuário e como executar os testes.

## Executar localmente

Requer Java 17 ou superior. Antes da primeira execução, copie .env.example para
.env e preencha uma chave de API e uma chave de criptografia. O arquivo .env é
lido pela aplicação, mas não é enviado ao Git.

Todas as rotas da API passam a exigir o cabeçalho X-API-Key. No Swagger, use o
botão Authorize e informe a mesma chave configurada em LINK_HEALTH_API_KEY.

A partir desta pasta, use o Gradle Wrapper já versionado no projeto Android:

```powershell
..\App\gradlew.bat test
..\App\gradlew.bat bootRun
```

Com a aplicação ativa, consulte `http://localhost:8080/swagger-ui.html`.

## PostgreSQL futuro

O perfil padrão não configura nem abre conexão com banco. Quando o banco for disponibilizado, copie `.env.example`, defina as variáveis sem incluí-las no Git e ative o perfil `postgres`. A inclusão de JPA, Flyway e das migrações ocorrerá junto aos primeiros recursos persistidos.
