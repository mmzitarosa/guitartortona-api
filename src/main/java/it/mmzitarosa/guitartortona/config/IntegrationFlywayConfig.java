package it.mmzitarosa.guitartortona.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

/**
 * Ambiente "integration": a ogni avvio il DB viene azzerato, ricreato con lo script di baseline (V1),
 * migrato e popolato con il dataset minimo (db/seed/afterMigrate.sql).
 * Attivo solo con il profilo "integration": staging e produzione non lo caricano mai.
 */
@Configuration
@Profile("integration")
public class IntegrationFlywayConfig {

	@Bean
	public FlywayMigrationStrategy integrationMigrationStrategy(DataSource dataSource) {
		return (Flyway flyway) -> {
			flyway.clean();
			new ResourceDatabasePopulator(new ClassPathResource("db/migration/init.sql")).execute(dataSource);
			flyway.migrate();
		};
	}
}
