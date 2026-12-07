package com.br.minhagranaapi.shared.config;

import io.mongock.runner.springboot.EnableMongock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;

/**
 * Transações multi-documento (transferência, parcelamento, exclusão de conta e migrações).
 * Exigem MongoDB em replica set, inclusive no ambiente local.
 */
@Configuration(proxyBeanMethods = false)
@EnableMongock
public class MongoConfig {

    @Bean
    MongoTransactionManager transactionManager(MongoDatabaseFactory fabrica) {
        return new MongoTransactionManager(fabrica);
    }
}
