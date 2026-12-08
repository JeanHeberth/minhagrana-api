package com.br.minhagranaapi.shared.persistencia;

import com.mongodb.MongoException;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class TransacoesMongo {

    private static final int LIMITE_DE_TENTATIVAS = 5;

    private final TransactionTemplate transacao;

    public TransacoesMongo(PlatformTransactionManager gerenciador) {
        this.transacao = new TransactionTemplate(gerenciador);
    }

    public <T> T executar(Supplier<T> operacao) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                return transacao.execute(status -> operacao.get());
            } catch (RuntimeException erro) {
                if (tentativa == LIMITE_DE_TENTATIVAS || !erroTransitorio(erro)) {
                    throw erro;
                }
            }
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
