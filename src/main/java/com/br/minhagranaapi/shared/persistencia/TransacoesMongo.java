package com.br.minhagranaapi.shared.persistencia;

import com.mongodb.MongoException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class TransacoesMongo {

    private static final int LIMITE_DE_TENTATIVAS = 10;
    private static final long ESPERA_INICIAL_MS = 5;
    private static final long ESPERA_MAXIMA_MS = 200;

    private final TransactionTemplate transacao;

    public TransacoesMongo(PlatformTransactionManager gerenciador) {
        this.transacao = new TransactionTemplate(gerenciador);
    }

    public <T> T executar(Supplier<T> operacao) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                return transacao.execute(status -> operacao.get());
            } catch (RuntimeException erro) {
                if (tentativa == LIMITE_DE_TENTATIVAS || !erroTransitorio(erro) || !aguardar(tentativa)) {
                    throw erro;
                }
            }
        }
    }

    /**
     * O conflito de escrita é imediato: sem recuo, as tentativas se esgotam antes de a transação
     * concorrente confirmar. A espera dobra a cada vez e varia para os concorrentes não colidirem de novo.
     */
    private static boolean aguardar(int tentativa) {
        long teto = Math.min(ESPERA_INICIAL_MS << tentativa, ESPERA_MAXIMA_MS);
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(teto / 2, teto + 1));
            return true;
        } catch (InterruptedException interrupcao) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static boolean erroTransitorio(Throwable erro) {
        for (var causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof MongoException mongo
                    && mongo.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL)) {
                return true;
            }
        }
        return false;
    }
}
