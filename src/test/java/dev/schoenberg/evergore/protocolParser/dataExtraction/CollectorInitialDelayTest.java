package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.micronaut.context.ApplicationContext;
import org.junit.jupiter.api.Test;

import static dev.schoenberg.evergore.protocolParser.ThrowawayDatabaseFactory.THROWAWAY_DATABASE_PATH;
import static dev.schoenberg.evergore.protocolParser.dataExtraction.PendingRuns.untilEachPendingRun;
import static org.assertj.core.api.Assertions.assertThat;

class CollectorInitialDelayTest {
	private static final String INITIAL_DELAY = "evergore.collector.initial-delay";
	private static final String THROWAWAY_DB_PATH = "build/tmp/test/collectorInitialDelayTest.sqlite";

	@Test
	void theSchedulerHoldsTheFirstCollectionForTheConfiguredInitialDelay() {
		try (ApplicationContext context = ApplicationContext.run(Map.of(THROWAWAY_DATABASE_PATH, THROWAWAY_DB_PATH, INITIAL_DELAY, "2d"), "test")) {
			List<Duration> pending = untilEachPendingRun(context);

			assertThat(pending).anySatisfy(untilTheRun -> assertThat(untilTheRun).isBetween(Duration.ofDays(1), Duration.ofDays(2)));
		}
	}

	@Test
	void theProductionInitialDelayIsThirtySeconds() {
		Map<String, Object> required = Map.of("evergore.credentials.username", "user", "evergore.credentials.password", "secret", THROWAWAY_DATABASE_PATH, THROWAWAY_DB_PATH);
		try (ApplicationContext context = ApplicationContext.builder().deduceEnvironment(false).environmentPropertySource(false).properties(required).start()) {
			Optional<Duration> initialDelay = context.getProperty(INITIAL_DELAY, Duration.class);

			assertThat(initialDelay).contains(Duration.ofSeconds(30));
		}
	}
}
