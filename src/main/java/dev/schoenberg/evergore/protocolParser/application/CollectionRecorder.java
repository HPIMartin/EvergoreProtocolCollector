package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;

public class CollectionRecorder {
	private static final String NOT_KEPT = "The list of the last collections could not keep the collection; the collection goes on.";
	private static final String NOT_WITHDRAWN = "The list of the last collections could not take the collection back; the collection goes on.";

	private final CollectionHistory history;
	private final Logger logger;
	private KeptCollection current;

	private CollectionRecorder(CollectionHistory history, KeptCollection current, Logger logger) {
		this.history = history;
		this.current = current;
		this.logger = logger;
	}

	public static CollectionRecorder begin(CollectionHistory history, Instant startedAt, CollectionKind kind, Logger logger) {
		CollectionRecorder recorder = new CollectionRecorder(history, KeptCollection.started(startedAt, kind), logger);
		recorder.keepCurrent();
		return recorder;
	}

	public void protocols(ProtocolsStep step) {
		keep(current.withProtocols(step));
	}

	public void recompute(Step<RecomputeOutcome> step) {
		keep(current.withRecompute(step));
	}

	public void stock(Step<StockOutcome> step) {
		keep(current.withStock(step));
	}

	public void end(Instant at) {
		if (current.everyStepHasAnOutcome()) {
			keep(current.endedAt(at));
		}
	}

	public void withdraw() {
		try {
			history.withdraw(current.startedAt());
		} catch (RuntimeException e) {
			logger.error(NOT_WITHDRAWN, e);
		}
	}

	private void keep(KeptCollection collection) {
		current = collection;
		keepCurrent();
	}

	private void keepCurrent() {
		try {
			history.keep(current);
		} catch (RuntimeException e) {
			logger.error(NOT_KEPT, e);
		}
	}
}
