package com.example.timesheet;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A throwaway MongoDB for the suites that select the {@code mongo} report source
 * (PRD section 8).
 *
 * <p>Deliberately not part of {@link TestcontainersConfiguration}: every other
 * suite runs against PostgreSQL alone, and starting a MongoDB container for them
 * would only make the build slower. Only the AT-09 classes import this one.
 */
@TestConfiguration(proxyBeanMethods = false)
class MongoTestcontainersConfiguration {

	@Bean
	@ServiceConnection
	MongoDBContainer mongoContainer() {
		// Same major as the docker-compose service (README, "CDC: the MongoDB
		// side"), so the projection the tests read is stored by MongoDB 7.
		return new MongoDBContainer(DockerImageName.parse("mongo:7"));
	}

}
