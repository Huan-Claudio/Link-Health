# Arquitetura e dados

[Voltar ao índice](../README.md)

~~~mermaid
flowchart LR
    Android["Android · Java e layouts XML"] -->|REST / JSON e multipart| API["API · Spring Boot"]
    Android --> Cache["Room · cache local"]
    API -->|JPA / Hibernate| PG["PostgreSQL · perfil postgres"]
    API --> Mem["Repositórios em memória · perfil local"]
    PG --- Flyway["Flyway · migrações versionadas"]
~~~

## Componentes

| Componente | Localização | Responsabilidade |
| --- | --- | --- |
| Interface Android | `App/app/src/main/java/br/edu/pucgoias/app/ui` e `App/app/src/main/res` | Activities, ViewModels, adapters, layouts e strings |
| Cliente e cache | `App/app/src/main/java/br/edu/pucgoias/app/data` | Sessão, chamadas remotas, cache Room e armazenamento local de imagens |
| Lembretes | `App/app/src/main/java/br/edu/pucgoias/app/reminders` | Agendamento e entrega de lembretes no Android |
| REST | `backend/src/main/java/br/edu/pucgoias/linkhealth/api` | Controllers, DTOs, validação dos contratos e respostas |
| Serviços | `backend/src/main/java/br/edu/pucgoias/linkhealth/service` | Autorização de negócio, fluxos clínicos e operações de domínio |
| Persistência e segurança | Pacotes `domain`, `infrastructure` e `config` do backend | Entidades, repositórios, filtros de autenticação, controle de acesso e armazenamento |
| Automação Windows | `testar.cmd` e `scripts/` | Provisionamento da demonstração, builds, instalação e diagnóstico |

Android usa Java com compatibilidade de fonte 11, Android Gradle Plugin 9.3.3, Room e View Binding. O backend usa Java 17, Spring Boot 3.5.0, Spring Security e springdoc. Ambos usam o Gradle Wrapper 9.5.0. A dica de hidratação consulta a Open-Meteo pelo cliente Android.

## Modelo lógico

| Grupo | Relações e ciclo de vida |
| --- | --- |
| Identidade | Contas têm papel de paciente ou nutricionista. A conta tem sessões, imagem de perfil e preferências de notificação. |
| Acompanhamento | Vínculos conectam duas contas de papéis diferentes. O aceite habilita o acesso clínico conforme a operação. Avisos de aceite são associados ao nutricionista. |
| Plano alimentar | Planos pertencem ao vínculo. Refeições pertencem ao plano e contêm itens. Rascunhos e versões publicadas sustentam consultas históricas. |
| Registros diários | Água, refeições, peso e anotações são associados ao paciente. Consultas atuais de histórico aceitam contexto de data/fuso conforme o contrato da rota. |
| Compras e produtos | Entradas vinculadas ao paciente. Itens de compras têm estado de compra. |
| Evolução | Avaliação agrega peso e fotos por posição. Fotos avulsas permanecem compatíveis com registros anteriores. |

O perfil `postgres` usa Flyway para aplicar [migrações V1 a V18](../backend/src/main/resources/db/migration/) e Hibernate para validar o esquema. A V16 introduz as quatro vistas, a V17 adiciona preferências de notificação e a V18 adiciona avisos de aceite. O perfil `local` usa dados de domínio em memória. O armazenamento local das fotos é tratado separadamente.

Os serviços verificam a identidade do paciente e o vínculo ativo nas operações clínicas do app. A autorização da rota e a autorização sobre um registro são verificações distintas. Veja a [referência da API](api.md) e a [operação segura](operacao.md).
