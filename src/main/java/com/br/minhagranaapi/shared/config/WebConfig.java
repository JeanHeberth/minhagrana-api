package com.br.minhagranaapi.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Coloca os controllers da aplicação sob /api/v1. Actuator e Swagger ficam fora do prefixo.
 */
@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {

    public static final String PREFIXO_API = "/api/v1";

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix(PREFIXO_API, HandlerTypePredicate.forBasePackage("com.br.minhagranaapi")
                .and(HandlerTypePredicate.forAnnotation(RestController.class)));
    }
}
