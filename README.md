# minhagrana-api

Backend do MinhaGrana: Java 21, Spring Boot 4.2, MongoDB 8 (replica set), Mongock e springdoc-openapi.

## Rodar localmente

Para rodar a API e as dependências em containers, use `docker compose up -d --build`.
O Compose configura `MONGO_URI_NUVEM` como `mongodb://mongo:27017`, o endereço do replica set local na rede do Compose.

O `application.yaml` acrescenta `/minha-granaDB?retryWrites=true&w=majority` a `MONGO_URI_NUVEM`.
Informe nessa variável só a URI base, sem barra final, nome do banco ou parâmetros de consulta.

Para rodar a API no host com o MongoDB local do Compose, use `SPRING_MONGODB_URI` com a URI completa.
Essa opção sobrescreve a propriedade do Spring mesmo que `MONGO_URI_NUVEM` esteja definida no ambiente.
O parâmetro `directConnection=true` mantém a conexão na porta publicada, pois o replica set anuncia `mongo:27017` na rede interna do Compose.

```bash
docker compose up -d --wait mongo
SPRING_MONGODB_URI='mongodb://localhost:27017/minha-granaDB?directConnection=true&retryWrites=true&w=majority' ./gradlew bootRun
```

Se a porta 27017 estiver ocupada, use a porta alternativa nos dois comandos.

```bash
MONGO_PORT=27018 docker compose up -d --wait mongo
SPRING_MONGODB_URI='mongodb://localhost:27018/minha-granaDB?directConnection=true&retryWrites=true&w=majority' ./gradlew bootRun
```

Para usar a interface do MongoDB e testar o envio de e-mails, acrescente `mongo-express mailpit` ao comando do Compose.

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
