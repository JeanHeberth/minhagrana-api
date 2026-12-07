package com.br.minhagranaapi.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Dá a cada requisição um traceId (RNF08): vai para o MDC, aparece nos logs JSON e volta no
 * cabeçalho X-Trace-Id. Um X-Trace-Id recebido só é aproveitado se tiver formato seguro.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "X-Trace-Id";
    public static final String CHAVE_MDC = "traceId";

    private static final Pattern FORMATO_VALIDO = Pattern.compile("[A-Za-z0-9-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var traceId = traceIdDe(request);
        MDC.put(CHAVE_MDC, traceId);
        response.setHeader(CABECALHO, traceId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(CHAVE_MDC);
        }
    }

    private static String traceIdDe(HttpServletRequest request) {
        var recebido = request.getHeader(CABECALHO);
        if (recebido != null && FORMATO_VALIDO.matcher(recebido).matches()) {
            return recebido;
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}
