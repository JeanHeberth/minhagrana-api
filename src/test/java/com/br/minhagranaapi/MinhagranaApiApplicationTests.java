package com.br.minhagranaapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MinhagranaApiApplicationTests {

    @Test
    void contextLoads() {
    }

    /** MG-245: sem a troca, os testes voltariam a depender da data de execução. */
    @Test
    void apiUsaORelogioDeReferencia(@Autowired Clock relogio) {
        assertThat(relogio).isSameAs(RelogioDeReferencia.relogio());
    }
}
