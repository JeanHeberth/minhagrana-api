package com.br.minhagranaapi.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.mock.env.MockEnvironment;

/** Ao subir, a API escreve no log o link do Swagger UI na porta real. */
@ExtendWith(OutputCaptureExtension.class)
class LinkDoSwaggerNoLogTest {

    private WebServerInitializedEvent servidorNaPorta(int porta, String namespace) {
        var servidor = mock(WebServer.class);
        when(servidor.getPort()).thenReturn(porta);
        var contexto = mock(WebServerApplicationContext.class);
        when(contexto.getServerNamespace()).thenReturn(namespace);
        var evento = mock(WebServerInitializedEvent.class);
        when(evento.getWebServer()).thenReturn(servidor);
        when(evento.getApplicationContext()).thenReturn(contexto);
        return evento;
    }

    @Test
    void escreveOLinkDoSwaggerNaPortaDaApi(CapturedOutput saida) {
        new LinkDoSwaggerNoLog(new MockEnvironment()).onApplicationEvent(servidorNaPorta(8089, null));

        assertThat(saida).contains("Link do Swagger UI: http://localhost:8089/swagger-ui/index.html");
    }

    @Test
    void consideraOContextPath(CapturedOutput saida) {
        var ambiente = new MockEnvironment().withProperty("server.servlet.context-path", "/minhagrana");

        new LinkDoSwaggerNoLog(ambiente).onApplicationEvent(servidorNaPorta(9999, null));

        assertThat(saida).contains("Swagger UI: http://localhost:9999/minhagrana/swagger-ui/index.html");
    }

    @Test
    void ignoraOServidorSeparadoDoActuator(CapturedOutput saida) {
        new LinkDoSwaggerNoLog(new MockEnvironment()).onApplicationEvent(servidorNaPorta(9090, "management"));

        assertThat(saida).doesNotContain("Swagger UI");
    }
}
