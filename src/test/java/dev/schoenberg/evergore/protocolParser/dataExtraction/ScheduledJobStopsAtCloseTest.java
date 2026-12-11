package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import io.micronaut.context.ApplicationContext;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.CountingCollections;
import dev.schoenberg.evergore.protocolParser.application.Collections;

import static dev.schoenberg.evergore.protocolParser.CountingCollections.COUNT_THE_DAILY_RUNS;
import static dev.schoenberg.evergore.protocolParser.ThrowawayDatabaseFactory.THROWAWAY_DATABASE_PATH;
import static dev.schoenberg.evergore.protocolParser.dataExtraction.JobCreationHeldUntilTheClose.HOLD_THE_JOB_UNTIL_THE_CLOSE;
import static dev.schoenberg.evergore.protocolParser.dataExtraction.PendingRuns.untilEachPendingRun;
import static java.lang.Thread.State.NEW;
import static java.lang.Thread.State.RUNNABLE;
import static java.lang.Thread.State.TERMINATED;
import static org.assertj.core.api.Assertions.assertThat;

class ScheduledJobStopsAtCloseTest {
	private static final String THROWAWAY_DB_PATH = "build/tmp/test/scheduledJobStopsAtCloseTest.sqlite";
	private static final Duration A_DAY = Duration.ofDays(1);

	@Test
	void aContextClosedDuringTheInitialDelayLeavesNoThreadOfItsJobAndStartsNoCollection() {
		ClosedContext closed = closeDuringTheInitialDelay();

		List<Thread> leftRunning = leftRunning(closed.job().heldThreads());
		int runs = closed.collections().dailyRuns();
		assertThat(runs).isZero();
		assertThat(leftRunning).isEmpty();
	}

	private static ClosedContext closeDuringTheInitialDelay() {
		Map<String, Object> properties = Map.of(THROWAWAY_DATABASE_PATH, THROWAWAY_DB_PATH, COUNT_THE_DAILY_RUNS, true, HOLD_THE_JOB_UNTIL_THE_CLOSE, true);
		try (ApplicationContext context = ApplicationContext.run(properties, "test")) {
			JobCreationHeldUntilTheClose job = context.getBean(JobCreationHeldUntilTheClose.class);
			awaitAHeldJobOrALaterRun(context, job);
			return new ClosedContext(job, (CountingCollections) context.getBean(Collections.class));
		}
	}

	private static void awaitAHeldJobOrALaterRun(ApplicationContext context, JobCreationHeldUntilTheClose job) {
		while (job.heldThreads().isEmpty() && untilEachPendingRun(context).stream().noneMatch(ScheduledJobStopsAtCloseTest::beyondADay)) {
			Thread.onSpinWait();
		}
	}

	private static boolean beyondADay(Duration untilTheRun) {
		return untilTheRun.compareTo(A_DAY) > 0;
	}

	private static List<Thread> leftRunning(List<Thread> threads) {
		threads.forEach(ScheduledJobStopsAtCloseTest::awaitItsRestOrItsEnd);
		return threads.stream().filter(thread -> thread.getState() != TERMINATED).toList();
	}

	private static void awaitItsRestOrItsEnd(Thread thread) {
		Thread.State state = thread.getState();
		while (state == NEW || state == RUNNABLE) {
			Thread.onSpinWait();
			state = thread.getState();
		}
	}

	private record ClosedContext(JobCreationHeldUntilTheClose job, CountingCollections collections) {}
}
