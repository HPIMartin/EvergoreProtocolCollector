package dev.schoenberg.evergore.protocolParser.database.stock;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.SqliteFile;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

class StockPageChoiceDatabaseRepositoryTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/stockPageChoiceRepositoryTest.sqlite";
	private static final String CHOICE_ROW = "item || '|' || quality || '|' || variant || '|' || shown";
	private static final String THRESHOLD_ROW = "item || '|' || quality || '|' || variant || '|' || threshold";
	private static final StockItem EISENBARREN = new StockItem("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1"));
	private static final StockItem KURZSCHWERT_PLAIN = new StockItem("Kurzschwert", Optional.of(100), Optional.empty());
	private static final StockItem KURZSCHWERT_OF_80 = new StockItem("Kurzschwert", Optional.of(80), Optional.empty());
	private static final StockItem ZWIRN_OF_QUALITY_ZERO = new StockItem("Zwirn", Optional.of(0), Optional.empty());
	private static final StockItem ZWIRN_WITH_NO_QUALITY = new StockItem("Zwirn", Optional.empty(), Optional.empty());

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;
	private StockPageChoiceDatabaseRepository tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = openTheDatabase();
		tested = new StockPageChoiceDatabaseRepository(database);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void holdsNoChoiceBeforeOneWasMade() {
		List<StockPageChoice> held = tested.all();

		assertThat(held).isEmpty();
	}

	@Test
	void givesBackEveryChoiceItWasGivenWithItsItemQualityAndVariantAndWhetherItShows() {
		StockPageChoice shown = new StockPageChoice(EISENBARREN, true);
		StockPageChoice hidden = new StockPageChoice(KURZSCHWERT_PLUS_ONE, false);
		tested.choose(shown);
		tested.choose(hidden);

		List<StockPageChoice> held = tested.all();

		assertThat(held).containsExactlyInAnyOrder(shown, hidden);
	}

	@Test
	void holdsTheChoicesOfOneItemInItsQualitiesAndVariantsApart() {
		StockPageChoice plusOne = new StockPageChoice(KURZSCHWERT_PLUS_ONE, true);
		StockPageChoice plain = new StockPageChoice(KURZSCHWERT_PLAIN, false);
		StockPageChoice of80 = new StockPageChoice(KURZSCHWERT_OF_80, true);
		tested.choose(plusOne);
		tested.choose(plain);
		tested.choose(of80);

		List<StockPageChoice> held = tested.all();

		assertThat(held).containsExactlyInAnyOrder(plusOne, plain, of80);
	}

	@Test
	void holdsAnItemOfQualityZeroApartFromTheSameItemWithNoQuality() {
		StockPageChoice ofZero = new StockPageChoice(ZWIRN_OF_QUALITY_ZERO, true);
		StockPageChoice ofNone = new StockPageChoice(ZWIRN_WITH_NO_QUALITY, false);
		tested.choose(ofZero);
		tested.choose(ofNone);

		List<StockPageChoice> held = tested.all();

		assertThat(held).containsExactlyInAnyOrder(ofZero, ofNone);
	}

	@Test
	void storesNoQualityAsMinusOneNoVariantAsNothingAndWhetherItShowsAsOneOrZero() {
		tested.choose(new StockPageChoice(EISENBARREN, false));
		tested.choose(new StockPageChoice(KURZSCHWERT_PLUS_ONE, true));

		List<String> stored = databaseFile.committedTexts("stock_page_choice", CHOICE_ROW);

		assertThat(stored).containsExactlyInAnyOrder("Eisenbarren|-1||0", "Kurzschwert|100|+1|1");
	}

	@Test
	void changesTheChoiceOfAnItemMadeBeforeAndKeepsOneRowForIt() {
		tested.choose(new StockPageChoice(EISENBARREN, true));
		StockPageChoice changed = new StockPageChoice(EISENBARREN, false);
		tested.choose(changed);

		List<StockPageChoice> held = tested.all();
		List<String> rows = databaseFile.committedTexts("stock_page_choice", "id");

		assertThat(held).containsExactly(changed);
		assertThat(rows).hasSize(1);
	}

	@Test
	void givesTheChoicesInTheOrderTheyWereFirstMadeWhateverChangedSince() {
		tested.choose(new StockPageChoice(KURZSCHWERT_PLUS_ONE, true));
		tested.choose(new StockPageChoice(EISENBARREN, true));
		tested.choose(new StockPageChoice(ZWIRN_WITH_NO_QUALITY, true));
		tested.choose(new StockPageChoice(KURZSCHWERT_PLUS_ONE, false));

		List<StockPageChoice> held = tested.all();

		assertThat(held)
				.containsExactly(new StockPageChoice(KURZSCHWERT_PLUS_ONE, false), new StockPageChoice(EISENBARREN, true), new StockPageChoice(ZWIRN_WITH_NO_QUALITY, true));
	}

	@Test
	void takesTheFirstChoiceForOneItemFromSeveralThreadsAtOnceWithoutAFailureAndKeepsOneRow() throws Exception {
		List<Throwable> failures = chooseFromSeveralThreadsAtOnce(EISENBARREN, 8);

		List<String> rows = databaseFile.committedTexts("stock_page_choice", "id");

		assertThat(failures).isEmpty();
		assertThat(rows).hasSize(1);
	}

	@Test
	void keepsTheChoicesThroughAReopeningOfTheDatabase() {
		StockPageChoice eisenbarren = new StockPageChoice(EISENBARREN, false);
		StockPageChoice kurzschwert = new StockPageChoice(KURZSCHWERT_PLUS_ONE, true);
		tested.choose(eisenbarren);
		tested.choose(kurzschwert);
		database.close();
		database = openTheDatabase();
		StockPageChoiceDatabaseRepository reopened = new StockPageChoiceDatabaseRepository(database);

		List<StockPageChoice> held = reopened.all();

		assertThat(held).containsExactlyInAnyOrder(eisenbarren, kurzschwert);
	}

	@Test
	void storesTheNameOfAnItemVerbatimWhateverCharactersItHolds() {
		StockPageChoice odd = new StockPageChoice(new StockItem("Kristall'-\"Schwert\u0000 (Plan)", Optional.empty(), Optional.empty()), true);
		tested.choose(odd);

		List<StockPageChoice> held = tested.all();

		assertThat(held).containsExactly(odd);
	}

	@Test
	void keepsAChoiceWhereTheThresholdOfItsItemIsSetChangedAndRemoved() {
		RestockThresholdDatabaseRepository thresholds = new RestockThresholdDatabaseRepository(database);
		tested.choose(new StockPageChoice(EISENBARREN, false));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));
		thresholds.set(new RestockThreshold(EISENBARREN, 700));
		tested.choose(new StockPageChoice(EISENBARREN, true));
		thresholds.set(new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3));
		thresholds.remove(KURZSCHWERT_PLUS_ONE);
		tested.choose(new StockPageChoice(KURZSCHWERT_PLUS_ONE, false));
		thresholds.remove(EISENBARREN);

		List<StockPageChoice> choices = tested.all();
		List<String> storedThresholds = databaseFile.committedTexts("restock_threshold", THRESHOLD_ROW);

		assertThat(choices).containsExactlyInAnyOrder(new StockPageChoice(EISENBARREN, true), new StockPageChoice(KURZSCHWERT_PLUS_ONE, false));
		assertThat(storedThresholds).isEmpty();
	}

	@Test
	void leavesTheThresholdOfAnItemWhereItsChoiceIsMadeAndChanged() {
		RestockThresholdDatabaseRepository thresholds = new RestockThresholdDatabaseRepository(database);
		thresholds.set(new RestockThreshold(EISENBARREN, 600));
		tested.choose(new StockPageChoice(EISENBARREN, false));
		tested.choose(new StockPageChoice(EISENBARREN, true));

		List<StockPageChoice> choices = tested.all();
		List<String> storedThresholds = databaseFile.committedTexts("restock_threshold", THRESHOLD_ROW);

		assertThat(choices).containsExactly(new StockPageChoice(EISENBARREN, true));
		assertThat(storedThresholds).containsExactly("Eisenbarren|-1||600");
	}

	private List<Throwable> chooseFromSeveralThreadsAtOnce(StockItem item, int threads) throws Exception {
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch go = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			List<Future<?>> calls = IntStream.range(0, threads).mapToObj(number -> pool.submit(() -> {
				ready.countDown();
				go.await();
				tested.choose(new StockPageChoice(item, number % 2 == 0));
				return null;
			})).collect(Collectors.toList());
			ready.await();
			go.countDown();
			List<Throwable> failures = new ArrayList<>();
			for (Future<?> call : calls) {
				try {
					call.get();
				} catch (ExecutionException e) {
					failures.add(e.getCause());
				}
			}
			return failures;
		} finally {
			go.countDown();
			pool.shutdownNow();
		}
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
