# Configuração, operação e segurança

[Voltar ao índice](../README.md)

## Configuração manual

O [ambiente demonstrativo](execucao.md) tem banco, usuários e chaves próprios. Para desenvolvimento manual, abra o terminal em `backend`. Copie [o modelo de configuração](../backend/.env.example) para `.env` na primeira execução e preencha as chaves. Preserve a configuração existente ao retomar um ambiente. O Spring lê o `.env` relativo à pasta de execução.

| Variável | Uso |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `postgres` para persistência ou `local` para memória. Sem configuração explícita, o backend usa `postgres`. O modelo `.env.example` seleciona `local`. |
| `LINK_HEALTH_DB_URL` | JDBC do PostgreSQL, por exemplo `jdbc:postgresql://localhost:5432/link_health`. |
| `LINK_HEALTH_DB_USERNAME` e `LINK_HEALTH_DB_PASSWORD` | Credenciais do usuário do banco, com permissões para aplicar migrações no esquema escolhido. |
| `LINK_HEALTH_API_KEY` | Chave aleatória com pelo menos 32 caracteres. Uso administrativo. |
| `LINK_HEALTH_PHOTOS_ENCRYPTION_KEY` | Chave independente de 32 bytes aleatórios codificados em Base64. Preserve-a para ler fotos já gravadas. |
| `LINK_HEALTH_PHOTOS_DIRECTORY` | Diretório das fotos no perfil local. Padrão no Windows em `AppData/Local/LinkHealth/evolution-photos` do usuário. |
| `PORT` e `SERVER_ADDRESS` | Porta HTTP (8080 por padrão) e interface de escuta. Para desenvolvimento no próprio PC, use `127.0.0.1`. |
| `LINK_HEALTH_ALLOWED_ORIGINS` | Origens de navegador autorizadas por CORS, sem curinga. |
| `LINK_HEALTH_REQUIRE_HTTPS` | Habilita a exigência de HTTPS no servidor. Padrão `false` para o desenvolvimento local. |
| `LINK_HEALTH_RATE_LIMIT_PER_MINUTE` | Limite de requisições por minuto, padrão 120. |
| `LINK_HEALTH_SECURITY_ENABLED` | Habilita os filtros de segurança. Padrão `true`. Mantenha habilitado no uso com o app. |

Para criar uma chave nova no PowerShell, gere o valor abaixo duas vezes, uma para cada variável. Mantenha as chaves fora do Git.

~~~powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $rng.GetBytes($bytes)
    [Convert]::ToBase64String($bytes)
} finally {
    $rng.Dispose()
}
~~~

No perfil `postgres`, crie previamente um banco e um usuário dedicados. Em `backend`, execute:

~~~powershell
$env:SERVER_ADDRESS = '127.0.0.1'
..\App\gradlew.bat bootRun
~~~

Acompanhe a inicialização e as migrações. Acesse `http://localhost:8080/swagger-ui.html` ou use a porta configurada. Para compilar o APK debug manualmente, abra outro terminal na pasta `App`:

~~~powershell
$env:LINK_HEALTH_BACKEND_URL = 'http://10.0.2.2:8080'
.\gradlew.bat assembleDebug
~~~

`10.0.2.2` é o endereço do host para o emulador Android. No celular físico, compile com a URL acessível a partir dele e configure escuta e firewall conforme o [guia de rede local](execucao.md). A URL completa tem prioridade sobre `LINK_HEALTH_BACKEND_HOST` e `LINK_HEALTH_BACKEND_PORT`. O Gradle informa o resultado da compilação. Em `App`, `.\gradlew.bat :app:properties` permite conferir o diretório de build, configurado fora da pasta do projeto por padrão no Windows.

## Controles de proteção

- Senhas são tratadas com BCrypt. O app usa tokens Bearer de sessão com duração de 30 dias. Revogação, expiração e alterações de credenciais podem exigir novo login. No perfil PostgreSQL, sessões válidas sobrevivem ao reinício.
- As fotos de evolução são criptografadas com AES-256-GCM. No perfil PostgreSQL, o conteúdo cifrado fica no banco. No perfil local, o conteúdo cifrado fica no diretório configurado para fotos.
- Use dados fictícios na demonstração. O HTTP de rede local é previsto para o APK debug. A chave administrativa deve ficar fora do APK e dos materiais de suporte.
- Para preservar fotos e demais registros, mantenha cópias do banco e das chaves em armazenamento protegido. No perfil local, inclua o diretório de fotos se necessário. Teste restauração em ambiente separado e preserve as migrações já aplicadas.

## Implantação

O código permite empacotar o backend com `..\App\gradlew.bat bootJar` a partir de `backend`. O build Android release atual tem URL vazia. Para disponibilizar a aplicação fora do ambiente de demonstração, é preciso definir o endpoint HTTPS no release, configurar assinatura e distribuição, provisionar PostgreSQL e gestão de segredos, restringir acesso à API administrativa e definir backup, restauração e monitoramento. O repositório revisado contém instruções para desenvolvimento e demonstração local.
