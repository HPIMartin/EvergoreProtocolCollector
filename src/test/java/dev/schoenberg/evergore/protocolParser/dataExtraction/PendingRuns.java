package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Delayed;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;

import io.micronaut.context.ApplicationContext;
import io.micronaut.inject.qualifiers.Qualifiers;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.instrument.InstrumentedExecutorService;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

final class PendingRuns {
	private PendingRuns() {}

	static List<Duration> untilEachPendingRun(ApplicationContext context) {
		InstrumentedExecutorService instrumented = (InstrumentedExecutorService) context.getBean(ExecutorService.class, Qualifiers.byName(TaskExecutors.SCHEDULED));
		ScheduledThreadPoolExecutor scheduler = (ScheduledThreadPoolExecutor) instrumented.getTarget();
		return scheduler.getQueue().stream().map(Delayed.class::cast).map(run -> Duration.ofNanos(run.getDelay(NANOSECONDS))).toList();
	}
}
