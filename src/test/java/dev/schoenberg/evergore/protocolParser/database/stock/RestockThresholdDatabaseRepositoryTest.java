package dev.schoenberg.evergore.protocolParser.database.stock;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.SqliteFile;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

class RestockThresholdDatabaseRepositoryTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/restockThresholdRepositoryTest.sqlite";
	private static final String THRESHOLD_ROW = "item || '|' || quality || '|' || variant || '|' || threshold";
	private static final StockItem EISENBARREN = new StockItem("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1"));
	private static final StockItem KURZSCHWERT_PLAIN = new StockItem("Kurzschwert", Optional.of(100), Optional.empty());
	private static final StockItem KURZSCHWERT_OF_80 = new StockItem("Kurzschwert", Optional.of(80), Optional.empty());
	private static final StockItem ZWIRN_OF_QUALITY_ZERO = new StockItem("Zwirn", Optional.of(0), Optional.empty());
	private static final StockItem ZWIRN_WITH_NO_QUALITY = new StockItem("Zwirn", Optional.empty(), Optional.empty());

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;
	private RestockThresholdDatabaseRepository tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = openTheDatabase();
		tested = new RestockThresholdDatabaseRepository(database);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void holdsNoThresholdBeforeOneWasSet() {
		List<RestockThreshold> held = tested.all();

		assertThat(held).isEmpty();
	}

	@Test
	void givesBackEveryThresholdItWasGivenWithItsItemQualityAndVariant() {
		RestockThreshold eisenbarren = new RestockThreshold(EISENBARREN, 551);
		RestockThreshold kurzschwert = new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3);
		tested.set(eisenbarren);
		tested.set(kurzschwert);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactlyInAnyOrder(eisenbarren, kurzschwert);
	}

	@Test
	void holdsTheThresholdsOfOneItemInItsQualitiesAndVariantsApart() {
		RestockThreshold plusOne = new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3);
		RestockThreshold plain = new RestockThreshold(KURZSCHWERT_PLAIN, 4);
		RestockThreshold of80 = new RestockThreshold(KURZSCHWERT_OF_80, 5);
		tested.set(plusOne);
		tested.set(plain);
		tested.set(of80);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactlyInAnyOrder(plusOne, plain, of80);
	}

	@Test
	void holdsAnItemOfQualityZeroApartFromTheSameItemWithNoQuality() {
		RestockThreshold ofZero = new RestockThreshold(ZWIRN_OF_QUALITY_ZERO, 5);
		RestockThreshold ofNone = new RestockThreshold(ZWIRN_WITH_NO_QUALITY, 7);
		tested.set(ofZero);
		tested.set(ofNone);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactlyInAnyOrder(ofZero, ofNone);
	}

	@Test
	void storesNoQualityAsMinusOneAndNoVariantAsNothingAsTheStockHoldingsDo() {
		tested.set(new RestockThreshold(EISENBARREN, 551));
		tested.set(new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3));

		List<String> stored = databaseFile.committedTexts("restock_threshold", THRESHOLD_ROW);

		assertThat(stored).containsExactlyInAnyOrder("Eisenbarren|-1||551", "Kurzschwert|100|+1|3");
	}

	@Test
	void changesTheThresholdOfAnItemSetBeforeAndKeepsOneRowForIt() {
		tested.set(new RestockThreshold(EISENBARREN, 600));
		RestockThreshold changed = new RestockThreshold(EISENBARREN, 700);
		tested.set(changed);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactly(changed);
		assertThat(databaseFile.committedTexts("restock_threshold", "id")).hasSize(1);
	}

	@Test
	void removesTheThresholdOfAnItemAndLeavesTheOthers() {
		RestockThreshold kept = new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3);
		tested.set(new RestockThreshold(EISENBARREN, 600));
		tested.set(kept);
		tested.remove(EISENBARREN);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactly(kept);
	}

	@Test
	void removesNothingWhereTheItemHoldsNoThreshold() {
		RestockThreshold kept = new RestockThreshold(EISENBARREN, 600);
		tested.set(kept);
		tested.remove(KURZSCHWERT_PLUS_ONE);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactly(kept);
	}

	@Test
	void keepsTheThresholdsThroughAReopeningOfTheDatabase() {
		RestockThreshold eisenbarren = new RestockThreshold(EISENBARREN, 600);
		RestockThreshold kurzschwert = new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3);
		tested.set(eisenbarren);
		tested.set(kurzschwert);
		database.close();
		database = openTheDatabase();
		RestockThresholdDatabaseRepository reopened = new RestockThresholdDatabaseRepository(database);

		List<RestockThreshold> held = reopened.all();

		assertThat(held).containsExactlyInAnyOrder(eisenbarren, kurzschwert);
	}

	@Test
	void storesTheNameOfAnItemVerbatimWhateverCharactersItHolds() {
		RestockThreshold odd = new RestockThreshold(new StockItem("Kristall'-\"Schwert\u0000 (Plan)", Optional.empty(), Optional.empty()), 9);
		tested.set(odd);

		List<RestockThreshold> held = tested.all();

		assertThat(held).containsExactly(odd);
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
