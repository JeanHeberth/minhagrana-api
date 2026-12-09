# minhagrana-api

Backend do MinhaGrana: Java 21, Spring Boot 4.2, MongoDB 8 (replica set), Mongock e springdoc-openapi.

## Rodar localmente

```bash
docker compose up -d mongo mongo-express mailpit   # dependências
./gradlew bootRun                                   # API em http://localhost:8089
```

Ou tudo em containers: `docker compose up -d --build`.

Se a porta 27017 já estiver ocupada (outro MongoDB na máquina), suba em outra porta e aponte a API para ela:

```bash
MONGO_PORT=27018 docker compose up -d mongo
MONGODB_URI='mongodb://localhost:27018/minhagrana?directConnection=true' ./gradlew bootRun
```

| Endereço | O quê |
|---|---|
| http://localhost:8089/api/v1 | API |
| http://localhost:8089/swagger-ui/index.html | Swagger UI |
| http://localhost:8089/v3/api-docs | Contrato gerado pelo springdoc |
| http://localhost:8089/actuator/health | Health check |
| http://localhost:8081 | Mongo Express |
| http://localhost:8025 | Mailpit |

O contrato de referência (design first) é [minhagrana-openapi.yaml](minhagrana-openapi.yaml).

### Imagem da API para o CI do frontend

Após o job `build` passar em um push para `develop` ou `main`, o CI publica
`ghcr.io/jeanheberth/minhagrana-api:sha-<12-primeiros-caracteres-do-commit>`.
As tags `develop` e `latest` acompanham as publicações de `develop` e `main`,
respectivamente. Use a tag por commit para fixar a versão do smoke. Para fixar
o conteúdo exato da imagem, use o digest publicado pelo GHCR.

Um pacote novo no GHCR começa privado, mesmo quando o repositório da API é
público. Para consumi-lo no CI do frontend, um administrador do pacote pode
conceder acesso de leitura ao repositório `minhagrana-web` em **Manage Actions
access**. No job do frontend, configure `permissions: packages: read` (além de
`contents: read` para checkout), passe o `GITHUB_TOKEN` ao ambiente do passo
de login e execute:

```bash
printf '%s' "$GHCR_TOKEN" | docker login ghcr.io -u "$GITHUB_ACTOR" --password-stdin
docker pull "ghcr.io/jeanheberth/minhagrana-api:${API_IMAGE_TAG}"
```

Defina `GHCR_TOKEN` como `${{ secrets.GITHUB_TOKEN }}` e `API_IMAGE_TAG` como a
tag escolhida. Se o pacote for tornado público, o `docker pull` funciona sem
login. Após iniciar o container com a configuração do ambiente de teste,
verifique `/actuator/health` na porta `8089`.

### Sessão JWT

Configure `JWT_CHAVE_RSA_PRIVADA` no ambiente da API com uma chave RSA de pelo menos 2048 bits
em PKCS#8 DER codificada em Base64. Use a mesma chave em todas as réplicas e mantenha-a em um
gerenciador de segredos. Sem a variável, a API gera uma chave para uso local que muda a cada
reinício. Os access tokens emitidos com a chave anterior perdem a validade nesse caso.

Para um frontend em outra origem, configure `AUTH_ORIGENS_PERMITIDAS` com as origens exatas
separadas por vírgula. O navegador precisa incluir credenciais nas requisições para receber e
enviar o cookie `refreshToken`. O cookie usa `HttpOnly`, `SameSite=Strict` e exige HTTPS por
padrão. Use `AUTH_COOKIE_SEGURO=false` apenas para desenvolvimento local em HTTP.

## Homologação (decisão D4)

A decisão D4 do [documento do projeto](docs/MinhaGrana-documento-do-projeto.pdf) mantém o acesso
via Tailscale. O Tomcat publica a aplicação com o context path `/minhagrana-api`.

| Uso | URL |
|---|---|
| Base das rotas de negócio para clientes OpenAPI | http://100.83.72.100:9999/minhagrana-api/api/v1 |
| Swagger UI | http://100.83.72.100:9999/minhagrana-api/swagger-ui/index.html |
| Contrato gerado pelo Springdoc | http://100.83.72.100:9999/minhagrana-api/v3/api-docs |
| Health check | http://100.83.72.100:9999/minhagrana-api/actuator/health |

O contrato de referência inclui `/api/v1` em `servers`. O contrato gerado inclui esse prefixo
em `paths`. Para os testes caixa-preta, use `API_BASE_URL=http://100.83.72.100:9999/minhagrana-api`.
Os objetos de API acrescentam `/api/v1` às rotas de negócio.

## Testes

```bash
./gradlew build   # unitários + integração com Testcontainers (precisa de Docker) + JaCoCo
```

Relatório de cobertura: `build/reports/jacoco/test/html/index.html`.

## Estrutura

Pacotes por funcionalidade em `com.br.minhagranaapi`: `shared` (config, erros, web, migrações),
`auth`, `usuario`, `conta`, `categoria`, `lancamento`, `orcamento` e `relatorio`.
Migrações Mongock ficam em `shared/migracao` (`V001`, `V002`, ...).
