# minhagrana-api

Backend do MinhaGrana: Java 25, Spring Boot 4.2, MongoDB 8 (replica set), Mongock e springdoc-openapi.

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

## Testes

```bash
./gradlew build   # unitários + integração com Testcontainers (precisa de Docker) + JaCoCo
```

Relatório de cobertura: `build/reports/jacoco/test/html/index.html`.

## Estrutura

Pacotes por funcionalidade em `com.br.minhagranaapi`: `shared` (config, erros, web, migrações),
`auth`, `usuario`, `conta`, `categoria`, `lancamento`, `orcamento` e `relatorio`.
Migrações Mongock ficam em `shared/migracao` (`V001`, `V002`, ...).
