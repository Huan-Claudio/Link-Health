# Plano alimentar e histórico — etapa 4

## Preparar o teste

Use a branch `back-end`. Os pré-requisitos e a instalação estão em
[README_INICIALIZACAO.md](README_INICIALIZACAO.md).

No PowerShell, na raiz do projeto, execute nesta ordem:

```powershell
.\testar.cmd api
.\testar.cmd app
```

Aguarde cada comando terminar. A API aplica a migração Flyway V15, preservando
os dados anteriores. O segundo comando instala a versão atualizada do aplicativo
no emulador ou dispositivo autorizado.

Para usar o celular sem cabo, mantenha o computador e a API ligados, na mesma
rede do celular, e siga [TESTAR_NO_CELULAR.md](TESTAR_NO_CELULAR.md):
`api -Rede` e `app -Rede -Celular`. A instalação inicial continua necessária.
As alterações desta etapa não mudam essa configuração.

## Testar com nutricionista e paciente

1. Cadastre ou use uma conta de cada perfil. Se forem contas novas, o nutricionista
   pesquisa o CPF/e-mail do paciente, envia um convite e o paciente aceita.
2. Como nutricionista, abra a ficha desse paciente e a edição do plano alimentar.
   Adicione uma refeição, escolha o horário, adicione ao menos um alimento e toque
   em **Salvar Alterações**. Uma única refeição já pode ser publicada.
3. Entre como paciente e abra **Meu Plano Alimentar**. Confira horário, nome e
   alimentos. Toque no check para marcar a refeição.
4. Feche e reabra o app, sem sair da conta. A marcação deve continuar. Desmarque
   e reabra novamente: o estado também deve permanecer.
5. Use **Adicionar anotação** para registrar o que comeu a mais ou a menos.
   Abra novamente o diálogo: o texto deve voltar. É possível editar, cancelar
   sem salvar ou apagar o texto e salvar para limpar a anotação.
6. No **Registro diário**, confira a refeição feita/não feita e as anotações.
   O nutricionista vê os mesmos registros pela ficha do paciente.
7. Como nutricionista, altere horário e alimento e salve. Ao retornar à tela do
   plano do paciente, os dados devem atualizar sem perder a marcação da refeição.
   Não há atualização instantânea enquanto a tela permanece aberta: saia dela
   e entre novamente para consultar as mudanças.
8. Inclua outras refeições e depois remova uma. A remoção deve aparecer para
   o paciente mesmo quando restarem duas, uma ou nenhuma refeição.
9. Repita com outro paciente vinculado: seus planos e registros devem ser
   independentes. Um nutricionista sem vínculo não pode editar esses planos.
10. No dia seguinte, confira o dia anterior no diário. Edite ou remova refeições
    do plano atual: nomes, horários, alimentos, marcações e observações dos dias
    anteriores devem permanecer associados à versão daquele dia.

Sair explicitamente da conta encerra a sessão. Fechar o aplicativo mantém a
sessão e não apaga registros. O banco fica no computador: o servidor precisa
estar acessível para consultar e salvar. Não há fila de gravação de refeições
sem conexão; em caso de falha, atualize a tela antes de tentar novamente.

## Como os dados são preservados

- Planos publicados permanecem imutáveis. A edição parte de uma cópia e salva
  o card completo junto da publicação em uma transação. Refeições existentes
  precisam ter ao menos um alimento; um plano vazio representa a remoção da
  última refeição.
- Cada refeição mantém uma identidade entre cópias do plano. A marcação usa
  essa identidade e a data, sem comparar nomes. Refeições com nomes iguais
  continuam independentes.
- Desmarcar grava **não realizada** no mesmo registro, preservando observações.
  Repetir o envio do mesmo estado não duplica o registro.
- A anotação do dia tem armazenamento próprio por paciente/data e não aumenta
  a contagem de refeições. Anotações antigas, antes armazenadas como uma
  refeição chamada “Anotação do dia”, continuam sendo lidas e não são apagadas.
- O servidor verifica o paciente autenticado e o vínculo do nutricionista.
  Alterações e marcações do mesmo paciente são serializadas no PostgreSQL;
  índices impedem marcações duplicadas no mesmo dia.

## Virada do dia e dados antigos

O aplicativo usa **America/Sao_Paulo**. O servidor mantém a data/hora de publicação
e de substituição do plano, além do encerramento do vínculo. Para cada data,
o diário consulta a última versão que esteve vigente naquele dia e combina suas
refeições com as marcações e anotações do paciente. Refeições registradas que
saíram do plano durante o dia continuam disponíveis no histórico.

Não existe tarefa obrigatória à meia-noite. Dias cobertos por um plano aparecem
mesmo sem marcações, com as refeições como não realizadas. Isso também funciona
se o computador estava desligado na virada do dia: o histórico é calculado das
versões e dos registros persistidos, sem criar cópias diárias duplicadas.
Os limites são datas locais no fuso, sem assumir que todo dia tem 24 horas.

Antes da V15 o sistema não armazenava a data de publicação dos planos.
A migração começa a cobertura conhecida do plano atualmente ativo na data da
atualização. Para datas antigas sem essa informação, o diário conserva as
refeições e observações realmente registradas, sem inventar refeições não feitas
nem associar versões antigas por semelhança de nome.

## API e manutenção

- `POST /api/v1/meal-plans/{id}/save-meal`: salva uma refeição completa de um
  rascunho e publica a versão. Requer nutricionista vinculado.
- `DELETE /api/v1/meal-plans/{id}/meals/{mealId}?publish=true`: remove e publica.
- `POST /api/v1/patients/{id}/meal-completions`: define
  `plannedMealId`, `completed` e, opcionalmente, `date`.
- `GET/POST /api/v1/patients/{id}/daily-notes`: consulta ou grava a anotação
  (`notes`, com até 500 caracteres; `date` opcional).
- `GET /api/v1/patients/{id}/records-history`: retorna refeições, alimentos,
  horários, estado, observações e indicador de cobertura conhecida por data.

As rotas anteriores de rascunhos e registros continuam disponíveis. As novas
gravações usam sessão móvel; nenhuma chave administrativa é incluída no APK.
Não é necessário executar SQL manualmente nem recriar o banco.

## Verificações realizadas nesta etapa

- Servidor: **120 testes aprovados**, incluindo **56 com PostgreSQL real**,
  sem falhas ou testes ignorados. Incluem permissões, separação entre pacientes,
  repetição concorrente, edição, remoção, observações, virada do dia e dados legados.
- Emulador: **4 fluxos novos aprovados** pela interface e **6 testes de regressão**
  dos convites aprovados.
- Persistência: **2 fases aprovadas**, separadas por encerramento real do processo
  Android e reinicialização da API. Sessão, plano, marcação e anotação foram recuperados.
- Comandos normais: `testar.cmd api` e `testar.cmd app` concluíram; **2 testes de
  conexão/login/leitura** passaram contra esse ambiente atualizado.
- Android: compilação debug, **3 testes JVM aprovados** e Lint com **0 erros**;
  permanecem **144 avisos**.
- Migração: teste automático V14 → V15 aprovado. Na cópia do banco existente e
  na atualização do ambiente local, os dados anteriores de **17 tabelas**
  mantiveram as mesmas assinaturas. O arquivo `backend/.env` foi preservado.

A virada do dia foi verificada com relógio controlado nos testes do servidor;
não foi necessário aguardar uma meia-noite real. Não houve teste em celular físico.
Os testes sintéticos usaram bancos/schemas exclusivos.
