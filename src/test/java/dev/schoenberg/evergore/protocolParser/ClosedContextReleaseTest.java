package dev.schoenberg.evergore.protocolParser;

import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.micronaut.context.ApplicationContext;
import io.micronaut.runtime.server.EmbeddedServer;
import org.junit.jupiter.api.Test;

import static dev.schoenberg.evergore.protocolParser.ThrowawayDatabaseFactory.THROWAWAY_DATABASE_PATH;
import static org.assertj.core.api.Assertions.assertThat;

class ClosedContextReleaseTest {
	private static final String THROWAWAY_DB_PATH = "build/tmp/test/closedContextReleaseTest.sqlite";
	private static final int CONTEXTS = 5;
	private static final int AT_MOST_ONE = 1;
	private static final Duration EVENT_LOOP_SHUTDOWN_BOUND = Duration.ofSeconds(20);
	private static final Duration BETWEEN_COLLECTIONS = Duration.ofMillis(100);

	@Test
	void ofFiveContextsStartedAndClosedInTurnAtMostOneStaysInTheHeap() throws InterruptedException {
		List<WeakReference<ApplicationContext>> closed = new ArrayList<>();
		for (int started = 0; started < CONTEXTS; started++) {
			closed.add(startAndClose());
		}

		long reachable = stillReachable(closed);

		assertThat(reachable).isLessThanOrEqualTo(AT_MOST_ONE);
	}

	private static WeakReference<ApplicationContext> startAndClose() {
		try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(THROWAWAY_DATABASE_PATH, THROWAWAY_DB_PATH, "micronaut.server.port", -1), "test")) {
			ApplicationContext context = server.getApplicationContext();
			context.close();
			return new WeakReference<>(context);
		}
	}

	private static long stillReachable(List<WeakReference<ApplicationContext>> closed) throws InterruptedException {
		long deadline = System.nanoTime() + EVENT_LOOP_SHUTDOWN_BOUND.toNanos();
		while (reachable(closed) > AT_MOST_ONE && System.nanoTime() < deadline) {
			System.gc();
			Thread.sleep(BETWEEN_COLLECTIONS);
		}
		return reachable(closed);
	}

	private static long reachable(List<WeakReference<ApplicationContext>> closed) {
		return closed.stream().filter(context -> context.get() != null).count();
	}
}
