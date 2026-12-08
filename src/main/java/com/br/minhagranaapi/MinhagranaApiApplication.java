package com.br.minhagranaapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

@SpringBootApplication
public class MinhagranaApiApplication extends SpringBootServletInitializer {

    public static void main(String[] args) {
        SpringApplication.run(MinhagranaApiApplication.class, args);
    }

    // Ponto de entrada quando o WAR é implantado num Tomcat externo.
    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(MinhagranaApiApplication.class);
    }

}
