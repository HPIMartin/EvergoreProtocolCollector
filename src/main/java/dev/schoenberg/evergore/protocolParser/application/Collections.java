package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.concurrent.Executor;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;

public class Collections implements RunningCollection {
	private static final Duration HOUR_BETWEEN_STARTS_BY_HAND = Duration.ofHours(1);

	private final GuildCollection collection;
	private final Executor background;
	private final Clock clock;
	private final CollectionHistory history;
	private final Logger logger;
	private Instant runningSince;
	private Instant lastStart;
	private Instant lastStartBeforeThisRun;

	public Collections(GuildCollection collection, Executor background, Clock clock, CollectionHistory history, Logger logger) {
		this.collection = collection;
		this.background = background;
		this.clock = clock;
		this.history = history;
		this.logger = logger;
	}

	public void runDaily() {
		Optional<Instant> start = beginDaily();
		if (start.isEmpty()) {
			logger.info("Daily collection skipped: a collection is already running.");
			return;
		}
		logger.info("Daily collection started.");
		try {
			collection.run(CollectionRecorder.begin(history, start.get(), CollectionKind.DAILY, logger));
		} finally {
			end();
		}
	}

	public StartOutcome startByHand() {
		Begun begun = beginByHand();
		begun.start().ifPresent(this::recordAndHandOver);
		return begun.outcome();
	}

	private void recordAndHandOver(Instant start) {
		try {
			handOverToTheBackground(CollectionRecorder.begin(history, start, CollectionKind.BY_HAND, logger));
		} catch (RuntimeException | Error e) {
			abandonStart();
			logger.error("Collection started by hand failed.", e);
			throw e;
		}
	}

	private void handOverToTheBackground(CollectionRecorder recorder) {
		try {
			logger.info("Collection started by hand.");
			background.execute(() -> runStartedByHand(recorder));
		} catch (RuntimeException | Error e) {
			recorder.withdraw();
			throw e;
		}
	}

	public synchronized CollectionState state() {
		return new CollectionState(runningSince(), nextStartByHandFrom());
	}

	@Override
	public synchronized Optional<Instant> runningSince() {
		return Optional.ofNullable(runningSince);
	}

	public synchronized Optional<Instant> nextStartByHandFrom() {
		if (runningSince != null || lastStart == null) {
			return Optional.empty();
		}
		Instant from = lastStart.plus(HOUR_BETWEEN_STARTS_BY_HAND);
		return clock.instant().isBefore(from) ? Optional.of(from) : Optional.empty();
	}

	private void runStartedByHand(CollectionRecorder recorder) {
		try {
			collection.run(recorder);
		} catch (RuntimeException e) {
			logger.error("Collection started by hand failed.", e);
		} finally {
			end();
		}
	}

	private synchronized Optional<Instant> beginDaily() {
		if (runningSince != null) {
			return Optional.empty();
		}
		return Optional.of(begin());
	}

	private synchronized Begun beginByHand() {
		if (runningSince != null) {
			return Begun.refused(new StartOutcome.AlreadyRunning(runningSince));
		}
		Optional<Instant> acceptedFrom = nextStartByHandFrom();
		if (acceptedFrom.isPresent()) {
			return Begun.refused(new StartOutcome.TooEarly(acceptedFrom.get()));
		}
		return Begun.at(begin());
	}

	private Instant begin() {
		Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
		lastStartBeforeThisRun = lastStart;
		runningSince = now;
		lastStart = now;
		return now;
	}

	private synchronized void abandonStart() {
		runningSince = null;
		lastStart = lastStartBeforeThisRun;
	}

	private synchronized void end() {
		runningSince = null;
	}

	private record Begun(StartOutcome outcome, Optional<Instant> start) {
		static Begun refused(StartOutcome outcome) {
			return new Begun(outcome, Optional.empty());
		}

		static Begun at(Instant start) {
			return new Begun(new StartOutcome.Started(), Optional.of(start));
		}
	}
}
