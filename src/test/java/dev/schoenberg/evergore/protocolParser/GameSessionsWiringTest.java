package dev.schoenberg.evergore.protocolParser;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import io.micronaut.context.ApplicationContext;
import io.micronaut.inject.BeanDefinition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;
import dev.schoenberg.evergore.protocolParser.dataExtraction.website.SeleniumGameSessions;

import static dev.schoenberg.evergore.protocolParser.ThrowawayDatabaseFactory.THROWAWAY_DATABASE_PATH;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class GameSessionsWiringTest {
	private static final String DATABASE = "build/tmp/test/gameSessionsWiring.sqlite";
	private static final Map<String, Object> DEPLOYED_PROPERTIES = Map
			.of(THROWAWAY_DATABASE_PATH, DATABASE, "evergore.credentials.username", "the-username", "evergore.credentials.password", "the-password");

	@BeforeEach
	void deleteTheThrowawayDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(DATABASE)));
	}

	@Test
	void theDeployedServiceOpensItsSessionsWithTheBrowserAdapter() {
		try (ApplicationContext context = ApplicationContext.builder().deduceEnvironment(false).properties(DEPLOYED_PROPERTIES).build().start()) {
			BeanDefinition<GameSessions> definition = context.getBeanDefinition(GameSessions.class);

			Class<?> type = definition.getBeanType();

			assertThat(type).isEqualTo(SeleniumGameSessions.class);
		}
	}

	@Test
	void everyTestContextOpensItsSessionsThroughTheGuardThatOpensNoBrowser() {
		try (ApplicationContext context = ApplicationContext.builder("test").properties(Map.of(THROWAWAY_DATABASE_PATH, DATABASE)).build().start()) {
			BeanDefinition<GameSessions> definition = context.getBeanDefinition(GameSessions.class);

			Class<?> type = definition.getBeanType();

			assertThat(type).isEqualTo(NoGameInTests.class);
		}
	}

	@Test
	void theGuardRefusesToOpenASessionSoNoTestReachesTheGame() {
		GameSessions guard = new NoGameInTests();

		Throwable refusal = catchThrowable(guard::open);

		assertThat(refusal).isInstanceOf(GameSessionFailed.class);
	}
}
