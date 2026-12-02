# Testes e manutenção

[Voltar ao índice](../README.md)

## Verificações automatizadas

Na raiz do clone, execute:

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\tests\rede-local.Tests.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\tests\dispositivos.Tests.ps1
~~~

Em `backend`, execute `..\App\gradlew.bat test`. A suíte padrão usa memória. Para incluir os testes PostgreSQL, configure `LINK_HEALTH_TEST_DB_URL`, `LINK_HEALTH_TEST_DB_USERNAME` e `LINK_HEALTH_TEST_DB_PASSWORD` para um **banco descartável exclusivo**. Algumas fixtures alteram o esquema e os dados.

Em `App`, execute `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug assembleDebug`. Para instrumentação, inicie um emulador ou conecte um aparelho autorizado e rode `.\gradlew.bat :app:connectedDebugAndroidTest`. O `ConexaoServidorTest` exige os argumentos de instrumentação `networkSmoke=true` e `expectedBackendUrl` igual ao endereço compilado, além da API de demonstração ativa.

## Aceitação funcional

Use dados fictícios e registre o commit, o dispositivo, a versão do Android, os passos e o resultado observado.

| Cenário | Resultado esperado | Roteiro |
| --- | --- | --- |
| Cadastro e perfil | Conta acessa o perfil correto, alterações persistem, logout encerra sessão | [Contas e perfil](../ETAPA_2_CADASTRO_LOGIN_PERFIL.md) |
| Convite e vínculo | Consulta clínica segue o estado do vínculo | [Convites](../ETAPA_3_CONVITES_E_VINCULO.md) |
| Plano e históricos | Plano publicado aparece e as marcações ficam associadas às datas certas | [Plano e histórico](../ETAPA_4_PLANO_ALIMENTAR_E_HISTORICO.md) |
| Compras e produtos | Lista pertence ao paciente vinculado e estado de compra persiste | [Integração](../INTEGRACAO_ETAPA_3_ESCOPO_COMPLETO.md) |
| Água e avaliação | Registros persistem após reinício e as quatro vistas aparecem na ordem correta | [Evolução corporal](../ETAPA_5_FOTOS_DE_EVOLUCAO.md) |
| Notificações | Preferências, lembretes e aceites respeitam cada perfil | [Notificações](../ETAPA_5_NOTIFICACOES_DE_REFEICOES.md) |
| Limites de acesso | Outra conta sem vínculo não consulta os dados. Confira novamente após desativação | [Arquitetura](arquitetura.md) |
| Wi-Fi sem cabo | Navegador chega à API e app autentica no aparelho desconectado do USB | [Execução](execucao.md) |

## Manutenção

1. Ao alterar o contrato REST, atualize cliente Android, referência da API e validações afetadas.
2. Para mudanças de persistência, adicione uma nova migração Flyway e valide banco vazio e atualização de cópia do esquema anterior.
3. Para alterações de acesso, teste a conta correta, outra conta e os estados do vínculo.
4. Para alterações de rede ou manifesto debug, repita ADB e Wi-Fi. Identifique o aparelho usado na evidência.
5. Ao registrar defeitos, inclua passos reproduzíveis e remova credenciais, tokens e dados pessoais dos logs.
