package dev.schoenberg.evergore.protocolParser.businessLogic.collection;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class KeptCollectionTest {
	private static final Instant START = Instant.parse("2026-01-02T05:00:00Z");
	private static final Instant LATER = Instant.parse("2026-01-02T05:05:00Z");

	@ParameterizedTest
	@CsvSource({"STORED, SUCCEEDED, READ, true, true", "STORED, SUCCEEDED, NOT_READ, true, true", "STORED, SUCCEEDED, READ, false, true", "NOT_READ, SUCCEEDED, READ, true, false",
			"NOT_STORED, SUCCEEDED, READ, true, false", "STORED, FAILED, READ, true, false", "NOT_READ, FAILED, NOT_READ, true, false"})
	void succeededWhereTheProtocolsWereStoredAndTheRecomputeSucceededWhateverTheStockReadingDidAndWhetherOrNotTheEndWasKept(ProtocolsOutcome protocols, RecomputeOutcome recompute,
			StockOutcome stock, boolean ended, boolean expected) {
		KeptCollection tested = withEveryStep(protocols, recompute, stock, ended);

		boolean succeeded = tested.succeeded();

		assertThat(succeeded).isEqualTo(expected);
	}

	@Test
	void endsAtTheMomentOfItsStockStepWhereEveryStepHasAnOutcomeAndNoEndWasKept() {
		KeptCollection tested = withEveryStep(ProtocolsOutcome.STORED, RecomputeOutcome.SUCCEEDED, StockOutcome.READ, false);

		Optional<Instant> end = tested.end();

		assertThat(end).contains(LATER);
	}

	@Test
	void endsAtTheEndThatWasKept() {
		Instant kept = LATER.plusSeconds(1);
		KeptCollection tested = withEveryStep(ProtocolsOutcome.STORED, RecomputeOutcome.SUCCEEDED, StockOutcome.READ, false).endedAt(kept);

		Optional<Instant> end = tested.end();

		assertThat(end).contains(kept);
	}

	@Test
	void hasNoEndWhileAStepHasNoOutcome() {
		KeptCollection tested = KeptCollection
				.started(START, CollectionKind.DAILY)
				.withProtocols(ProtocolsStep.stored(START, new MovementsAdded(1, 2)))
				.withStock(new Step<>(StockOutcome.READ, LATER));

		Optional<Instant> end = tested.end();

		assertThat(end).isEmpty();
	}

	@Test
	void neverSucceededWhileAStepHasNoOutcome() {
		KeptCollection tested = KeptCollection.started(START, CollectionKind.DAILY).withProtocols(ProtocolsStep.stored(START, new MovementsAdded(1, 2)));

		boolean succeeded = tested.succeeded();

		assertThat(succeeded).isFalse();
	}

	@Test
	void hasAnOutcomeForEveryStepOnlyOnceTheProtocolsTheRecomputeAndTheStockReadingEnded() {
		KeptCollection started = KeptCollection.started(START, CollectionKind.DAILY);
		KeptCollection withProtocols = started.withProtocols(ProtocolsStep.notRead(START));
		KeptCollection withTwoSteps = withProtocols.withRecompute(new Step<>(RecomputeOutcome.FAILED, START));
		KeptCollection withAllSteps = withTwoSteps.withStock(new Step<>(StockOutcome.NOT_READ, LATER));

		List<Boolean> answers = List
				.of(started.everyStepHasAnOutcome(), withProtocols.everyStepHasAnOutcome(), withTwoSteps.everyStepHasAnOutcome(), withAllSteps.everyStepHasAnOutcome());

		assertThat(answers).containsExactly(false, false, false, true);
	}

	@Test
	void refusesAnEndWhileAStepHasNoOutcome() {
		KeptCollection withoutStock = KeptCollection
				.started(START, CollectionKind.BY_HAND)
				.withProtocols(ProtocolsStep.stored(START, new MovementsAdded(1, 2)))
				.withRecompute(new Step<>(RecomputeOutcome.SUCCEEDED, START));

		Throwable refusal = catchThrowable(() -> withoutStock.endedAt(LATER));

		assertThat(refusal).isInstanceOf(IllegalStateException.class);
	}

	private static KeptCollection withEveryStep(ProtocolsOutcome protocols, RecomputeOutcome recompute, StockOutcome stock, boolean ended) {
		ProtocolsStep protocolsStep = new ProtocolsStep(protocols, START, protocols == ProtocolsOutcome.STORED ? Optional.of(new MovementsAdded(0, 0)) : Optional.empty());
		KeptCollection steps = KeptCollection
				.started(START, CollectionKind.DAILY)
				.withProtocols(protocolsStep)
				.withRecompute(new Step<>(recompute, START))
				.withStock(new Step<>(stock, LATER));
		return ended ? steps.endedAt(LATER) : steps;
	}
}
