package dev.schoenberg.evergore.protocolParser.monitoring;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.micronaut.health.HealthStatus;
import io.micronaut.management.health.indicator.HealthResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Publisher;
import org.reactivestreams.Subscriber;
import org.reactivestreams.Subscription;

import dev.schoenberg.evergore.protocolParser.application.EvaluationResultFixture;
import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTrip;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripAbstention;

import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.FEDERN;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.HARZ;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.KRISTALLAT;
import static org.assertj.core.api.Assertions.assertThat;

class LastRunHealthIndicatorTest {

	private LastRunStatus lastRunStatus;
	private LastRunHealthIndicator tested;

	@BeforeEach
	void setup() {
		lastRunStatus = new LastRunStatus();
		tested = new LastRunHealthIndicator(lastRunStatus);
	}

	@Test
	void reportsUnknownWhenNoRunHasHappened() {
		HealthResult result = singleResult();

		assertThat(result.getStatus()).isEqualTo(HealthStatus.UNKNOWN);
		assertThat(result.getDetails()).isNull();
	}

	@Test
	void reportsUnknownAfterARestartBeforeTheFirstRecomputeThoughKeptCollectionsDateRuns() {
		LastRunHealthIndicator afterARestart = new LastRunHealthIndicator(new LastRunStatus(keptDates()));

		HealthResult result = singleResultOf(afterARestart);

		assertThat(result.getStatus()).isEqualTo(HealthStatus.UNKNOWN);
	}

	@Test
	void givesTheKeptDatesBesideTheUnknownVerdictAfterARestart() {
		LastRunHealthIndicator afterARestart = new LastRunHealthIndicator(new LastRunStatus(keptDates()));

		HealthResult result = singleResultOf(afterARestart);

		assertThat(result.getDetails())
				.isEqualTo(Map
						.of("lastSuccessfulScrape", "2026-01-02T04:02:00Z", "lastScrapeFailure", "2026-01-03T04:02:00Z", "lastSuccessfulRecompute", "2026-01-02T04:03:00Z",
								"lastRecomputeFailure", "2026-01-03T04:03:00Z", "lastStockReadingFailure", "2026-01-03T04:05:00Z"));
	}

	@Test
	void givesTheVerdictOfTheFirstRecomputeAfterARestartWithTheKeptDatesBesideIt() {
		LastRunStatus afterARestart = new LastRunStatus(keptDates());
		afterARestart.recordSuccessfulRecompute(Instant.parse("2026-01-04T04:03:00Z"), new EvaluationResultFixture().build());

		HealthResult result = singleResultOf(new LastRunHealthIndicator(afterARestart));

		assertThat(result.getStatus()).isEqualTo(HealthStatus.UP);
		assertThat(result.getDetails())
				.isEqualTo(Map
						.of("lastSuccessfulScrape", "2026-01-02T04:02:00Z", "lastScrapeFailure", "2026-01-03T04:02:00Z", "lastSuccessfulRecompute", "2026-01-04T04:03:00Z",
								"lastRecomputeFailure", "2026-01-03T04:03:00Z", "lastStockReadingFailure", "2026-01-03T04:05:00Z"));
	}

	@Test
	void reportsUpWithTimestampDetailAfterSuccessfulRecompute() {
		Instant recorded = Instant.parse("2026-06-21T12:00:00Z");
		lastRunStatus.recordSuccessfulRecompute(recorded, new EvaluationResultFixture().build());

		HealthResult result = singleResult();

		assertThat(result.getStatus()).isEqualTo(HealthStatus.UP);
		assertThat(result.getDetails()).isInstanceOf(Map.class);
		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsKey("lastSuccessfulRecompute");
		assertThat(details.get("lastSuccessfulRecompute")).isEqualTo(recorded.toString());
	}

	@Test
	void reportsItemsKnownToBeWorthNothingApartFromUnknownOnes() {
		lastRunStatus
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"),
						new EvaluationResultFixture()
								.unknownItemNames(List.of("Unobtainium"))
								.zeroValuedItemNames(List.of("Übungsstück-Sorandilaxt", "Mystischer Pfeil", "Übungsstück-Sorandilaxt"))
								.build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details.get("unknownItemCount")).isEqualTo(1);
		assertThat(details.get("unknownItemNames")).isEqualTo(List.of("Unobtainium"));
		assertThat(details.get("zeroValuedItemCount")).isEqualTo(2);
		assertThat(details.get("zeroValuedItemNames")).isEqualTo(List.of("Mystischer Pfeil", "Übungsstück-Sorandilaxt"));
	}

	@Test
	void omitsTheZeroValuedItemDetailWhenNoneOccurredInLastRun() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).doesNotContainKey("zeroValuedItemCount");
	}

	@Test
	void omitsUnknownItemDetailWhenNoneOccurredInLastRun() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).doesNotContainKey("unknownItemCount");
	}

	@Test
	void reportsUnknownItemCountAndNamesWhenPresentInLastRun() {
		lastRunStatus
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Unobtainium", "Unobtainium")).build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsEntry("unknownItemCount", 1);
		assertThat(details).containsEntry("unknownItemNames", List.of("Unobtainium"));
	}

	@Test
	void listsEveryNameListInGermanOrderAndCountsEachNameOnce() {
		lastRunStatus
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"),
						new EvaluationResultFixture()
								.unknownItemNames(List.of("Zunder", "Äxtchen", "Zunder"))
								.zeroValuedItemNames(List.of("Übungsstück-Wollrüstung", "Übungsstück-Ätherrüstung", "Übungsstück-Wollrüstung"))
								.failedAvatarNames(List.of("Zeder", "Ähre", "Zeder"))
								.roundTrips(List.of(new RoundTrip("Zorn", FEDERN, 1), new RoundTrip("Ärger", FEDERN, 1)))
								.roundTripAbstentions(List.of(new RoundTripAbstention("Zorn", FEDERN), new RoundTripAbstention("Ärger", FEDERN)))
								.build());

		Map<String, Object> details = details();

		assertThat(details).containsEntry("unknownItemNames", List.of("Äxtchen", "Zunder")).containsEntry("unknownItemCount", 2);
		assertThat(details).containsEntry("zeroValuedItemNames", List.of("Übungsstück-Ätherrüstung", "Übungsstück-Wollrüstung")).containsEntry("zeroValuedItemCount", 2);
		assertThat(details).containsEntry("failedAvatarNames", List.of("Ähre", "Zeder")).containsEntry("failedAvatarCount", 2);
		assertThat(details).containsEntry("roundTrips", List.of("Ärger: 1 × Federn", "Zorn: 1 × Federn")).containsEntry("roundTripCount", 2);
		assertThat(details).containsEntry("roundTripAbstentions", List.of("Ärger: Federn", "Zorn: Federn")).containsEntry("roundTripAbstentionCount", 2);
	}

	@Test
	void reportsScrapeFailureButNotRecomputeFailureAfterASuccessfulRecomputeFollowedByAFailedScrape() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());
		lastRunStatus.recordScrapeFailure(Instant.parse("2026-06-22T12:00:00Z"));

		HealthResult result = singleResult();

		assertThat(result.getStatus()).isEqualTo(HealthStatus.UP);
		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsKey("lastScrapeFailure");
		assertThat(details).doesNotContainKey("lastRecomputeFailure");
	}

	@Test
	void reportsDownWithRecomputeFailureAfterASuccessfulRecomputeFollowedByAFailedRecompute() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());
		lastRunStatus.recordRecomputeFailure(Instant.parse("2026-06-22T12:00:00Z"));

		HealthResult result = singleResult();

		assertThat(result.getStatus()).isEqualTo(HealthStatus.DOWN);
		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsKey("lastRecomputeFailure");
		assertThat(details).doesNotContainKey("lastScrapeFailure");
	}

	@Test
	void reportsDownWithOnlyTheFailureDetailWhenTheFirstEverRecomputeAttemptFails() {
		lastRunStatus.recordRecomputeFailure(Instant.parse("2026-06-22T12:00:00Z"));

		HealthResult result = singleResult();

		assertThat(result.getStatus()).isEqualTo(HealthStatus.DOWN);
		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsKey("lastRecomputeFailure");
		assertThat(details).doesNotContainKey("lastSuccessfulRecompute");
	}

	@Test
	void datesAFailedStockReadingWithoutCountingItAsAFinding() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());
		lastRunStatus.recordStockReadingFailure(Instant.parse("2026-06-22T12:00:00Z"));

		Map<String, Object> details = details();

		assertThat(details).containsEntry("lastStockReadingFailure", "2026-06-22T12:00:00Z");
		assertThat(details.keySet()).noneMatch(key -> key.endsWith("Count"));
	}

	@Test
	void leavesTheVerdictAndTheOtherFailureDatesAloneWhenOnlyTheStockReadingFailed() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());
		lastRunStatus.recordStockReadingFailure(Instant.parse("2026-06-22T12:00:00Z"));

		HealthResult result = singleResult();

		assertThat(result.getStatus()).isEqualTo(HealthStatus.UP);
		assertThat(details()).doesNotContainKeys("lastScrapeFailure", "lastRecomputeFailure");
	}

	@Test
	void listsTheUnknownItemsOfTheStockWithThoseOfTheProtocolsInOneListAndCountsEachNameOnce() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().unknownItemNames(List.of("Zunder")).build());
		lastRunStatus.recordStockNames(List.of("Marmorstein", "Zunder"));

		Map<String, Object> details = details();

		assertThat(details).containsEntry("unknownItemNames", List.of("Marmorstein", "Zunder")).containsEntry("unknownItemCount", 2);
	}

	@Test
	void reportsTheUnknownItemsOfTheStockWhenTheProtocolsHaveNone() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());
		lastRunStatus.recordStockNames(List.of("Marmorstein"));

		Map<String, Object> details = details();

		assertThat(details).containsEntry("unknownItemNames", List.of("Marmorstein")).containsEntry("unknownItemCount", 1);
	}

	@Test
	void reportsRoundTripCountAndDescriptionsWhenPresentInLastRun() {
		lastRunStatus
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().roundTrips(List.of(new RoundTrip("Alrik", FEDERN, 100))).build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsEntry("roundTripCount", 1);
		assertThat(details).containsEntry("roundTrips", List.of("Alrik: 100 × Federn"));
	}

	@Test
	void listsTheRoundTripsOfOneAvatarByItemRatherThanByQuantityText() {
		lastRunStatus
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"),
						new EvaluationResultFixture().roundTrips(List.of(new RoundTrip("Alrik", HARZ, 10), new RoundTrip("Alrik", FEDERN, 2))).build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsEntry("roundTrips", List.of("Alrik: 2 × Federn", "Alrik: 10 × Harz"));
	}

	@Test
	void omitsTheRoundTripDetailWhenNoneOccurredInLastRun() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).doesNotContainKey("roundTripCount");
		assertThat(details).doesNotContainKey("roundTrips");
	}

	@Test
	void reportsRoundTripAbstentionCountAndDescriptionsWhenPresentInLastRun() {
		lastRunStatus
				.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"),
						new EvaluationResultFixture().roundTripAbstentions(List.of(new RoundTripAbstention("Alrik", KRISTALLAT))).build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).containsEntry("roundTripAbstentionCount", 1);
		assertThat(details).containsEntry("roundTripAbstentions", List.of("Alrik: Kristallat"));
	}

	@Test
	void omitsTheRoundTripAbstentionDetailWhenNoneOccurredInLastRun() {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), new EvaluationResultFixture().build());

		HealthResult result = singleResult();

		@SuppressWarnings("unchecked")
		Map<String, Object> details = (Map<String, Object>) result.getDetails();
		assertThat(details).doesNotContainKey("roundTripAbstentionCount");
		assertThat(details).doesNotContainKey("roundTripAbstentions");
	}

	private static RunDates keptDates() {
		return new RunDates(Optional.of(Instant.parse("2026-01-02T04:02:00Z")), Optional.of(Instant.parse("2026-01-03T04:02:00Z")),
				Optional.of(Instant.parse("2026-01-02T04:03:00Z")), Optional.of(Instant.parse("2026-01-03T04:03:00Z")), Optional.of(Instant.parse("2026-01-03T04:05:00Z")));
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> details() {
		return (Map<String, Object>) singleResult().getDetails();
	}

	private HealthResult singleResult() {
		return singleResultOf(tested);
	}

	private static HealthResult singleResultOf(LastRunHealthIndicator indicator) {
		Publisher<HealthResult> publisher = indicator.getResult();
		HealthResult[] holder = new HealthResult[1];
		publisher.subscribe(new Subscriber<HealthResult>() {
			@Override
			public void onSubscribe(Subscription s) {
				s.request(1);
			}

			@Override
			public void onNext(HealthResult healthResult) {
				holder[0] = healthResult;
			}

			@Override
			public void onError(Throwable t) {
				throw new RuntimeException(t);
			}

			@Override
			public void onComplete() {}
		});
		return holder[0];
	}
}
