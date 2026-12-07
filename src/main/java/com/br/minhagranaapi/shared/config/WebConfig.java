package com.br.minhagranaapi.shared.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Coloca os controllers da aplicação sob o prefixo minhagrana.api.prefixo do application.yaml
 * (/api/v1). Actuator e Swagger ficam fora do prefixo.
 */
@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {

    private final String prefixo;

    public WebConfig(@Value("${minhagrana.api.prefixo}") String prefixo) {
        this.prefixo = prefixo;
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix(prefixo, HandlerTypePredicate.forBasePackage("com.br.minhagranaapi")
                .and(HandlerTypePredicate.forAnnotation(RestController.class)));
    }
}
