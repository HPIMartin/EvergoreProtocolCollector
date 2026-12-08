package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import dev.schoenberg.evergore.protocolParser.businessLogic.GermanOrder;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTrip;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripAbstention;

public class LastRunStatus {

	private final AtomicReference<Snapshot> current = new AtomicReference<>(Snapshot.empty());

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
			boolean recomputeHealthy, List<String> unknownItemNames, List<String> zeroValuedItemNames, List<RoundTrip> roundTrips, List<RoundTripAbstention> roundTripAbstentions,
			List<String> failedAvatarNames, Instant lastStockReadingFailureInstant, List<String> stockUnknownItemNames) {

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

		private static Snapshot empty() {
			return new Snapshot(null, null, null, null, false, List.of(), List.of(), List.of(), List.of(), List.of(), null, List.of());
		}

		private Snapshot withLastSuccessfulScrape(Instant when) {
			return new Snapshot(when, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy, unknownItemNames,
					zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}

		private Snapshot withLastStockReadingFailure(Instant when) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy,
					unknownItemNames, zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, when, stockUnknownItemNames);
		}

		private Snapshot withStockUnknownItemNames(List<String> names) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy,
					unknownItemNames, zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, names);
		}

		private Snapshot withLastScrapeFailure(Instant when) {
			return new Snapshot(lastSuccessfulScrapeInstant, when, lastSuccessfulRecomputeInstant, lastRecomputeFailureInstant, recomputeHealthy, unknownItemNames,
					zeroValuedItemNames, roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}

		private Snapshot withLastRecomputeFailure(Instant when) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, lastSuccessfulRecomputeInstant, when, false, unknownItemNames, zeroValuedItemNames,
					roundTrips, roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}

		private Snapshot withSuccessfulRecompute(Instant when, List<String> unknownItemNames, List<String> zeroValuedItemNames, List<RoundTrip> roundTrips,
				List<RoundTripAbstention> roundTripAbstentions, List<String> failedAvatarNames) {
			return new Snapshot(lastSuccessfulScrapeInstant, lastScrapeFailureInstant, when, lastRecomputeFailureInstant, true, unknownItemNames, zeroValuedItemNames, roundTrips,
					roundTripAbstentions, failedAvatarNames, lastStockReadingFailureInstant, stockUnknownItemNames);
		}
	}
}
