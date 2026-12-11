package com.br.minhagranaapi.shared.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;

import com.mongodb.MongoException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;

class TransacoesMongoTest {

    private final TransacoesMongo transacoes = new TransacoesMongo(mock(PlatformTransactionManager.class));
    private final AtomicInteger tentativas = new AtomicInteger();

    @Test
    void insisteEmConflitoTransitorioAteAOperacaoPassar() {
        var erro = catchThrowable(() -> assertThat(transacoes.executar(conflitaPor(7))).isEqualTo("ok"));

        assertThat(erro).isNull();
        assertThat(tentativas).hasValue(8);
    }

    @Test
    void esperaTemposCrescentesEntreAsTentativas() {
        long inicio = System.nanoTime();

        catchThrowable(() -> transacoes.executar(conflitaPor(Integer.MAX_VALUE)));

        // Tempo suficiente para a transação concorrente confirmar, sem prender a requisição.
        assertThat(Duration.ofNanos(System.nanoTime() - inicio))
                .isBetween(Duration.ofMillis(400), Duration.ofSeconds(3));
    }

    @Test
    void desisteDepoisDeDezTentativasEDevolveOErroOriginal() {
        var erro = catchThrowable(() -> transacoes.executar(conflitaPor(Integer.MAX_VALUE)));

        assertThat(erro).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(tentativas).hasValue(10);
    }

    @Test
    void naoRepeteErroQueNaoSejaTransitorio() {
        var falha = new IllegalStateException("regra");

        var erro = catchThrowable(() -> transacoes.executar(() -> {
            tentativas.incrementAndGet();
            throw falha;
        }));

        assertThat(erro).isSameAs(falha);
        assertThat(tentativas).hasValue(1);
    }

    @Test
    void interrupcaoEncerraAsTentativasEPreservaOSinal() {
        Thread.currentThread().interrupt();
        try {
            var erro = catchThrowable(() -> transacoes.executar(conflitaPor(Integer.MAX_VALUE)));

            assertThat(erro).isInstanceOf(DataIntegrityViolationException.class);
            assertThat(tentativas).hasValue(1);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    private Supplier<String> conflitaPor(int vezes) {
        return () -> {
            if (tentativas.incrementAndGet() <= vezes) {
                var conflito = new MongoException(112, "WriteConflict");
                conflito.addLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL);
                throw new DataIntegrityViolationException("WriteConflict", conflito);
            }
            return "ok";
        };
    }
}
