package br.com.nexora.shared.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TestDatabaseGuardTests {

	@Test
	void disposableTestDatabasesAreAccepted() {
		assertThatCode(() -> TestDatabaseGuard.verify("jdbc:postgresql://postgres:5432/nexora_test")).doesNotThrowAnyException();
		assertThatCode(() -> TestDatabaseGuard.verify("jdbc:postgresql://localhost:5433/nexora_ci_test?ssl=false")).doesNotThrowAnyException();
	}

	@Test
	void developmentAndProductionDatabasesAreRefused() {
		for (String url : new String[] { "jdbc:postgresql://postgres:5432/nexora", "jdbc:postgresql://postgres:5432/nexora_prodtest_db",
				"jdbc:postgresql://db.example.com:5432/nexora_prod", "jdbc:postgresql://postgres:5432/test" }) {
			assertThatThrownBy(() -> TestDatabaseGuard.verify(url)).as(url).isInstanceOf(IllegalStateException.class);
		}
	}
}
