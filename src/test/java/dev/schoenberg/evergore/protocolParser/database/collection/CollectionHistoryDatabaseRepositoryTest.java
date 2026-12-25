package dev.schoenberg.evergore.protocolParser.database.collection;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.SqliteFile;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

class CollectionHistoryDatabaseRepositoryTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/collectionHistoryRepositoryTest.sqlite";
	private static final Instant FIRST_START = Instant.parse("2026-01-02T05:00:00Z");
	private static final Instant SECOND_START = Instant.parse("2026-01-03T05:00:00Z");
	private static final Instant THIRD_START = Instant.parse("2026-01-04T05:00:00Z");

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;
	private CollectionHistoryDatabaseRepository tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = openTheDatabase();
		tested = new CollectionHistoryDatabaseRepository(database);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void givesBackACollectionThatJustStartedWithNoStepAndNoEnd() {
		KeptCollection started = KeptCollection.started(FIRST_START, CollectionKind.BY_HAND);
		tested.keep(started);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(started);
	}

	@Test
	void givesBackACollectionCutOffAfterItsProtocolsWithTheStepsItHad() {
		KeptCollection cutOff = KeptCollection
				.started(FIRST_START, CollectionKind.DAILY)
				.withProtocols(ProtocolsStep.stored(FIRST_START.plusSeconds(120), new MovementsAdded(3, 0)));
		tested.keep(cutOff);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(cutOff);
	}

	@ParameterizedTest
	@EnumSource(ProtocolsOutcome.class)
	void givesBackEveryOutcomeOfTheProtocolsWithItsMoment(ProtocolsOutcome outcome) {
		Instant at = FIRST_START.plusSeconds(120);
		ProtocolsStep step = new ProtocolsStep(outcome, at, outcome == ProtocolsOutcome.STORED ? Optional.of(new MovementsAdded(5, 7)) : Optional.empty());
		KeptCollection kept = KeptCollection.started(FIRST_START, CollectionKind.DAILY).withProtocols(step);
		tested.keep(kept);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(kept);
	}

	@ParameterizedTest
	@EnumSource(RecomputeOutcome.class)
	void givesBackEveryOutcomeOfTheRecomputeWithItsMoment(RecomputeOutcome outcome) {
		KeptCollection kept = KeptCollection.started(FIRST_START, CollectionKind.DAILY).withRecompute(new Step<>(outcome, FIRST_START.plusSeconds(121)));
		tested.keep(kept);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(kept);
	}

	@ParameterizedTest
	@EnumSource(StockOutcome.class)
	void givesBackEveryOutcomeOfTheStockReadingWithItsMoment(StockOutcome outcome) {
		KeptCollection kept = KeptCollection.started(FIRST_START, CollectionKind.DAILY).withStock(new Step<>(outcome, FIRST_START.plusSeconds(300)));
		tested.keep(kept);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(kept);
	}

	@ParameterizedTest
	@EnumSource(CollectionKind.class)
	void givesBackEveryKindAndTheEndOfAWholeCollection(CollectionKind kind) {
		KeptCollection whole = ended(FIRST_START, kind);
		tested.keep(whole);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(whole);
	}

	@Test
	void storesTheStartAsEpochMillisAndTheKindAndTheOutcomesByName() {
		tested.keep(ended(FIRST_START, CollectionKind.BY_HAND));

		List<String> stored = databaseFile
				.committedTexts("collection",
						"started_at_epoch_millis || '|' || kind || '|' || protocols || '|' || protocols_at_epoch_millis || '|' || bank_added || '|' || storage_added || '|' || recompute || '|' || recompute_at_epoch_millis || '|' || stock || '|' || stock_at_epoch_millis || '|' || ended_at_epoch_millis");

		assertThat(stored).containsExactly("1767330000000|BY_HAND|STORED|1767330120000|2|3|SUCCEEDED|1767330130000|READ|1767330300000|1767330300000");
	}

	@Test
	void leavesTheColumnsOfAStepThatDidNotEndNull() {
		tested.keep(KeptCollection.started(FIRST_START, CollectionKind.DAILY));

		List<String> stored = databaseFile
				.committedTexts("collection",
						"protocols IS NULL AND protocols_at_epoch_millis IS NULL AND bank_added IS NULL AND storage_added IS NULL AND recompute IS NULL AND recompute_at_epoch_millis IS NULL AND stock IS NULL AND stock_at_epoch_millis IS NULL AND ended_at_epoch_millis IS NULL");

		assertThat(stored).containsExactly("1");
	}

	@Test
	void replacesTheRowOfTheSameStartInsteadOfKeepingASecondOne() {
		KeptCollection started = KeptCollection.started(FIRST_START, CollectionKind.DAILY);
		KeptCollection whole = ended(FIRST_START, CollectionKind.DAILY);
		tested.keep(started);
		tested.keep(whole);

		List<KeptCollection> held = tested.newest(14);
		List<String> rows = databaseFile.committedTexts("collection", "id");

		assertThat(held).containsExactly(whole);
		assertThat(rows).hasSize(1);
	}

	@Test
	void givesTheNewestStartFirst() {
		KeptCollection first = KeptCollection.started(FIRST_START, CollectionKind.DAILY);
		KeptCollection third = KeptCollection.started(THIRD_START, CollectionKind.DAILY);
		KeptCollection second = KeptCollection.started(SECOND_START, CollectionKind.BY_HAND);
		tested.keep(first);
		tested.keep(third);
		tested.keep(second);

		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(third, second, first);
	}

	@Test
	void givesAtMostTheNumberOfCollectionsAskedForTheNewestOnes() {
		KeptCollection first = KeptCollection.started(FIRST_START, CollectionKind.DAILY);
		KeptCollection third = KeptCollection.started(THIRD_START, CollectionKind.DAILY);
		KeptCollection second = KeptCollection.started(SECOND_START, CollectionKind.BY_HAND);
		tested.keep(first);
		tested.keep(second);
		tested.keep(third);

		List<KeptCollection> held = tested.newest(2);

		assertThat(held).containsExactly(third, second);
	}

	@Test
	void withdrawsTheCollectionOfThatStartAndNoOther() {
		KeptCollection first = KeptCollection.started(FIRST_START, CollectionKind.DAILY);
		KeptCollection second = KeptCollection.started(SECOND_START, CollectionKind.BY_HAND);
		tested.keep(first);
		tested.keep(second);

		tested.withdraw(SECOND_START);
		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(first);
	}

	@Test
	void withdrawsNothingWhereNoCollectionStartedAtThatMoment() {
		KeptCollection first = KeptCollection.started(FIRST_START, CollectionKind.DAILY);
		tested.keep(first);

		tested.withdraw(SECOND_START);
		List<KeptCollection> held = tested.newest(14);

		assertThat(held).containsExactly(first);
	}

	@Test
	void keepsTheCollectionsThroughAReopeningOfTheDatabase() {
		KeptCollection whole = ended(FIRST_START, CollectionKind.DAILY);
		tested.keep(whole);
		database.close();
		database = openTheDatabase();
		CollectionHistoryDatabaseRepository reopened = new CollectionHistoryDatabaseRepository(database);

		List<KeptCollection> held = reopened.newest(14);

		assertThat(held).containsExactly(whole);
	}

	@Test
	void datesTheLatestMomentOfAStepWithEachOutcomeOverAllCollectionsAlsoOneCutOff() {
		tested.keep(ended(FIRST_START, CollectionKind.DAILY));
		tested
				.keep(KeptCollection
						.started(SECOND_START, CollectionKind.DAILY)
						.withProtocols(ProtocolsStep.notRead(SECOND_START.plusSeconds(10)))
						.withRecompute(new Step<>(RecomputeOutcome.FAILED, SECOND_START.plusSeconds(20)))
						.withStock(new Step<>(StockOutcome.NOT_READ, SECOND_START.plusSeconds(30)))
						.endedAt(SECOND_START.plusSeconds(30)));
		tested.keep(KeptCollection.started(THIRD_START, CollectionKind.BY_HAND).withProtocols(ProtocolsStep.notStored(THIRD_START.plusSeconds(40))));

		RunDates dates = tested.runDates();

		assertThat(dates)
				.isEqualTo(new RunDates(Optional.of(FIRST_START.plusSeconds(120)), Optional.of(THIRD_START.plusSeconds(40)), Optional.of(FIRST_START.plusSeconds(130)),
						Optional.of(SECOND_START.plusSeconds(20)), Optional.of(SECOND_START.plusSeconds(30))));
	}

	@Test
	void datesAStepOfACollectionOlderThanTheNewest14() {
		tested.keep(ended(FIRST_START, CollectionKind.DAILY));
		for (int day = 1; day <= 15; day++) {
			tested.keep(KeptCollection.started(FIRST_START.plus(day, ChronoUnit.DAYS), CollectionKind.DAILY));
		}

		RunDates dates = tested.runDates();

		assertThat(dates.lastSuccessfulScrape()).contains(FIRST_START.plusSeconds(120));
	}

	@Test
	void datesNoRunWhereNoCollectionWasKept() {
		RunDates dates = tested.runDates();

		assertThat(dates).isEqualTo(RunDates.none());
	}

	private static KeptCollection ended(Instant start, CollectionKind kind) {
		return KeptCollection
				.started(start, kind)
				.withProtocols(ProtocolsStep.stored(start.plusSeconds(120), new MovementsAdded(2, 3)))
				.withRecompute(new Step<>(RecomputeOutcome.SUCCEEDED, start.plusSeconds(130)))
				.withStock(new Step<>(StockOutcome.READ, start.plusSeconds(300)))
				.endedAt(start.plusSeconds(300));
	}

	private static SqliteDatabase openTheDatabase() {
		return SqliteDatabase.open(configurationFor(FRESH_DB_PATH), () -> {}, new LoggerSpy());
	}

	private static Configuration configurationFor(String databasePath) {
		return new Configuration() {
			@Override
			public String getDatabasePath() {
				return databasePath;
			}
		};
	}
}
