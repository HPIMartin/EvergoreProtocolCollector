package dev.schoenberg.evergore.protocolParser.database.stock;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourseReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageTexts;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StockPageReader;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.SqliteFile;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockReadingDatabaseRepositoryTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/stockReadingRepositoryTest.sqlite";
	private static final String HOLDING_ROW = "reading_id || '|' || storage || '|' || item || '|' || quality || '|' || variant || '|' || quantity";
	private static final String READING_ROW = "read_at_epoch_millis || '|' || gildenkasse_gold";
	private static final Instant FIRST = Instant.parse("2026-01-01T05:00:00.123Z");
	private static final Instant SECOND = Instant.parse("2026-01-02T05:00:00Z");
	private static final Instant THIRD = Instant.parse("2026-01-03T05:00:00.5Z");
	private static final StockItem ZWIRN = new StockItem("Zwirn", Optional.empty(), Optional.empty());

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;
	private StockReadingDatabaseRepository tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = SqliteDatabase.open(configurationFor(FRESH_DB_PATH), () -> {}, new LoggerSpy());
		tested = new StockReadingDatabaseRepository(database);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void answersNoNewestReadingBeforeAnyWasKept() {
		Optional<StockReading> newest = tested.newest();

		assertThat(newest).isEmpty();
	}

	@Test
	void answersNoReadingAtAMomentBeforeAnyWasKept() {
		Optional<StockReading> found = tested.at(FIRST);

		assertThat(found).isEmpty();
	}

	@Test
	void listsNoMomentBeforeAnyWasKept() {
		List<Instant> moments = tested.moments();

		assertThat(moments).isEmpty();
	}

	@Test
	void givesBackTheReadingItWasGivenWithItsMomentToTheMillisecond() {
		StockReading reading = readingOf(FIRST, 124009471L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1084),
				holding(GILDENLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2), holding(STADTLAGER, "Kurzschwert", Optional.of(21), Optional.empty(), 1));
		tested.keep(reading);

		Optional<StockReading> newest = tested.newest();

		assertThat(newest).contains(reading);
	}

	@Test
	void keepsAReadingOfAnEmptyStockAndAnEmptyGildenkasse() {
		StockReading reading = readingOf(FIRST, 0L);
		tested.keep(reading);

		Optional<StockReading> newest = tested.newest();

		assertThat(newest).contains(reading);
	}

	@Test
	void storesAReadingWithItsMomentAsEpochMillisAndItsGold() {
		tested.keep(readingOf(FIRST, 124009471L));

		List<String> stored = databaseFile.committedTexts("stock_reading", READING_ROW);

		assertThat(stored).containsExactly(FIRST.toEpochMilli() + "|124009471");
	}

	@Test
	void storesEachHoldingWithNoQualityAsMinusOneAndNoVariantAsNothing() {
		tested
				.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1084),
						holding(GILDENLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2)));

		List<String> stored = databaseFile.committedTexts("stock_holding", HOLDING_ROW);

		assertThat(stored).hasSize(2).allMatch(row -> row.startsWith(firstReadingId() + "|"));
		assertThat(stored).extracting(row -> row.substring(row.indexOf('|') + 1)).containsExactly("STADTLAGER|Zwirn|-1||1084", "GILDENLAGER|Kurzschwert|100|+1|2");
	}

	@Test
	void givesBackAnItemOfQualityZeroApartFromTheSameItemWithNoQuality() {
		StockReading reading = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.of(0), Optional.empty(), 5),
				holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3));
		tested.keep(reading);

		Optional<StockReading> newest = tested.newest();

		assertThat(newest).contains(reading);
	}

	@Test
	void keepsWhatTheReaderReadsOfOneItemAtQualityZeroAndWithNoQuality() {
		List<String> pages = StockPageTexts
				.pages(List.of(StockPageTexts.row(STADTLAGER, "5 Zwirn (0)", "Lagerzugriff Nilda"), StockPageTexts.row(STADTLAGER, "3 Zwirn", "Lagerzugriff Nilda")));
		StockReading reading = new StockReading(FIRST, 1L, new StockPageReader().read(STADTLAGER, pages).holdings());
		tested.keep(reading);

		Optional<StockReading> newest = tested.newest();

		assertThat(newest).contains(reading);
	}

	@Test
	void keepsApartAHoldingOfACategoryOneTheGameCountsUnderNoneAndOneKeptWithoutCategories() {
		StockReading reading = readingOf(FIRST, 1L, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.of("Rohstoffe")),
				new StockHolding(STADTLAGER, "Übungsstück-Adamantrüstung", Optional.empty(), Optional.of("+1"), 3, Optional.of(COUNTED_UNDER_NONE)),
				holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1));
		tested.keep(reading);

		Optional<StockReading> newest = tested.newest();

		assertThat(newest).contains(reading);
	}

	@Test
	void answersTheNewestReadingByItsMomentWhateverTheOrderTheyWereKeptIn() {
		StockReading newest = readingOf(THIRD, 3L, holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 3));
		StockReading oldest = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1));
		StockReading middle = readingOf(SECOND, 2L, holding(STADTLAGER, "Holz", Optional.empty(), Optional.empty(), 2));
		tested.keep(newest);
		tested.keep(oldest);
		tested.keep(middle);

		Optional<StockReading> found = tested.newest();

		assertThat(found).contains(newest);
	}

	@Test
	void answersTheReadingAtItsMomentWithItsOwnHoldingsOnly() {
		StockReading first = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1));
		StockReading second = readingOf(SECOND, 2L, holding(STADTLAGER, "Holz", Optional.empty(), Optional.empty(), 2));
		tested.keep(first);
		tested.keep(second);

		Optional<StockReading> found = tested.at(FIRST);

		assertThat(found).contains(first);
	}

	@Test
	void answersNoReadingAtAMomentNoReadingStartedAt() {
		tested.keep(readingOf(FIRST, 1L));

		Optional<StockReading> found = tested.at(FIRST.plusMillis(1));

		assertThat(found).isEmpty();
	}

	@Test
	void listsTheMomentsOfEveryReadingNewestFirst() {
		tested.keep(readingOf(SECOND, 2L));
		tested.keep(readingOf(THIRD, 3L));
		tested.keep(readingOf(FIRST, 1L));

		List<Instant> moments = tested.moments();

		assertThat(moments).containsExactly(THIRD, SECOND, FIRST);
	}

	@Test
	void keepsTheSameHoldingInTwoReadings() {
		StockHolding zwirn = holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1);
		tested.keep(readingOf(FIRST, 1L, zwirn));
		tested.keep(readingOf(SECOND, 2L, zwirn));

		List<String> stored = databaseFile.committedTexts("stock_holding", "item");

		assertThat(stored).containsExactly("Zwirn", "Zwirn");
	}

	@Test
	void storesTheNameOfAnItemVerbatimWhateverCharactersItHolds() {
		StockReading reading = readingOf(FIRST, 1L, holding(STADTLAGER, "Kristall'-\"Schwert\u0000 (Plan)", Optional.empty(), Optional.empty(), 1));
		tested.keep(reading);

		Optional<StockReading> newest = tested.newest();

		assertThat(newest).contains(reading);
	}

	@Test
	void keepsAReadingInOneCommit() {
		StockReading reading = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1),
				holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 2));

		int commits = databaseFile.commitsDuring(() -> tested.keep(reading));

		assertThat(commits).isEqualTo(1);
	}

	@Test
	void aRefusedHoldingKeepsNoPartOfItsReading() {
		StockReading refused = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1),
				holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 0));

		Throwable refusal = catchThrowable(() -> tested.keep(refused));

		assertThat(refusal).isNotNull();
		assertThat(databaseFile.committedTexts("stock_reading", "id")).isEmpty();
		assertThat(databaseFile.committedTexts("stock_holding", "id")).isEmpty();
	}

	@Test
	void aRefusedReadingLeavesTheReadingKeptBeforeAsItWas() {
		StockReading kept = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1));
		tested.keep(kept);
		StockReading refused = readingOf(SECOND, 2L, holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 0));

		Throwable refusal = catchThrowable(() -> tested.keep(refused));

		Optional<StockReading> newest = tested.newest();
		List<Instant> moments = tested.moments();

		assertThat(refusal).isNotNull();
		assertThat(newest).contains(kept);
		assertThat(moments).containsExactly(FIRST);
	}

	@Test
	void aSecondReadingAtOneMomentIsRefusedAndLeavesTheFirstAsItWas() {
		StockReading kept = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1));
		tested.keep(kept);
		StockReading again = readingOf(FIRST, 2L, holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 2));

		Throwable refusal = catchThrowable(() -> tested.keep(again));

		Optional<StockReading> found = tested.at(FIRST);

		assertThat(refusal).isNotNull();
		assertThat(found).contains(kept);
	}

	@Test
	void givesNoCourseBeforeAnyReadingWasKept() {
		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).isEmpty();
	}

	@Test
	void givesNoCourseOfAnItemNoKeptReadingHolds() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 12)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Unobtainium", Optional.empty(), Optional.empty()));

		assertThat(course).isEmpty();
	}

	@Test
	void givesTheQuantitiesOfBothStoragesApartForOneReading() {
		tested
				.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3),
						holding(GILDENLAGER, "Zwirn", Optional.empty(), Optional.empty(), 4), holding(GILDENLAGER, "Eisen", Optional.empty(), Optional.empty(), 9)));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(FIRST, 3, 4)));
	}

	@Test
	void givesTheReadingsNewestFirstWhateverTheOrderTheyWereKeptIn() {
		tested.keep(readingOf(SECOND, 2L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 2)));
		tested.keep(readingOf(THIRD, 3L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3)));
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1)));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(THIRD, 3, 0), new StockCourseReading(SECOND, 2, 0), new StockCourseReading(FIRST, 1, 0)));
	}

	@Test
	void countsAKeptReadingBetweenTwoReadingsThatHoldTheItemWithZeroInBothStorages() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1)));
		tested.keep(readingOf(SECOND, 2L, holding(GILDENLAGER, "Eisen", Optional.empty(), Optional.empty(), 5)));
		tested.keep(readingOf(THIRD, 3L, holding(GILDENLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3)));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(THIRD, 0, 3), new StockCourseReading(SECOND, 0, 0), new StockCourseReading(FIRST, 1, 0)));
	}

	@Test
	void givesTheCourseOfAnItemHeldOnceAndGoneSinceWithZeroAfterwards() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 12)));
		tested.keep(readingOf(SECOND, 2L));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(SECOND, 0, 0), new StockCourseReading(FIRST, 12, 0)));
	}

	@Test
	void keepsTheCoursesOfOneItemApartByQuality() {
		tested
				.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.empty(), 2),
						holding(STADTLAGER, "Kurzschwert", Optional.of(21), Optional.empty(), 5)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Kurzschwert", Optional.of(100), Optional.empty()));

		assertThat(course).contains(courseOf(new StockCourseReading(FIRST, 2, 0)));
	}

	@Test
	void keepsTheCoursesOfOneItemApartByVariant() {
		tested
				.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 7),
						holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.empty(), 3)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1")));

		assertThat(course).contains(courseOf(new StockCourseReading(FIRST, 7, 0)));
	}

	@Test
	void matchesAnAbsentQualityOnlyWithAnAbsentOne() {
		tested
				.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.of(0), Optional.empty(), 5), holding(STADTLAGER, "Zwirn", Optional.of(100), Optional.empty(), 8),
						holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3)));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(FIRST, 3, 0)));
	}

	@Test
	void matchesAnAbsentVariantOnlyWithAnAbsentOne() {
		tested
				.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.of("+1"), 5),
						holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3)));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(FIRST, 3, 0)));
	}

	@Test
	void givesNoCourseForAQualityOfMinusOneWhichTheColumnUsesForNoQuality() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Zwirn", Optional.of(-1), Optional.empty()));

		assertThat(course).isEmpty();
	}

	@Test
	void givesNoCourseForAnEmptyVariantWhichTheColumnUsesForNoVariant() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Zwirn", Optional.empty(), Optional.of("")));

		assertThat(course).isEmpty();
	}

	@Test
	void givesNoCourseForTheNameOfAnItemHeldInOtherQualityOnly() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 4)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Kurzschwert", Optional.of(80), Optional.of("+1")));

		assertThat(course).isEmpty();
	}

	@Test
	void givesNoCourseForTheNameOfAnItemHeldWithOtherVariantOnly() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 4)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Kurzschwert", Optional.of(100), Optional.empty()));

		assertThat(course).isEmpty();
	}

	@Test
	void givesNoCourseForAVariantOfAnItemHeldWithoutOne() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.empty(), 4)));

		Optional<StockCourse> course = tested.courseOf(new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1")));

		assertThat(course).isEmpty();
	}

	@Test
	void keepsOneCourseWhereTheCategoryOfAnItemChangesBetweenTwoReadings() {
		tested.keep(readingOf(FIRST, 1L, new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1, Optional.of("Handwerksmaterial"))));
		tested.keep(readingOf(SECOND, 2L, new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 2, Optional.of("Rohstoffe"))));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(SECOND, 2, 0), new StockCourseReading(FIRST, 1, 0)));
	}

	@Test
	void countsAReadingKeptWithoutCategoriesLikeAnyOther() {
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1)));
		tested.keep(readingOf(SECOND, 2L, new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 2, Optional.of("Handwerksmaterial"))));

		Optional<StockCourse> course = tested.courseOf(ZWIRN);

		assertThat(course).contains(courseOf(new StockCourseReading(SECOND, 2, 0), new StockCourseReading(FIRST, 1, 0)));
	}

	@Test
	void findsTheCourseOfAnItemWhoseNameHoldsQuotesAndAnUmlautWithoutReadingItAsSql() {
		String name = "Käse'-\"Schwert\u0000 (Plan)";
		tested.keep(readingOf(FIRST, 1L, holding(STADTLAGER, name, Optional.empty(), Optional.empty(), 6)));

		Optional<StockCourse> course = tested.courseOf(new StockItem(name, Optional.empty(), Optional.empty()));

		assertThat(course).contains(courseOf(new StockCourseReading(FIRST, 6, 0)));
	}

	@Test
	void givesAtEveryKeptReadingThePointsTheHoldingsOfThatReadingGive() {
		StockReading first = readingOf(FIRST, 1L, holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 3),
				holding(GILDENLAGER, "Zwirn", Optional.empty(), Optional.empty(), 4), holding(STADTLAGER, "Kurzschwert (Plan)", Optional.of(100), Optional.of("+1"), 2),
				holding(GILDENLAGER, "Kurzschwert (Plan)", Optional.of(0), Optional.empty(), 6), holding(STADTLAGER, "Eisen", Optional.of(0), Optional.empty(), 1),
				holding(GILDENLAGER, "Eisen", Optional.empty(), Optional.empty(), 9));
		StockReading second = readingOf(SECOND, 2L, holding(GILDENLAGER, "Zwirn", Optional.empty(), Optional.empty(), 5),
				holding(GILDENLAGER, "Kurzschwert (Plan)", Optional.of(100), Optional.of("+1"), 7), holding(STADTLAGER, "Eisen", Optional.of(0), Optional.empty(), 8),
				holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 2));
		tested.keep(first);
		tested.keep(second);
		List<StockItem> items = Stream
				.of(first, second)
				.flatMap(reading -> reading.holdings().stream())
				.map(held -> new StockItem(held.item(), held.quality(), held.variant()))
				.distinct()
				.toList();

		List<String> pointsOfTheCourses = items.stream().flatMap(item -> pointsOfTheCourse(item).stream()).toList();
		List<String> pointsOfTheReadings = items.stream().flatMap(item -> Stream.of(SECOND, FIRST).map(readAt -> pointOfTheReading(item, readAt))).toList();

		assertThat(pointsOfTheCourses).isEqualTo(pointsOfTheReadings);
	}

	private List<String> pointsOfTheCourse(StockItem item) {
		return tested.courseOf(item).orElseThrow().readings().stream().map(reading -> pointText(item, reading.readAt(), reading.stadtlager(), reading.gildenlager())).toList();
	}

	private String pointOfTheReading(StockItem item, Instant readAt) {
		List<StockHolding> holdings = tested.at(readAt).orElseThrow().holdings();
		return pointText(item, readAt, quantityOf(holdings, STADTLAGER, item), quantityOf(holdings, GILDENLAGER, item));
	}

	private static int quantityOf(List<StockHolding> holdings, Storage storage, StockItem item) {
		return holdings
				.stream()
				.filter(held -> held.storage() == storage && held.item().equals(item.item()) && held.quality().equals(item.quality()) && held.variant().equals(item.variant()))
				.mapToInt(StockHolding::quantity)
				.sum();
	}

	private static String pointText(StockItem item, Instant readAt, int stadtlager, int gildenlager) {
		return item + " at " + readAt + ": " + stadtlager + " and " + gildenlager;
	}

	private static StockCourse courseOf(StockCourseReading... readings) {
		return new StockCourse(List.of(readings));
	}

	private String firstReadingId() {
		return databaseFile.committedTexts("stock_reading", "id").getFirst();
	}

	private static StockReading readingOf(Instant readAt, long gildenkasse, StockHolding... holdings) {
		return new StockReading(readAt, gildenkasse, List.of(holdings));
	}

	private static StockHolding holding(Storage storage, String item, Optional<Integer> quality, Optional<String> variant, int quantity) {
		return new StockHolding(storage, item, quality, variant, quantity, Optional.empty());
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
