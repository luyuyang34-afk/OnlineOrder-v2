package com.laioffer.onlineorder;


import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;


/** A real PostgreSQL (same major version as docker-compose) for database-backed tests. Needs Docker. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {


    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:18-alpine").withDatabaseName("onlineorder");
    }
}
