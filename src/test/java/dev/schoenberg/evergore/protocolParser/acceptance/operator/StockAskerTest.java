package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StockAskerTest {
	@Test
	void asksWithTheAdminKeyWhenTheScenarioNamesTheAdminKey() {
		StockAsker tested = StockAsker.of("the admin key");

		Optional<String> member = tested.member();

		assertThat(member).isEmpty();
	}

	@Test
	void asksWithTheLoginOfTheMemberTheScenarioNames() {
		StockAsker tested = StockAsker.of("Aurora's login");

		Optional<String> member = tested.member();

		assertThat(member).contains("Aurora");
	}
}
