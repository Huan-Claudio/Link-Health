# Fotos de evolução — etapa 5

As novas avaliações utilizam os quatro espaços que já existiam na interface,
com a mesma ordem nos cards e no álbum:

1. **Vista frontal**.
2. **Vista posterior**.
3. **Vista lateral direita**.
4. **Vista lateral esquerda**.

O peso continua integrado à avaliação, como no fluxo anterior. As quatro fotos
e o peso são gravados juntos, associados ao paciente e à mesma data/hora.

## Iniciar e testar no aplicativo

Os pré-requisitos estão no [README de inicialização](README_INICIALIZACAO.md):
Android Studio/SDK 37, Java/JBR e PostgreSQL. Na raiz do projeto, execute nesta ordem:

```powershell
.\testar.cmd api
.\testar.cmd app
```

Aguarde cada comando terminar. A migração Flyway V16 é aplicada automaticamente,
sem recriar o banco. O segundo comando instala a versão atualizada do aplicativo.
O uso no celular sem cabo continua seguindo [TESTAR_NO_CELULAR.md](TESTAR_NO_CELULAR.md);
o computador e a API precisam permanecer ligados e acessíveis.

1. Entre como paciente e abra **Evolução Corporal → Nova avaliação · fotos e peso**.
2. Adicione uma imagem em cada posição, pela galeria ou câmera. Confira os nomes
   das vistas; elas não são identificadas automaticamente pelo conteúdo da imagem.
3. Com as quatro fotos preenchidas, informe o peso e toque em **Salvar evolução**.
   Aguarde a confirmação de que a avaliação foi registrada.
4. Confira as quatro miniaturas, o peso e a data no card. **Ver fotos** abre
   o álbum de quatro páginas; as setas e o gesto horizontal continuam disponíveis.
   Tocar numa miniatura abre diretamente a página daquela vista.
5. Feche e reabra o aplicativo. A avaliação salva deve continuar com as mesmas
   imagens e posições. Repita em outra data e confira um card para cada avaliação,
   da mais recente para a mais antiga.
6. Se houver duas avaliações na mesma data, elas permanecem em cards separados,
   identificadas pela data/hora e pelo próprio registro.
7. Como nutricionista vinculado, abra a ficha desse paciente e sua evolução.
   As fotos ficam disponíveis para consulta; os controles de registrar e remover
   avaliações pertencem ao paciente.
8. Teste com outro paciente: os registros e as imagens precisam permanecer separados.

Imagens ainda em rascunho só ficam persistidas após a confirmação de salvamento.
Não há fila de envio sem conexão. Se ocorrer uma falha de comunicação, mantenha
o rascunho e tente novamente: repetir o mesmo envio não duplica a avaliação.

## Registros anteriores

A V16 preserva as avaliações antigas de três fotos e os arquivos criptografados.
A lateral antiga não informa sua orientação: ela aparece como **Vista lateral
(registro anterior)**, sem ser renomeada para direita ou esquerda por suposição.
A posição sem foto é identificada como **Não registrada nesta avaliação**.
O álbum desses registros continua exibindo as três imagens existentes.

Fotos e pesagens anteriores ao agrupamento continuam em **Ver registros anteriores**.
Não são associados entre si por semelhança de data. A exclusão de uma avaliação
continua sendo explícita e remove somente suas imagens e sua pesagem.

## Armazenamento, segurança e recuperação

- O armazenamento existente foi reaproveitado: AES-256-GCM e conteúdo criptografado
  no PostgreSQL, sem URLs públicas nem senhas/chaves reais no código.
- O servidor valida a conta, o paciente e o vínculo ativo do nutricionista.
  Somente o próprio paciente pode enviar ou remover avaliações.
- Cada arquivo precisa ser JPEG/PNG válido, não vazio, de até 5 MB e com dimensões
  aceitas pela validação existente. A validação considera os bytes da imagem.
  O limite da requisição passou a 21 MB para comportar quatro arquivos de 5 MB
  e os cabeçalhos multipart.
- A gravação é transacional: uma falha não deixa peso, metadados ou imagens
  parciais. O identificador e a assinatura do envio protegem contra repetição.
- As vistas têm identificadores próprios. O aplicativo usa a posição informada
  pelo servidor, sem preencher uma vista ausente com outra foto pela ordem do array.
- O servidor retorna a data clínica em **America/Sao_Paulo** e ordena as avaliações
  pela data/hora, com desempate pelo identificador. As miniaturas e o álbum de
  cada card usam somente os IDs daquela avaliação.
- As respostas das imagens usam `Cache-Control: no-store`. Após falha de consulta,
  a tela exibe o erro e a opção de tentar novamente, sem apresentar uma lista
  vazia como se a consulta tivesse sido concluída.

A API atual recebe `details`, `front`, `back`, `rightSide` e `leftSide` em
`POST /api/v1/patients/{id}/evolution-assessments`. O formato legado com `side`
continua aceito para compatibilidade; ele não pode ser misturado às laterais
explícitas. O aplicativo atualizado exige as quatro vistas.

## Verificações

- **139 testes de servidor aprovados**, incluindo **66 com PostgreSQL real**,
  sem falhas ou testes ignorados. Incluem permissões, datas, posições, repetição,
  concorrência, falhas durante a gravação e migração dos registros antigos.
- **5 fluxos de interface aprovados** no emulador, com imagens sintéticas de
  cores diferentes para conferir cada miniatura e cada posição do álbum.
- Persistência verificada em duas fases, separadas por encerramento real do
  processo Android e reinício da API.
- HTTP real: quatro arquivos de 5 MB enviados e recuperados sem alterar bytes;
  repetição sem duplicidade e arquivo acima do limite rejeitado.
- Android: compilação debug, **3 testes JVM aprovados**, Lint com **0 erros**
  e os **144 avisos existentes**.
- Migração testada também numa cópia do banco existente: dados anteriores de
  **18 tabelas** conservaram as mesmas assinaturas.
- Ambiente local atualizado para V16 com os dados anteriores das **18 tabelas**
  e o arquivo `backend/.env` preservados. Os comandos `testar.cmd api` e
  `testar.cmd app` concluíram, e **2 testes de conexão/login/leitura** passaram
  contra a instalação normal atualizada.

Os retornos de câmera/galeria nos testes de interface foram simulados com
arquivos sintéticos. Não houve teste no celular físico ou com sua câmera.
Os testes automatizados usaram bancos/schemas exclusivos; a suíte completa usou
`SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5` para respeitar as conexões disponíveis.
