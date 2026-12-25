package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class CollectionRecorderTest {
	private static final Instant START = Instant.parse("2026-01-02T05:00:00Z");
	private static final Instant PROTOCOLS_END = Instant.parse("2026-01-02T05:02:00Z");
	private static final Instant STOCK_END = Instant.parse("2026-01-02T05:05:00Z");

	private final RecordingCollectionHistory history = new RecordingCollectionHistory();
	private final LoggerSpy logger = new LoggerSpy();
	private final ProtocolsStep protocols = ProtocolsStep.stored(PROTOCOLS_END, new MovementsAdded(2, 3));
	private final Step<RecomputeOutcome> recompute = new Step<>(RecomputeOutcome.SUCCEEDED, PROTOCOLS_END);
	private final Step<StockOutcome> stock = new Step<>(StockOutcome.READ, STOCK_END);
	private CollectionRecorder tested;

	@BeforeEach
	void begin() {
		tested = CollectionRecorder.begin(history, START, CollectionKind.BY_HAND, logger);
	}

	@Test
	void keepsTheCollectionAtItsStartWithItsKindAndNoStep() {
		List<KeptCollection> kept = history.kept;

		assertThat(kept).containsExactly(KeptCollection.started(START, CollectionKind.BY_HAND));
	}

	@Test
	void keepsTheWholeRecordAfterEachStepEndedAndAfterTheEnd() {
		KeptCollection started = KeptCollection.started(START, CollectionKind.BY_HAND);

		tested.protocols(protocols);
		tested.recompute(recompute);
		tested.stock(stock);
		tested.end(STOCK_END);

		assertThat(history.kept)
				.containsExactly(started, started.withProtocols(protocols), started.withProtocols(protocols).withRecompute(recompute),
						started.withProtocols(protocols).withRecompute(recompute).withStock(stock),
						started.withProtocols(protocols).withRecompute(recompute).withStock(stock).endedAt(STOCK_END));
	}

	@Test
	void keepsNoEndWhileAStepHasNoOutcome() {
		KeptCollection started = KeptCollection.started(START, CollectionKind.BY_HAND);
		tested.protocols(protocols);
		tested.stock(stock);

		tested.end(STOCK_END);

		assertThat(history.kept).containsExactly(started, started.withProtocols(protocols), started.withProtocols(protocols).withStock(stock));
	}

	@Test
	void withdrawsTheStartOfTheCollection() {
		tested.withdraw();

		assertThat(history.withdrawn).containsExactly(START);
	}

	@Test
	void logsEveryTroubleOfTheHistoryAndGoesOnWhereItFailsOnEveryCall() {
		history.failOnEveryCall(new IllegalStateException("the list cannot be saved"));
		CollectionRecorder failing = CollectionRecorder.begin(history, START, CollectionKind.DAILY, logger);

		Throwable thrown = catchThrowable(() -> {
			failing.protocols(protocols);
			failing.recompute(recompute);
			failing.stock(stock);
			failing.end(STOCK_END);
			failing.withdraw();
		});

		List<String> errors = logger.errorMessages();
		List<Throwable> causes = logger.errorThrowables();
		assertThat(thrown).isNull();
		assertThat(errors).hasSize(6);
		assertThat(causes).hasSize(6).allSatisfy(logged -> assertThat(logged).hasMessage("the list cannot be saved"));
	}

	@Test
	void keepsTheFullRecordAtTheEndWhereOnlyTheFirstCallFailed() {
		RecordingCollectionHistory failingOnce = new RecordingCollectionHistory();
		failingOnce.failOnTheFirstCallOnly(new IllegalStateException("the list was locked"));
		CollectionRecorder recorder = CollectionRecorder.begin(failingOnce, START, CollectionKind.DAILY, logger);

		recorder.protocols(protocols);
		recorder.recompute(recompute);
		recorder.stock(stock);
		recorder.end(STOCK_END);
		KeptCollection last = failingOnce.kept.getLast();
		List<String> errors = logger.errorMessages();

		assertThat(last).isEqualTo(KeptCollection.started(START, CollectionKind.DAILY).withProtocols(protocols).withRecompute(recompute).withStock(stock).endedAt(STOCK_END));
		assertThat(errors).hasSize(1);
	}

	@Test
	void leavesTheCollectionEndedAtItsStockStepWhereOnlyTheWriteOfItsEndFailed() {
		RecordingCollectionHistory failingAtTheEnd = new RecordingCollectionHistory();
		failingAtTheEnd.failOnTheCallOnly(5, new IllegalStateException("the list was locked"));
		CollectionRecorder recorder = CollectionRecorder.begin(failingAtTheEnd, START, CollectionKind.DAILY, logger);

		recorder.protocols(protocols);
		recorder.recompute(recompute);
		recorder.stock(stock);
		recorder.end(STOCK_END.plusSeconds(1));
		KeptCollection last = failingAtTheEnd.kept.getLast();
		Optional<Instant> end = last.end();
		boolean succeeded = last.succeeded();
		List<String> errors = logger.errorMessages();

		assertThat(end).contains(STOCK_END);
		assertThat(succeeded).isTrue();
		assertThat(errors).hasSize(1);
	}
}
