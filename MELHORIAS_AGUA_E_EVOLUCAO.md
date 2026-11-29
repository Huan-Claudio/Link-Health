# Ajustes de uso — água, evolução corporal e refeições

Esta revisão atende ao fluxo esclarecido pelo Felipe depois dos testes no aplicativo. Substitui a apresentação anterior de fotos e peso separados para os novos registros de evolução.

## Água e acompanhamento

A barra já utilizava verde, mas permanecia vazia quando o acompanhamento não tinha meta. Agora o nutricionista pode abrir a ficha real do paciente e tocar em **Editar meta**, ou no card do objetivo, para definir **objetivo** e **meta diária em litros**. O backend confere se o nutricionista autenticado possui acompanhamento ativo com aquele paciente; o aplicativo não envia uma chave administrativa ou um ID de nutricionista escolhido pelo cliente.

Na home do paciente ficam **500 ml**, **1 L** e **Personalizado**. Dentro de Personalizado há duas ações distintas: adicionar uma quantidade e corrigir o total consumido no dia. A correção é explícita e substitui o total; não significa retirar água do corpo. Não há mais botões de diminuir na home.

Com meta de 3 L, 500 ml preenchem 17% da barra; ao atingir ou superar a meta, ela fica completa. Sem meta, o consumo continua sendo salvo e a tela informa que a meta não foi definida, sem inventar um valor de referência.

`POST /api/v1/patients/{id}/water-intakes/daily-total` faz a correção de forma transacional, preservando os registros compatíveis e ajustando a diferença. `GET/PATCH .../care-settings` consulta/atualiza objetivo e meta do acompanhamento ativo do nutricionista autenticado.

## Avaliação corporal: quatro vistas e peso juntos

A etapa 5 conecta os quatro espaços da grade existente. O roteiro atualizado
está em [ETAPA_5_FOTOS_DE_EVOLUCAO.md](ETAPA_5_FOTOS_DE_EVOLUCAO.md).

1. O paciente abre **Evolução Corporal → Nova avaliação · fotos e peso**.
2. Adiciona **Vista frontal**, **Vista posterior**, **Vista lateral direita** e
   **Vista lateral esquerda**, pela câmera ou galeria. Pode trocar cada imagem antes de salvar.
3. Depois das quatro fotos aparece o campo de peso.
4. **Salvar evolução** envia as quatro imagens e o peso na mesma operação, com
   o mesmo paciente e a mesma data/hora.
5. O card conserva a grade, o peso e a data. **Ver fotos** abre o álbum; as setas,
   o gesto horizontal e o toque na miniatura acessam as vistas correspondentes.
6. **Remover avaliação** remove o conjunto completo, preservando os outros registros.

A V12 introduziu as avaliações de três fotos. A **V16** adiciona as duas laterais
explícitas sem apagar os registros antigos ou renomear sua lateral por suposição.
O armazenamento criptografado existente continua sendo utilizado. Cada JPEG/PNG
é validado e pode ter até 5 MB; o conjunto multipart pode ter até 21 MB.

O salvamento é transacional e utiliza identificador e assinatura de conteúdo
para impedir duplicação ao repetir o envio após uma falha de comunicação.
O rascunho sobrevive à recriação da Activity, mas não é uma fila persistente de
envio sem conexão após encerrar o processo.

Avaliações antigas de três fotos continuam acessíveis, com a lateral identificada
como **Vista lateral (registro anterior)**. Fotos e pesos anteriores ao agrupamento
permanecem em **Ver registros anteriores**, sem associações por suposição.

## Refeições e recomendações

A tela de refeições mantém o cadastro avulso, as marcações do plano publicado e os botões de editar/remover. O diário passou a mostrar cards com nome, data e observação somente quando preenchida, com ações lado a lado. O botão Atualizar e o aviso permanente Dados atualizados foram retirados; as consultas acontecem ao abrir/retornar e após salvar. Tentar novamente aparece somente se uma consulta falhar.

Os produtos continuam sendo cadastrados em **Ficha do paciente → Editar Produtos Recomendados**, com nome, preço e link. O paciente os consulta na Lista de Compras e abre o link de compra. Quando a consulta confirma uma lista vazia, a interface explica que ainda não existem recomendações. Falha de conexão não é tratada como confirmação de ausência de produtos.

## Classes novas

- `EvolutionAssessment`, repositórios local/PostgreSQL, `EvolutionAssessmentService` e `EvolutionAssessmentController`: associação, validação, gravação conjunta, repetição segura e remoção da avaliação.
- `AssessmentRequest`: validação dos dados recebidos junto às três imagens.
- `AssessmentDraftViewModel`, `NovaEvolucaoActivity`: seleção das quatro vistas, rascunho, peso e envio único no Android.
- `EvolutionBook`: miniaturas e álbum autenticado conforme as posições de cada registro, incluindo os anteriores de três fotos.
- `CareSettingsController` e `CareSettingsDialog`: objetivo e meta editáveis pelo nutricionista vinculado.
- `DailyWaterTotalRequest`, `WaterDialog`: correção explícita ou adição personalizada de água.

Resultados e roteiro atualizados: `backend/TESTES_ESCOPO_FELIPE.txt`. A revisão não implementa envio/aceitação de convites nem autoria de planos alimentares.

## Resultados da revisão inicial, anterior à etapa 5

Os resultados atuais das quatro vistas estão no roteiro da etapa 5.

- Backend completo: 62 aprovados, incluindo 24 testes PostgreSQL reais; nenhuma falha ou caso ignorado nessa execução.
- Comando comum sem banco de testes configurado: 38 aprovados e 24 PostgreSQL ignorados por condição; build concluído.
- Regressão HTTP real: 147 verificações aprovadas.
- Android, suíte dedicada: 15 aprovados, sem falhas ou casos ignorados. Inclui configuração da meta de 3 L na ficha, 500 ml preenchendo 17% da barra, produto visível para o paciente, envio conjunto, álbum de três páginas, cancelamento sem dados parciais e repetição sem duplicar.
- Android, suíte geral: 20 de 21 aprovados. A única falha continua sendo a seta de voltar na tela de convites (`TelasPacienteTest.aceitarUltimoConviteMostraEstadoVazio`), fora deste escopo. O teste não foi removido nem apresentado como aprovado.
- Compilação debug, testes JVM e Lint concluídos sem erros; permanecem avisos de análise estática.
- Conferência manual no emulador: as três posições foram escolhidas pela galeria, a frente foi substituída por captura da câmera, e a avaliação foi salva com peso. A navegação por gesto passou por Frente, Lado e Costas. A barra verde foi conferida visualmente com 500/3000 ml.
- PostgreSQL de desenvolvimento: inicialização da versão nova e migração V12 confirmadas, sem inserir contas ou avaliações sintéticas nesse banco. Os dados de teste foram criados em banco separado.
