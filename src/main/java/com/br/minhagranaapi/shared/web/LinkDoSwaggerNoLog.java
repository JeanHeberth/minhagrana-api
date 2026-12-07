package com.br.minhagranaapi.shared.web;

import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;

public class LinkDoSwaggerNoLog implements ApplicationListener<WebServerInitializedEvent> {

    public LinkDoSwaggerNoLog(Environment ambiente) {
    }

    @Override
    public void onApplicationEvent(WebServerInitializedEvent evento) {
    }
}
