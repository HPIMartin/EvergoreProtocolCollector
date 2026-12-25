package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;

import static org.assertj.core.api.Assertions.assertThat;

class LastRunStatusTest {

	private LastRunStatus tested;

	@BeforeEach
	void setup() {
		tested = new LastRunStatus();
	}

	private LastRunStatus.Snapshot snapshot() {
		return tested.snapshot();
	}

	@Test
	void isEmptyInitiallyForScrapeAndRecomputeOutcomes() {
		LastRunStatus.Snapshot snapshot = snapshot();

		assertThat(snapshot.lastSuccessfulScrape()).isEmpty();
		assertThat(snapshot.lastScrapeFailure()).isEmpty();
		assertThat(snapshot.lastSuccessfulRecompute()).isEmpty();
		assertThat(snapshot.lastRecomputeFailure()).isEmpty();
	}

	@Test
	void startsWithTheDatesTheKeptCollectionsGive() {
		RunDates kept = new RunDates(Optional.of(Instant.parse("2026-01-02T04:02:00Z")), Optional.of(Instant.parse("2026-01-03T04:02:00Z")),
				Optional.of(Instant.parse("2026-01-02T04:03:00Z")), Optional.of(Instant.parse("2026-01-03T04:03:00Z")), Optional.of(Instant.parse("2026-01-03T04:05:00Z")));
		LastRunStatus afterARestart = new LastRunStatus(kept);

		LastRunStatus.Snapshot snapshot = afterARestart.snapshot();

		assertThat(new RunDates(snapshot.lastSuccessfulScrape(), snapshot.lastScrapeFailure(), snapshot.lastSuccessfulRecompute(), snapshot.lastRecomputeFailure(),
				snapshot.lastStockReadingFailure())).isEqualTo(kept);
	}

	@Test
	void startsWithTheDatesTheHistoryAnswers() {
		ReadableCollectionHistory history = new ReadableCollectionHistory();
		history.dates = new RunDates(Optional.of(Instant.parse("2026-01-02T04:02:00Z")), Optional.empty(), Optional.of(Instant.parse("2026-01-02T04:03:00Z")), Optional.empty(),
				Optional.empty());

		LastRunStatus.Snapshot snapshot = LastRunStatus.startedFrom(history, new LoggerSpy()).snapshot();

		assertThat(snapshot.lastSuccessfulScrape()).contains(Instant.parse("2026-01-02T04:02:00Z"));
		assertThat(snapshot.lastSuccessfulRecompute()).contains(Instant.parse("2026-01-02T04:03:00Z"));
	}

	@Test
	void startsWithNoDateWhereTheHistoryCannotBeRead() {
		ReadableCollectionHistory history = new ReadableCollectionHistory();
		history.datesFailure = new IllegalStateException("the table is locked");

		LastRunStatus.Snapshot snapshot = LastRunStatus.startedFrom(history, new LoggerSpy()).snapshot();

		assertThat(snapshot.lastSuccessfulScrape()).isEmpty();
		assertThat(snapshot.lastStockReadingFailure()).isEmpty();
	}

	@Test
	void logsAnErrorWhereTheHistoryCannotBeRead() {
		ReadableCollectionHistory history = new ReadableCollectionHistory();
		history.datesFailure = new IllegalStateException("the table is locked");
		LoggerSpy logger = new LoggerSpy();

		LastRunStatus.startedFrom(history, logger);

		assertThat(logger.errorThrowables()).containsExactly(history.datesFailure);
	}

	@Test
	void hasAttemptedNoRecomputeAtTheStartEvenWhereKeptCollectionsDateOne() {
		RunDates kept = new RunDates(Optional.empty(), Optional.empty(), Optional.of(Instant.parse("2026-01-02T04:03:00Z")), Optional.of(Instant.parse("2026-01-03T04:03:00Z")),
				Optional.empty());
		LastRunStatus afterARestart = new LastRunStatus(kept);

		boolean attempted = afterARestart.snapshot().recomputeAttempted();

		assertThat(attempted).isFalse();
	}

	@Test
	void hasAttemptedARecomputeOnceOneSucceeded() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().build());

		boolean attempted = snapshot().recomputeAttempted();

		assertThat(attempted).isTrue();
	}

	@Test
	void hasAttemptedARecomputeOnceOneFailed() {
		tested.recordRecomputeFailure(Instant.parse("2026-06-21T08:00:00Z"));

		boolean attempted = snapshot().recomputeAttempted();

		assertThat(attempted).isTrue();
	}

	@Test
	void recordsTheSuccessfulScrapeInstant() {
		Instant first = Instant.parse("2026-06-21T08:00:00Z");
		Instant second = Instant.parse("2026-06-21T10:00:00Z");

		tested.recordSuccessfulScrape(first);
		tested.recordSuccessfulScrape(second);

		assertThat(snapshot().lastSuccessfulScrape()).contains(second);
	}

	@Test
	void recordsTheScrapeFailureInstant() {
		Instant first = Instant.parse("2026-06-21T08:00:00Z");
		Instant second = Instant.parse("2026-06-21T10:00:00Z");

		tested.recordScrapeFailure(first);
		tested.recordScrapeFailure(second);

		assertThat(snapshot().lastScrapeFailure()).contains(second);
	}

	@Test
	void recordsTheSuccessfulRecomputeInstant() {
		Instant first = Instant.parse("2026-06-21T08:00:00Z");
		Instant second = Instant.parse("2026-06-21T10:00:00Z");

		tested.recordSuccessfulRecompute(first, new EvaluationResultFixture().build());
		tested.recordSuccessfulRecompute(second, new EvaluationResultFixture().build());

		assertThat(snapshot().lastSuccessfulRecompute()).contains(second);
	}

	@Test
	void recordsTheRecomputeFailureInstant() {
		Instant first = Instant.parse("2026-06-21T08:00:00Z");
		Instant second = Instant.parse("2026-06-21T10:00:00Z");

		tested.recordRecomputeFailure(first);
		tested.recordRecomputeFailure(second);

		assertThat(snapshot().lastRecomputeFailure()).contains(second);
	}

	@Test
	void scrapeAndRecomputeOutcomesAreRecordedIndependently() {
		Instant scrapeSuccess = Instant.parse("2026-06-21T08:00:00Z");
		Instant scrapeFailure = Instant.parse("2026-06-21T09:00:00Z");
		Instant recomputeSuccess = Instant.parse("2026-06-21T10:00:00Z");
		Instant recomputeFailure = Instant.parse("2026-06-21T11:00:00Z");

		tested.recordSuccessfulScrape(scrapeSuccess);
		tested.recordScrapeFailure(scrapeFailure);
		tested.recordSuccessfulRecompute(recomputeSuccess, new EvaluationResultFixture().build());
		tested.recordRecomputeFailure(recomputeFailure);

		LastRunStatus.Snapshot snapshot = snapshot();
		assertThat(snapshot.lastSuccessfulScrape()).contains(scrapeSuccess);
		assertThat(snapshot.lastScrapeFailure()).contains(scrapeFailure);
		assertThat(snapshot.lastSuccessfulRecompute()).contains(recomputeSuccess);
		assertThat(snapshot.lastRecomputeFailure()).contains(recomputeFailure);
	}

	@Test
	void isNotRecomputeHealthyInitially() {
		assertThat(snapshot().recomputeHealthy()).isFalse();
	}

	@Test
	void becomesRecomputeHealthyAfterASuccessfulRecompute() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().build());

		assertThat(snapshot().recomputeHealthy()).isTrue();
	}

	@Test
	void becomesRecomputeUnhealthyAfterARecomputeFailureFollowingASuccess() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().build());
		tested.recordRecomputeFailure(Instant.parse("2026-06-21T09:00:00Z"));

		assertThat(snapshot().recomputeHealthy()).isFalse();
	}

	@Test
	void becomesRecomputeHealthyAgainAfterASubsequentSuccessFollowingAFailure() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().build());
		tested.recordRecomputeFailure(Instant.parse("2026-06-21T09:00:00Z"));
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T10:00:00Z"), new EvaluationResultFixture().build());

		assertThat(snapshot().recomputeHealthy()).isTrue();
	}

	@Test
	void hasNoUnknownItemNamesInitially() {
		assertThat(snapshot().unknownItemNames()).isEmpty();
	}

	@Test
	void recordsTheUnknownItemNamesOfTheLastRun() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Unobtainium", "Unobtainium")).build());

		assertThat(snapshot().unknownItemNames()).containsExactly("Unobtainium", "Unobtainium");
	}

	@Test
	void clearsThePreviousRunsUnknownItemAndFailedAvatarNamesOnACleanRecompute() {
		tested
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"),
						new EvaluationResultFixture().unknownItemNames(List.of("Unobtainium")).failedAvatarNames(List.of("Zwerg")).build());

		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T09:00:00Z"), new EvaluationResultFixture().build());

		LastRunStatus.Snapshot snapshot = snapshot();
		assertThat(snapshot.unknownItemNames()).isEmpty();
		assertThat(snapshot.failedAvatarNames()).isEmpty();
	}

	@Test
	void recordsTheZeroValuedItemNamesOfTheLastRun() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().zeroValuedItemNames(List.of("Übungsstück-Sorandilaxt")).build());

		assertThat(snapshot().zeroValuedItemNames()).containsExactly("Übungsstück-Sorandilaxt");
	}

	@Test
	void clearsThePreviousRunsZeroValuedItemNamesOnACleanRecompute() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().zeroValuedItemNames(List.of("Übungsstück-Sorandilaxt")).build());

		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T09:00:00Z"), new EvaluationResultFixture().build());

		assertThat(snapshot().zeroValuedItemNames()).isEmpty();
	}

	@Test
	void keepsTheLastSuccessfulRunsZeroValuedItemNamesWhenTheNextRecomputeFails() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().zeroValuedItemNames(List.of("Übungsstück-Sorandilaxt")).build());

		tested.recordRecomputeFailure(Instant.parse("2026-06-21T09:00:00Z"));

		assertThat(snapshot().zeroValuedItemNames()).containsExactly("Übungsstück-Sorandilaxt");
	}

	@Test
	void keepsTheLastSuccessfulRunsInstantAndNamesWhenTheNextRecomputeFails() {
		tested
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"),
						new EvaluationResultFixture().unknownItemNames(List.of("Unobtainium")).failedAvatarNames(List.of("Zwerg")).build());

		tested.recordRecomputeFailure(Instant.parse("2026-06-21T09:00:00Z"));

		LastRunStatus.Snapshot snapshot = snapshot();
		assertThat(snapshot.lastSuccessfulRecompute()).contains(Instant.parse("2026-06-21T08:00:00Z"));
		assertThat(snapshot.unknownItemNames()).containsExactly("Unobtainium");
		assertThat(snapshot.failedAvatarNames()).containsExactly("Zwerg");
		assertThat(snapshot.recomputeHealthy()).isFalse();
	}

	@Test
	void hasNoStockReadingFailureInitially() {
		assertThat(snapshot().lastStockReadingFailure()).isEmpty();
	}

	@Test
	void recordsTheStockReadingFailureInstant() {
		Instant first = Instant.parse("2026-06-21T08:00:00Z");
		Instant second = Instant.parse("2026-06-21T10:00:00Z");

		tested.recordStockReadingFailure(first);
		tested.recordStockReadingFailure(second);

		assertThat(snapshot().lastStockReadingFailure()).contains(second);
	}

	@Test
	void keepsTheStockReadingFailureWhenTheScrapeAndTheRecomputeAreRecorded() {
		Instant failure = Instant.parse("2026-06-21T08:00:00Z");
		tested.recordStockReadingFailure(failure);

		tested.recordSuccessfulScrape(Instant.parse("2026-06-21T09:00:00Z"));
		tested.recordScrapeFailure(Instant.parse("2026-06-21T09:30:00Z"));
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T10:00:00Z"), new EvaluationResultFixture().build());
		tested.recordRecomputeFailure(Instant.parse("2026-06-21T11:00:00Z"));

		assertThat(snapshot().lastStockReadingFailure()).contains(failure);
	}

	@Test
	void hasNoUnknownItemNamesOfTheStockInitially() {
		assertThat(snapshot().allUnknownItemNames()).isEmpty();
	}

	@Test
	void listsTheUnknownNamesOfTheStockBesideTheProtocolsInGermanOrderEachOnce() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Zunder", "Bernstaub", "Zunder")).build());

		tested.recordStockNames(List.of("Marmorstein", "Zunder", "Äpfel"));

		assertThat(snapshot().allUnknownItemNames()).containsExactly("Äpfel", "Bernstaub", "Marmorstein", "Zunder");
	}

	@Test
	void keepsTheUnknownNamesOfTheProtocolsAsTheyWereWhenTheNamesOfTheStockAreRecorded() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Unobtainium", "Unobtainium")).build());

		tested.recordStockNames(List.of("Marmorstein"));

		assertThat(snapshot().unknownItemNames()).containsExactly("Unobtainium", "Unobtainium");
	}

	@Test
	void replacesTheNamesOfTheStockAtEachRecording() {
		tested.recordStockNames(List.of("Marmorstein", "Zunder"));

		tested.recordStockNames(List.of("Zunder"));

		assertThat(snapshot().allUnknownItemNames()).containsExactly("Zunder");
	}

	@Test
	void keepsTheNamesOfTheStockWhenTheNextRecomputeSucceedsAndReplacesOnlyTheProtocolsNames() {
		tested.recordSuccessfulRecompute(Instant.parse("2026-06-21T08:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Bernstaub")).build());
		tested.recordStockNames(List.of("Marmorstein"));

		tested.recordSuccessfulRecompute(Instant.parse("2026-06-22T08:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Zunder")).build());

		assertThat(snapshot().allUnknownItemNames()).containsExactly("Marmorstein", "Zunder");
	}

	@Test
	void keepsTheNamesOfTheStockWhenTheNextRecomputeFails() {
		tested.recordStockNames(List.of("Marmorstein"));

		tested.recordRecomputeFailure(Instant.parse("2026-06-22T08:00:00Z"));

		assertThat(snapshot().allUnknownItemNames()).containsExactly("Marmorstein");
	}

	@Test
	void keepsTheNamesOfTheStockWhenAStockReadingFailureAndAScrapeOutcomeAreRecorded() {
		tested.recordStockNames(List.of("Marmorstein"));

		tested.recordStockReadingFailure(Instant.parse("2026-06-22T08:00:00Z"));
		tested.recordSuccessfulScrape(Instant.parse("2026-06-22T09:00:00Z"));
		tested.recordScrapeFailure(Instant.parse("2026-06-22T10:00:00Z"));

		assertThat(snapshot().allUnknownItemNames()).containsExactly("Marmorstein");
	}

	@Test
	void keepsTheScrapeAndTheRecomputeOutcomesWhenAStockReadingFailureIsRecorded() {
		Instant scrapeSuccess = Instant.parse("2026-06-21T08:00:00Z");
		Instant scrapeFailure = Instant.parse("2026-06-21T09:00:00Z");
		Instant recomputeSuccess = Instant.parse("2026-06-21T10:00:00Z");
		Instant recomputeFailure = Instant.parse("2026-06-21T11:00:00Z");
		tested.recordSuccessfulScrape(scrapeSuccess);
		tested.recordScrapeFailure(scrapeFailure);
		tested.recordSuccessfulRecompute(recomputeSuccess, new EvaluationResultFixture().unknownItemNames(List.of("Unobtainium")).build());
		tested.recordRecomputeFailure(recomputeFailure);

		tested.recordStockReadingFailure(Instant.parse("2026-06-21T12:00:00Z"));

		LastRunStatus.Snapshot snapshot = snapshot();
		assertThat(snapshot.lastSuccessfulScrape()).contains(scrapeSuccess);
		assertThat(snapshot.lastScrapeFailure()).contains(scrapeFailure);
		assertThat(snapshot.lastSuccessfulRecompute()).contains(recomputeSuccess);
		assertThat(snapshot.lastRecomputeFailure()).contains(recomputeFailure);
		assertThat(snapshot.unknownItemNames()).containsExactly("Unobtainium");
		assertThat(snapshot.recomputeHealthy()).isFalse();
	}
}
