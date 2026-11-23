package com.example.timesheet;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		// Pinned to the same major as the local dev database (see README): `postgres:latest`
		// currently resolves to PostgreSQL 19, which Flyway has not been verified against.
		return new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
	}

}
