package dev.schoenberg.evergore.protocolParser;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.annotation.Requires;

import dev.schoenberg.evergore.protocolParser.application.Collections;

@Singleton
@Replaces(Collections.class)
@Requires(property = CountingCollections.COUNT_THE_DAILY_RUNS)
public class CountingCollections extends Collections {
	public static final String COUNT_THE_DAILY_RUNS = "test.count-the-daily-runs";

	private final AtomicInteger dailyRuns = new AtomicInteger();

	public CountingCollections() {
		super(null, Runnable::run, Clock.systemUTC(), null, new LoggerSpy());
	}

	@Override
	public void runDaily() {
		dailyRuns.incrementAndGet();
	}

	public int dailyRuns() {
		return dailyRuns.get();
	}
}
