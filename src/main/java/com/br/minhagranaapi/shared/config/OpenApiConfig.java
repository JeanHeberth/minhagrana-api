package com.br.minhagranaapi.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cabeçalho do contrato gerado pelo springdoc, igual ao de minhagrana-openapi.yaml. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI minhaGranaOpenApi() {
        return new OpenAPI().info(new Info()
                .title("MinhaGrana API")
                .version("1.0.0")
                .description("API REST do MinhaGrana, sistema de finanças pessoais."));
    }
}
