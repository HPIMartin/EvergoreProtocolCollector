package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;

class ReadRestockWarningsTest {
	private static final StockItem EISENBARREN = item("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KRISTALL = item("Kristall", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = item("Kurzschwert", Optional.of(100), Optional.of("+1"));
	private static final StockItem KURZSCHWERT_80 = item("Kurzschwert", Optional.of(80), Optional.empty());

	private final InMemoryRestockThresholds thresholds = new InMemoryRestockThresholds();
	private final NewestStockReading readings = new NewestStockReading();
	private final ReadRestockWarnings tested = new ReadRestockWarnings(readings, thresholds);

	@Test
	void warnsOfNothingWhereNoThresholdIsSet() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 1));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).isEmpty();
	}

	@Test
	void warnsOfNothingBeforeAnyReadingWasKeptAndAnyThresholdWasSet() {
		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).isEmpty();
	}

	@Test
	void warnsOfAnItemWhoseQuantityInBothStoragesTogetherLiesUnderItsThreshold() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Eisenbarren", 150));
		thresholds.set(new RestockThreshold(EISENBARREN, 551));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).containsExactly(new RestockWarning(EISENBARREN, 550, 551));
	}

	@Test
	void warnsOfAnItemOneStorageAloneHolds() {
		readings.holds(holding(GILDENLAGER, "Kristall", 240));
		thresholds.set(new RestockThreshold(KRISTALL, 300));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).containsExactly(new RestockWarning(KRISTALL, 240, 300));
	}

	@Test
	void warnsOfNothingWhereTheQuantityStandsAtItsThreshold() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Eisenbarren", 150));
		thresholds.set(new RestockThreshold(EISENBARREN, 550));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).isEmpty();
	}

	@Test
	void warnsOfNothingWhereEachStorageAloneHoldsLessThanTheThresholdButBothTogetherReachIt() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Eisenbarren", 150));
		thresholds.set(new RestockThreshold(EISENBARREN, 500));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).isEmpty();
	}

	@Test
	void warnsOfNothingWhereBothStoragesTogetherHoldMoreThanAnIntButEachFitsOne() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", Integer.MAX_VALUE), holding(GILDENLAGER, "Eisenbarren", 5));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).isEmpty();
	}

	@Test
	void warnsOfAnItemNeitherStorageHoldsWithAQuantityOfZero() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(KRISTALL, 100));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).containsExactly(new RestockWarning(KRISTALL, 0, 100));
	}

	@Test
	void holdsEachQualityAndVariantOfAnItemAgainstItsOwnThreshold() {
		readings
				.holds(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty()),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(80), Optional.empty(), 1, Optional.empty()));
		thresholds.set(new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3));
		thresholds.set(new RestockThreshold(KURZSCHWERT_80, 1));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).containsExactly(new RestockWarning(KURZSCHWERT_PLUS_ONE, 2, 3));
	}

	@Test
	void listsTheWarningsInTheOrderOfThePageNamesGermanQualitiesFromTheHighestDown() {
		readings
				.holds(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(80), Optional.empty(), 1, Optional.empty()),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 1, Optional.empty()), holding(STADTLAGER, "Eisenbarren", 1));
		thresholds.set(new RestockThreshold(KURZSCHWERT_80, 5));
		thresholds.set(new RestockThreshold(KURZSCHWERT_PLUS_ONE, 5));
		thresholds.set(new RestockThreshold(EISENBARREN, 5));

		List<RestockWarning> warnings = tested.ofTheNewestStock();

		assertThat(warnings).extracting(RestockWarning::item).containsExactly(EISENBARREN, KURZSCHWERT_PLUS_ONE, KURZSCHWERT_80);
	}

	private static StockHolding holding(Storage storage, String item, int quantity) {
		return new StockHolding(storage, item, Optional.empty(), Optional.empty(), quantity, Optional.empty());
	}

	private static StockItem item(String name, Optional<Integer> quality, Optional<String> variant) {
		return new StockItem(name, quality, variant);
	}
}
