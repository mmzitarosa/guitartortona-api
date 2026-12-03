package it.mmzitarosa.guitartortona;

import it.mmzitarosa.guitartortona.config.IntegrationFlywayConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MariaDBContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Il profilo integration deve partire da un DB vuoto e produrre schema + dataset minimo coerenti con i trigger
@DataJpaTest(properties = {
		"spring.flyway.enabled=true",
		"spring.sql.init.mode=never",
		"spring.jpa.hibernate.ddl-auto=none"
})
@ActiveProfiles("integration")
@Import(IntegrationFlywayConfig.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class IntegrationSeedTest {

	static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>("mariadb:11");

	static {
		MARIADB.start();
	}

	@DynamicPropertySource static void props(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", MARIADB::getJdbcUrl);
		registry.add("spring.datasource.username", MARIADB::getUsername);
		registry.add("spring.datasource.password", MARIADB::getPassword);
	}

	@Autowired JdbcTemplate jdbc;

	@Test void seedProducesStockFromTriggers() {
		assertEquals(3, stock(1));
		assertEquals(3, stock(2));
		assertEquals(0, stock(5));
		assertEquals(0, stock(7));
		assertEquals(1, stock(6));
		assertEquals(10, count("product"));
		assertEquals(7, count("purchase"));
		assertEquals(7, count("ledger"));
	}

	private int stock(long productId) {
		return jdbc.queryForObject("SELECT stock FROM product WHERE id = ?", Integer.class, productId);
	}

	private int count(String table) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}
}
