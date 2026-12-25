package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.GermanOrder;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTrip;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripAbstention;

public class LastRunStatus {

	private final AtomicReference<Snapshot> current;

	public LastRunStatus() {
		this(RunDates.none());
	}

	public LastRunStatus(RunDates keptDates) {
		current = new AtomicReference<>(Snapshot.starting(keptDates));
	}

	public static LastRunStatus startedFrom(CollectionHistory history, Logger logger) {
		try {
			return new LastRunStatus(history.runDates());
		} catch (RuntimeException e) {
			logger.error("The dates of the runs could not be read from the kept collections; the service starts without them.", e);
			return new LastRunStatus();
		}
	}

	public void recordSuccessfulScrape(Instant when) {
		current.updateAndGet(snapshot -> snapshot.withLastSuccessfulScrape(when));
	}

	public void recordScrapeFailure(Instant when) {
		current.updateAndGet(snapshot -> snapshot.withLastScrapeFailure(when));
	}

	public void recordSuccessfulRecompute(Instant when, EvaluationResult result) {
		List<String> unknown = List.copyOf(result.unknownItemNames());
		List<String> zeroValued = List.copyOf(result.zeroValuedItemNames());
		List<RoundTrip> roundTripsCopy = List.copyOf(result.roundTrips());
		List<RoundTripAbstention> roundTripAbstentionsCopy = List.copyOf(result.roundTripAbstentions());
		List<String> failed = List.copyOf(result.failedAvatarNames());
		current.updateAndGet(snapshot -> snapshot.withSuccessfulRecompute(when, unknown, zeroValued, roundTripsCopy, roundTripAbstentionsCopy, failed));
	}

	public void recordRecomputeFailure(Instant when) {
		current.updateAndGet(snapshot -> snapshot.withLastRecomputeFailure(when));
	}

	public void recordStockReadingFailure(Instant when) {
		current.updateAndGet(snapshot -> snapshot.withLastStockReadingFailure(when));
	}

	public void recordStockNames(List<String> names) {
		List<String> copy = List.copyOf(names);
		current.updateAndGet(snapshot -> snapshot.withStockUnknownItemNames(copy));
	}

	public Snapshot snapshot() {
		return current.get();
	}

	public record Snapshot(Instant lastSuccessfulScrapeInstant, Instant lastScrapeFailureInstant, Instant lastSuccessfulRecomputeInstant, Instant lastRecomputeFailureInstant,
			boolean recomputeHealthy, boolean recomputeAttempted, List<String> unknownItemNames, List<String> zeroValuedItemNames, List<RoundTrip> roundTrips,
			List<RoundTripAbstention> roundTripAbstentions, List<String> failedAvatarNames, Instant lastStockReadingFailureInstant, List<String> stockUnknownItemNames) {

		public Snapshot {
			unknownItemNames = List.copyOf(unknownItemNames);
			zeroValuedItemNames = List.copyOf(zeroValuedItemNames);
			roundTrips = List.copyOf(roundTrips);
			roundTripAbstentions = List.copyOf(roundTripAbstentions);
			failedAvatarNames = List.copyOf(failedAvatarNames);
			stockUnknownItemNames = List.copyOf(stockUnknownItemNames);
		}

		public List<String> allUnknownItemNames() {
			List<String> all = new ArrayList<>(unknownItemNames);
			all.addAll(stockUnknownItemNames);
			return GermanOrder.distinctSorted(all);
		}

		public Optional<Instant> lastSuccessfulScrape() {
			return Optional.ofNullable(lastSuccessfulScrapeInstant);
		}

		public Optional<Instant> lastScrapeFailure() {
			return Optional.ofNullable(lastScrapeFailureInstant);
		}

		public Optional<Instant> lastSuccessfulRecompute() {
			return Optional.ofNullable(lastSuccessfulRecomputeInstant);
		}

		public Optional<Instant> lastRecomputeFailure() {
			return Optional.ofNullable(lastRecomputeFailureInstant);
		}

		public Optional<Instant> lastStockReadingFailure() {
			return Optional.ofNullable(lastStockReadingFailureInstant);
		}

		private static Snapshot starting(RunDates kept) {
			return new Snapshot(kept.lastSuccessfulScrape().orElse(null), kept.lastScrapeFailure().orElse(null), kept.lastSuccessfulRecompute().orElse(null),
					kept.lastRecomputeFailure().orElse(null), false, false, List.of(), List.of(), List.of(), List.of(), List.of(), kept.lastStockReadingFailure().orElse(null),
					List.of());
		}

		private Snapshot withLastSuccessfulScrape(Instant when) {
			return new Snapshot(when, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy, recomputeAttempted, unknownItemNames,
					zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}

		private Snapshot withLastStockReadingFailure(Instant when) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy,
					recomputeAttempted, unknownItemNames, zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, when, stockUnknownItemNames);
		}

		private Snapshot withStockUnknownItemNames(List<String> names) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy,
					recomputeAttempted, unknownItemNames, zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, names);
		}

		private Snapshot withLastScrapeFailure(Instant when) {
			return new Snapshot(lastSuccessfulScrapeInstant, when, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy, recomputeAttempted,
					unknownItemNames, zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}

		private Snapshot withLastRecomputeFailure(Instant when) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, when, false, true, unknownItemNames, zeroValuedItemNames,
					roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}

		private Snapshot withSuccessfulRecompute(Instant when, List<String> unknownItemNames, List<String> zeroValuedItemNames, List<RoundTrip> roundTrips,
				List<RoundTripAbstention> roundTripAbstentions, List<String> failedAvatarNames) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, when, lastRecomputeFailureInstant, true, true, unknownItemNames, zeroValuedItemNames,
					roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}
	}
}
