package com.br.minhagranaapi.shared.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Escreve no log o link do Swagger UI assim que o servidor web sobe, com a porta real
 * (útil com SERVER_PORT ou porta aleatória). O servidor separado do Actuator é ignorado.
 */
@Component
public class LinkDoSwaggerNoLog implements ApplicationListener<WebServerInitializedEvent> {

    private static final Logger log = LoggerFactory.getLogger(LinkDoSwaggerNoLog.class);

    private final Environment ambiente;

    public LinkDoSwaggerNoLog(Environment ambiente) {
        this.ambiente = ambiente;
    }

    @Override
    public void onApplicationEvent(WebServerInitializedEvent evento) {
        if (evento.getApplicationContext().getServerNamespace() != null) {
            return;
        }
        var contextPath = ambiente.getProperty("server.servlet.context-path", "");
        var base = "http://localhost:" + evento.getWebServer().getPort() + contextPath;
        log.info("Swagger UI: {}/swagger-ui/index.html", base);
    }
}
