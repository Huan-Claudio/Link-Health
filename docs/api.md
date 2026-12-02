# Referência da API REST

[Voltar ao índice](../README.md)

A base é `/api/v1`. Consulte `/swagger-ui.html` e `/api-docs` na API ativa para obter o contrato OpenAPI com esquemas e parâmetros. Os [controllers](../backend/src/main/java/br/edu/pucgoias/linkhealth/api/) definem as validações da versão instalada.

## Autenticação e primeiro acesso

`POST /auth/register` e `POST /auth/mobile-session` são públicos. Na criação da sessão móvel, envie `email`, `password` e `role` (`PACIENTE` ou `NUTRICIONISTA`) como JSON para obter `accessToken` e `expiresAt`. Depois envie `Authorization: Bearer <accessToken>` nas rotas móveis. `GET /health` e `POST /auth/login` pertencem ao fluxo por `X-API-Key`. As operações móveis também verificam papel, titularidade e vínculo quando aplicável.

Exemplo para a demonstração local. Substitua a porta pela porta da API.

~~~powershell
$base = 'http://127.0.0.1:18080/api/v1'
$body = @{email='paciente@linkhealth.test'; password='TesteApp123!'; role='PACIENTE'} | ConvertTo-Json
$session = Invoke-RestMethod -Method Post -Uri "$base/auth/mobile-session" -ContentType 'application/json' -Body $body
Invoke-RestMethod -Uri "$base/me" -Headers @{Authorization="Bearer $($session.accessToken)"}
~~~

## Rotas por domínio

| Domínio | Rotas relativas a `/api/v1` |
| --- | --- |
| Saúde | `GET /health` |
| Cadastro e sessão | `POST /auth/register`, `/auth/login`, `/auth/mobile-session`, `/auth/logout` |
| Perfil | `GET/PATCH /me`, `POST /me/profile-image`, `PATCH /me/avatar`, `GET /me/profile-image/content` |
| Busca | `GET /patients/search?query=...` |
| Vínculos | `POST /follow-ups`, `POST /follow-ups/{id}/response` e `/follow-ups/{id}/deactivate`, `PATCH /follow-ups/{id}`, `GET /me/follow-ups`, `/nutritionists/{id}/follow-ups` e `/patients/{id}/follow-ups` |
| Planos | `GET/POST /follow-ups/{followUpId}/meal-plans`, `GET/DELETE /meal-plans/{planId}`, `POST /meal-plans/{planId}/activate` e `/meal-plans/{planId}/copy` |
| Refeições do plano | Sob `/meal-plans/{planId}`, `POST /meals` e `/save-meal`, `PUT/DELETE /meals/{mealId}`, `POST /meals/{mealId}/items`, `PUT/DELETE /meals/{mealId}/items/{itemId}` |
| Avisos | `GET/PATCH /me/notification-preferences`, `GET /me/meal-reminders` e `/me/invitation-acceptances`, `POST /me/invitation-acceptances/acknowledgements` |
| Produtos por nutricionista | `GET /nutritionists/me/recommended-product-patients` |

As rotas abaixo usam o prefixo complementar `/patients/{patientId}`.

| Recurso | Rotas relativas ao paciente |
| --- | --- |
| Compras | `GET/POST /shopping-items`, `PATCH/DELETE /shopping-items/{itemId}`, `PATCH /shopping-items/{itemId}/purchase-status` |
| Produtos | `GET/POST /recommended-products`, `PATCH/DELETE /recommended-products/{productId}` |
| Água | `GET/POST /water-intakes`, `PATCH/DELETE /water-intakes/{intakeId}`, `POST /water-intakes/daily-total` e `/water-intakes/adjustment` |
| Peso e refeições | `GET/POST /weight-records` e `/meal-records`, `PATCH/DELETE /weight-records/{recordId}` e `/meal-records/{recordId}` |
| Resumo e histórico | `GET /records-summary`, `/records-history` e `/planned-meals` |
| Marcações e anotações | `POST /meal-completions`, `GET/POST /daily-notes` |
| Configuração do cuidado | `GET/PATCH /care-settings` |
| Avaliações | `GET/POST /evolution-assessments`, `DELETE /evolution-assessments/{id}` |
| Fotos avulsas | `GET/POST /evolution-photos`, `GET/POST /evolution-photos/{photoId}/content`, `DELETE /evolution-photos/{photoId}` |

Uma avaliação nova usa multipart com `details` em JSON e imagens em `front`, `back`, `rightSide` e `leftSide`. Há compatibilidade com o campo legado `side`. Foto avulsa usa a parte `file`. O limite é 5 MB por arquivo e 21 MB por requisição multipart.

## Respostas

| Status | Interpretação |
| --- | --- |
| 200 / 201 / 204 | Sucesso, criação ou sucesso sem corpo conforme a rota |
| 400 | Dados, parâmetros ou formato inválidos |
| 401 | Autenticação ausente ou inválida |
| 403 | Acesso proibido |
| 404 | Recurso não encontrado |
| 409 | Conflito com o estado atual, conforme a operação |
| 429 | Limite de requisições atingido |

O envelope de erro prevê `timestamp`, `status`, `code`, `message`, `path` e `issues`. Para consultas por data e fuso, siga os parâmetros da rota no OpenAPI.
