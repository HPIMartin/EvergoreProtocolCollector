package dev.schoenberg.evergore.protocolParser.businessLogic.collection;

import java.time.Instant;
import java.util.Optional;

public record KeptCollection(Instant startedAt, CollectionKind kind, Optional<ProtocolsStep> protocols, Optional<Step<RecomputeOutcome>> recompute,
		Optional<Step<StockOutcome>> stock, Optional<Instant> endedAt) {
	public KeptCollection {
		if (endedAt.isPresent() && !everyStepHasAnOutcome(protocols, recompute, stock)) {
			throw new IllegalStateException("A collection ends only where all three of its steps have an outcome");
		}
	}

	public static KeptCollection started(Instant startedAt, CollectionKind kind) {
		return new KeptCollection(startedAt, kind, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
	}

	public KeptCollection withProtocols(ProtocolsStep step) {
		return new KeptCollection(startedAt, kind, Optional.of(step), recompute, stock, endedAt);
	}

	public KeptCollection withRecompute(Step<RecomputeOutcome> step) {
		return new KeptCollection(startedAt, kind, protocols, Optional.of(step), stock, endedAt);
	}

	public KeptCollection withStock(Step<StockOutcome> step) {
		return new KeptCollection(startedAt, kind, protocols, recompute, Optional.of(step), endedAt);
	}

	public KeptCollection endedAt(Instant end) {
		return new KeptCollection(startedAt, kind, protocols, recompute, stock, Optional.of(end));
	}

	public Optional<Instant> end() {
		if (endedAt.isPresent()) {
			return endedAt;
		}
		return everyStepHasAnOutcome() ? stock.map(Step::at) : Optional.empty();
	}

	public boolean everyStepHasAnOutcome() {
		return everyStepHasAnOutcome(protocols, recompute, stock);
	}

	public boolean succeeded() {
		boolean protocolsStored = protocols.filter(step -> step.outcome() == ProtocolsOutcome.STORED).isPresent();
		boolean recomputeSucceeded = recompute.filter(step -> step.outcome() == RecomputeOutcome.SUCCEEDED).isPresent();
		return end().isPresent() && protocolsStored && recomputeSucceeded;
	}

	private static boolean everyStepHasAnOutcome(Optional<ProtocolsStep> protocols, Optional<Step<RecomputeOutcome>> recompute, Optional<Step<StockOutcome>> stock) {
		return protocols.isPresent() && recompute.isPresent() && stock.isPresent();
	}
}
