package com.br.minhagranaapi;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * MongoDB 8 em replica set de um nó, igual ao docker compose (transações exigem replica set).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    MongoDBContainer mongoDbContainer() {
        return new MongoDBContainer(DockerImageName.parse("mongo:8")).withReplicaSet();
    }

    /** Troca o relógio da aplicação pelo de referência; o relógio {@code @Primary} de um teste continua valendo. */
    @Bean
    static BeanPostProcessor trocaDoRelogio() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String nome) {
                return nome.equals("relogio") ? RelogioDeReferencia.relogio() : bean;
            }
        };
    }
}
