# Funcionalidades e fluxos de uso

[Voltar ao índice](../README.md)

| Área | Paciente | Nutricionista |
| --- | --- | --- |
| Conta | Cadastra-se como paciente, faz login, altera perfil e foto | Cadastra-se como nutricionista, faz login, altera perfil e foto |
| Acompanhamento | Consulta e responde aos convites | Busca pacientes, convida, acompanha o status e administra os vínculos |
| Plano e histórico | Consulta o plano publicado, marca refeições e escreve anotações | Prepara e publica planos, consulta a ficha e o histórico do paciente |
| Compras e produtos | Consulta recomendações e marca itens comprados | Gerencia itens e produtos para o paciente vinculado |
| Evolução | Registra água e avaliações com peso e fotos, consulta a evolução | Consulta registros e evolução dos pacientes vinculados e configura metas/objetivos conforme a ficha |
| Notificações | Controla lembretes de refeições | Controla avisos de aceite de convite |

## Primeiro acompanhamento

1. Cada pessoa cria sua conta com o perfil correto. O login exige o perfil correspondente.
2. O nutricionista busca o paciente no app e envia um convite.
3. O paciente abre **Convites** e aceita. Com o vínculo ativo, o nutricionista abre a ficha desse paciente.
4. O nutricionista configura o acompanhamento, cria um plano, inclui refeições e alimentos e publica o plano.
5. O paciente consulta o plano, registra as refeições e revisa o histórico. O histórico preserva versões publicadas associadas às datas do acompanhamento.

## Registros e evolução

O paciente pode acompanhar o total diário de água, consultar registros e adicionar uma avaliação em **Evolução Corporal → Nova avaliação · fotos e peso**. A avaliação reúne peso e quatro imagens (frontal, posterior, lateral direita e lateral esquerda). A ordem é determinada pelos campos escolhidos no app. Avaliações anteriores continuam no histórico. O nutricionista vinculado consulta a evolução pela ficha.

## Notificações e conectividade

Em **Perfil → Notificações**, cada conta controla suas preferências. O paciente recebe lembretes das próximas refeições do plano publicado. O nutricionista recebe avisos de convites aceitos. No Android 13+, a exibição depende da autorização de notificações. No Android 12+, o agendamento preciso pode pedir acesso a **Alarmes e lembretes** para o paciente.

O uso offline é parcial. O cache local pode mostrar dados consultados anteriormente. Use a API acessível para login, sincronização e gravação. Lembretes já agendados dependem do Android e das permissões do aparelho.
