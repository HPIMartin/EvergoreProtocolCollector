package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;

import static java.util.stream.Stream.of;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class LastCollectionsTest {
	private static final Instant START = Instant.parse("2026-01-02T04:00:00Z");
	private static final Instant LATER = Instant.parse("2026-01-02T04:05:00Z");
	private static final MovementsAdded ADDED = new MovementsAdded(3, 2);
	private static final MovementsAdded NOTHING_ADDED = new MovementsAdded(0, 0);
	private static final Optional<Instant> NOT_RUNNING = Optional.empty();

	private final ReadableCollectionHistory history = new ReadableCollectionHistory();
	private final AtomicReference<Optional<Instant>> running = new AtomicReference<>(Optional.empty());
	private final LastCollections tested = new LastCollections(history, running::get);

	@Test
	void asksTheHistoryForTheNewest14() {
		history.rows = List.of();

		tested.newest(NOT_RUNNING);

		assertThat(history.requestedCounts).containsExactly(14);
	}

	@Test
	void listsTheRowsInTheOrderTheHistoryAnswersThem() {
		Instant older = START.minusSeconds(86400);
		history.rows = List.of(finished(START, CollectionKind.DAILY), finished(older, CollectionKind.BY_HAND));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed)
				.extracting(ListedCollection::startedAt, ListedCollection::kind)
				.containsExactly(tuple(START, CollectionKind.DAILY), tuple(older, CollectionKind.BY_HAND));
	}

	@Test
	void listsACollectionWhoseStepsAllSucceededAsSucceededWithItsEndAndWhatItAdded() {
		history.rows = List.of(finished(START, CollectionKind.DAILY));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.of(LATER), ListedOutcome.SUCCEEDED, List.of(), Optional.of(ADDED)));
	}

	@Test
	void listsACollectionThatCouldNotReadTheStockAsSucceededAndNamesThatStep() {
		history.rows = List.of(finished(START, CollectionKind.DAILY).withStock(new Step<>(StockOutcome.NOT_READ, LATER)));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed)
				.containsExactly(
						new ListedCollection(START, CollectionKind.DAILY, Optional.of(LATER), ListedOutcome.SUCCEEDED, List.of(FailedStep.STOCK_NOT_READ), Optional.of(ADDED)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("failures")
	void listsACollectionWithAFailedStepAsFailedAndNamesEveryFailedStepInTheOrderTheStepsRun(String name, UnaryOperator<KeptCollection> failing, List<FailedStep> steps,
			MovementsAdded added) {
		history.rows = List.of(failing.apply(finished(START, CollectionKind.DAILY)));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.of(LATER), ListedOutcome.FAILED, steps, Optional.of(added)));
	}

	static Stream<Arguments> failures() {
		return of(
				Arguments
						.of("protocols not read", (UnaryOperator<KeptCollection>) collection -> collection.withProtocols(ProtocolsStep.notRead(LATER)),
								List.of(FailedStep.PROTOCOLS_NOT_READ), NOTHING_ADDED),
				Arguments
						.of("movements not stored", (UnaryOperator<KeptCollection>) collection -> collection.withProtocols(ProtocolsStep.notStored(LATER)),
								List.of(FailedStep.MOVEMENTS_NOT_STORED), NOTHING_ADDED),
				Arguments
						.of("figures not recomputed", (UnaryOperator<KeptCollection>) collection -> collection.withRecompute(new Step<>(RecomputeOutcome.FAILED, LATER)),
								List.of(FailedStep.FIGURES_NOT_RECOMPUTED), ADDED),
				Arguments
						.of("movements not stored, figures not recomputed and stock not read",
								(UnaryOperator<KeptCollection>) collection -> collection
										.withProtocols(ProtocolsStep.notStored(LATER))
										.withRecompute(new Step<>(RecomputeOutcome.FAILED, LATER))
										.withStock(new Step<>(StockOutcome.NOT_READ, LATER)),
								List.of(FailedStep.MOVEMENTS_NOT_STORED, FailedStep.FIGURES_NOT_RECOMPUTED, FailedStep.STOCK_NOT_READ), NOTHING_ADDED));
	}

	@Test
	void listsACollectionWithoutAnEndWhoseStartIsTheRunningOneAsRunningWithNothingYetNamedOrAdded() {
		history.rows = List.of(cutOffAfterAFailedRecompute(CollectionKind.BY_HAND));

		List<ListedCollection> listed = tested.newest(Optional.of(START));

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.BY_HAND, Optional.empty(), ListedOutcome.RUNNING, List.of(), Optional.empty()));
	}

	@Test
	void listsTheRowWhoseStartIsTheRunningOneAsRunningWhateverItHoldsAlsoWhereItsStepsAllEnded() {
		history.rows = List.of(finished(START, CollectionKind.DAILY));

		List<ListedCollection> listed = tested.newest(Optional.of(START));

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.empty(), ListedOutcome.RUNNING, List.of(), Optional.empty()));
	}

	@Test
	void listsAFinishedCollectionAsEndedWhereOnlyTheReadAfterTheHistoryNamesItAsRunning() {
		history.rows = List.of(finished(START, CollectionKind.DAILY));
		history.whileRead = () -> running.set(Optional.of(START));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).extracting(ListedCollection::outcome).containsExactly(ListedOutcome.SUCCEEDED);
	}

	@Test
	void listsACollectionWithAnOutcomeForEveryStepAndNoKeptEndAsEndedAtItsStockStep() {
		history.rows = List.of(finishedWithoutItsKeptEnd(START, CollectionKind.DAILY));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.of(LATER), ListedOutcome.SUCCEEDED, List.of(), Optional.of(ADDED)));
	}

	@Test
	void listsACollectionAsSucceededWhereOnlyTheWriteOfItsEndFailed() {
		RecordingCollectionHistory recording = new RecordingCollectionHistory();
		recording.failOnTheCallOnly(5, new IllegalStateException("the list was locked"));
		CollectionRecorder recorder = CollectionRecorder.begin(recording, START, CollectionKind.DAILY, new LoggerSpy());
		recorder.protocols(ProtocolsStep.stored(START, ADDED));
		recorder.recompute(new Step<>(RecomputeOutcome.SUCCEEDED, START));
		recorder.stock(new Step<>(StockOutcome.READ, LATER));
		recorder.end(LATER.plusSeconds(1));
		history.rows = List.of(recording.kept.getLast());

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.of(LATER), ListedOutcome.SUCCEEDED, List.of(), Optional.of(ADDED)));
	}

	@Test
	void listsACollectionWithoutAnEndWhichIsNotTheRunningOneAsCutOffWithWhatItAddedAndNoFailedStep() {
		history.rows = List.of(cutOffAfterAFailedRecompute(CollectionKind.DAILY));

		List<ListedCollection> listed = tested.newest(Optional.of(LATER));

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.empty(), ListedOutcome.CUT_OFF, List.of(), Optional.of(ADDED)));
	}

	@Test
	void listsACutOffCollectionWhoseProtocolsWereNotStoredWithNoCountOfWhatItAdded() {
		history.rows = List.of(KeptCollection.started(START, CollectionKind.DAILY).withProtocols(ProtocolsStep.notStored(START)));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.empty(), ListedOutcome.CUT_OFF, List.of(), Optional.empty()));
	}

	@Test
	void listsACutOffCollectionThatReachedNoStepWithNoCountOfWhatItAdded() {
		history.rows = List.of(KeptCollection.started(START, CollectionKind.DAILY));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).containsExactly(new ListedCollection(START, CollectionKind.DAILY, Optional.empty(), ListedOutcome.CUT_OFF, List.of(), Optional.empty()));
	}

	@Test
	void listsACollectionThatStartedWhileTheHistoryWasReadAsRunning() {
		history.rows = List.of(KeptCollection.started(START, CollectionKind.DAILY));
		history.whileRead = () -> running.set(Optional.of(START));

		List<ListedCollection> listed = tested.newest(NOT_RUNNING);

		assertThat(listed).extracting(ListedCollection::outcome).containsExactly(ListedOutcome.RUNNING);
	}

	@Test
	void listsACollectionThatEndedWhileTheHistoryWasReadAsRunningWhereTheRowShowsNoEnd() {
		history.rows = List.of(KeptCollection.started(START, CollectionKind.DAILY));
		history.whileRead = () -> running.set(Optional.empty());

		List<ListedCollection> listed = tested.newest(Optional.of(START));

		assertThat(listed).extracting(ListedCollection::outcome).containsExactly(ListedOutcome.RUNNING);
	}

	private static KeptCollection cutOffAfterAFailedRecompute(CollectionKind kind) {
		return KeptCollection.started(START, kind).withProtocols(ProtocolsStep.stored(START, ADDED)).withRecompute(new Step<>(RecomputeOutcome.FAILED, START));
	}

	private static KeptCollection finished(Instant start, CollectionKind kind) {
		return finishedWithoutItsKeptEnd(start, kind).endedAt(LATER);
	}

	private static KeptCollection finishedWithoutItsKeptEnd(Instant start, CollectionKind kind) {
		return KeptCollection
				.started(start, kind)
				.withProtocols(ProtocolsStep.stored(start, ADDED))
				.withRecompute(new Step<>(RecomputeOutcome.SUCCEEDED, start))
				.withStock(new Step<>(StockOutcome.READ, LATER));
	}
}
