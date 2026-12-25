package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;

public class LastCollections {
	private static final int LISTED = 14;
	private static final MovementsAdded NOTHING_ADDED = new MovementsAdded(0, 0);

	private final CollectionHistory history;
	private final RunningCollection running;

	public LastCollections(CollectionHistory history, RunningCollection running) {
		this.history = history;
		this.running = running;
	}

	public List<ListedCollection> newest(Optional<Instant> runningSince) {
		List<KeptCollection> rows = history.newest(LISTED);
		Optional<Instant> runningAfter = running.runningSince();
		return rows.stream().map(row -> listed(row, runningSince, runningAfter)).toList();
	}

	private static ListedCollection listed(KeptCollection row, Optional<Instant> runningSince, Optional<Instant> runningAfter) {
		Optional<Instant> start = Optional.of(row.startedAt());
		Optional<Instant> end = row.end();
		if (runningSince.equals(start) || (end.isEmpty() && runningAfter.equals(start))) {
			return new ListedCollection(row.startedAt(), row.kind(), Optional.empty(), ListedOutcome.RUNNING, List.of(), Optional.empty());
		}
		if (end.isPresent()) {
			ListedOutcome outcome = row.succeeded() ? ListedOutcome.SUCCEEDED : ListedOutcome.FAILED;
			return new ListedCollection(row.startedAt(), row.kind(), end, outcome, failedStepsOf(row),
					Optional.of(row.protocols().flatMap(ProtocolsStep::added).orElse(NOTHING_ADDED)));
		}
		return new ListedCollection(row.startedAt(), row.kind(), Optional.empty(), ListedOutcome.CUT_OFF, List.of(), row.protocols().flatMap(ProtocolsStep::added));
	}

	private static List<FailedStep> failedStepsOf(KeptCollection row) {
		List<FailedStep> failed = new ArrayList<>();
		row.protocols().map(ProtocolsStep::outcome).ifPresent(outcome -> {
			if (outcome == ProtocolsOutcome.NOT_READ) {
				failed.add(FailedStep.PROTOCOLS_NOT_READ);
			}
			if (outcome == ProtocolsOutcome.NOT_STORED) {
				failed.add(FailedStep.MOVEMENTS_NOT_STORED);
			}
		});
		if (row.recompute().filter(step -> step.outcome() == RecomputeOutcome.FAILED).isPresent()) {
			failed.add(FailedStep.FIGURES_NOT_RECOMPUTED);
		}
		if (row.stock().filter(step -> step.outcome() == StockOutcome.NOT_READ).isPresent()) {
			failed.add(FailedStep.STOCK_NOT_READ);
		}
		return failed;
	}
}
