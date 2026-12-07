package com.br.minhagranaapi.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** RNF08: logs com traceId. Cada requisição ganha um traceId no MDC e no cabeçalho X-Trace-Id. */
class TraceIdFilterTest {

    private final TraceIdFilter filtro = new TraceIdFilter();

    @Test
    void geraTraceIdQuandoARequisicaoNaoTraz() throws Exception {
        var noMdc = new AtomicReference<String>();
        var resposta = new MockHttpServletResponse();

        filtro.doFilter(new MockHttpServletRequest(), resposta,
                new MockFilterChain() {
                    @Override
                    public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                        noMdc.set(MDC.get("traceId"));
                    }
                });

        assertThat(noMdc.get()).matches("[0-9a-f]{32}");
        assertThat(resposta.getHeader("X-Trace-Id")).isEqualTo(noMdc.get());
    }

    @Test
    void reaproveitaTraceIdValidoRecebido() throws Exception {
        var requisicao = new MockHttpServletRequest();
        requisicao.addHeader("X-Trace-Id", "abc123def456");
        var resposta = new MockHttpServletResponse();

        filtro.doFilter(requisicao, resposta, new MockFilterChain());

        assertThat(resposta.getHeader("X-Trace-Id")).isEqualTo("abc123def456");
    }

    @Test
    void ignoraTraceIdRecebidoComCaracteresInvalidos() throws Exception {
        var requisicao = new MockHttpServletRequest();
        requisicao.addHeader("X-Trace-Id", "abc\r\ninjetado");
        var resposta = new MockHttpServletResponse();

        filtro.doFilter(requisicao, resposta, new MockFilterChain());

        assertThat(resposta.getHeader("X-Trace-Id")).matches("[0-9a-f]{32}");
    }

    @Test
    void limpaOMdcAoFinalDaRequisicao() throws Exception {
        filtro.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(MDC.get("traceId")).isNull();
    }
}
