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

class ManageRestockThresholdsTest {
	private static final StockItem EISENBARREN = item("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KRISTALL = item("Kristall", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = item("Kurzschwert", Optional.of(100), Optional.of("+1"));
	private static final StockItem KURZSCHWERT_80 = item("Kurzschwert", Optional.of(80), Optional.empty());
	private static final StockItem UNOBTAINIUM = item("Unobtainium", Optional.empty(), Optional.empty());

	private final InMemoryRestockThresholds thresholds = new InMemoryRestockThresholds();
	private final NewestStockReading readings = new NewestStockReading();
	private final ManageRestockThresholds tested = new ManageRestockThresholds(readings, thresholds);

	@Test
	void offersNoItemBeforeAnyReadingWasKeptAndAnyThresholdWasSet() {
		List<OfferedItem> offered = tested.offer();

		assertThat(offered).isEmpty();
	}

	@Test
	void offersEveryItemOfTheNewestReadingOnceWithBothStoragesTogetherAndNoThreshold() {
		readings.holds(holding(GILDENLAGER, "Kristall", 240), holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Eisenbarren", 150));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.empty()), new OfferedItem(KRISTALL, Optional.empty()));
	}

	@Test
	void offersAnItemWithItsThreshold() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Kristall", 240));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.of(600)), new OfferedItem(KRISTALL, Optional.empty()));
	}

	@Test
	void offersAnItemThatHoldsAThresholdAfterItLeftTheStockAndNoOtherItemOfAnOlderReading() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(KURZSCHWERT_80, 1));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.empty()), new OfferedItem(KURZSCHWERT_80, Optional.of(1)));
	}

	@Test
	void offersAnItemOnceThatHoldsAThresholdAndStandsInTheStock() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).hasSize(1);
	}

	@Test
	void offersAnItemInItsQualityAndVariantApartFromTheOthersOfTheSameName() {
		readings
				.holds(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty()),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(80), Optional.empty(), 1, Optional.empty()));
		thresholds.set(new RestockThreshold(KURZSCHWERT_80, 5));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(KURZSCHWERT_PLUS_ONE, Optional.empty()), new OfferedItem(KURZSCHWERT_80, Optional.of(5)));
	}

	@Test
	void takesAThresholdForAnItemTheNewestReadingHolds() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		RestockThreshold threshold = new RestockThreshold(EISENBARREN, 600);

		ThresholdOutcome outcome = tested.set(threshold);

		assertThat(outcome).isEqualTo(ThresholdOutcome.TAKEN);
		assertThat(thresholds.all()).containsExactly(threshold);
	}

	@Test
	void takesAThresholdForAnItemThatHoldsOneAfterItLeftTheStock() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(KRISTALL, 100));
		RestockThreshold changed = new RestockThreshold(KRISTALL, 200);

		ThresholdOutcome outcome = tested.set(changed);

		assertThat(outcome).isEqualTo(ThresholdOutcome.TAKEN);
		assertThat(thresholds.all()).containsExactly(changed);
	}

	@Test
	void refusesAThresholdForAnItemThePageDoesNotOfferAndKeepsTheThresholdsAsTheyWere() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		RestockThreshold kept = new RestockThreshold(EISENBARREN, 600);
		thresholds.set(kept);

		ThresholdOutcome outcome = tested.set(new RestockThreshold(UNOBTAINIUM, 100));

		assertThat(outcome).isEqualTo(ThresholdOutcome.NOT_OFFERED);
		assertThat(thresholds.all()).containsExactly(kept);
	}

	@Test
	void refusesAThresholdForAnItemOfAnotherQualityThanTheOnesThePageOffers() {
		readings.holds(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty()));

		ThresholdOutcome outcome = tested.set(new RestockThreshold(item("Kurzschwert", Optional.of(90), Optional.of("+1")), 100));

		assertThat(outcome).isEqualTo(ThresholdOutcome.NOT_OFFERED);
		assertThat(thresholds.all()).isEmpty();
	}

	@Test
	void removesTheThresholdOfAnItemThePageOffers() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		ThresholdOutcome outcome = tested.remove(EISENBARREN);

		assertThat(outcome).isEqualTo(ThresholdOutcome.TAKEN);
		assertThat(thresholds.all()).isEmpty();
	}

	@Test
	void refusesTheRemovalForAnItemThePageDoesNotOfferAndKeepsTheThresholdsAsTheyWere() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		RestockThreshold kept = new RestockThreshold(EISENBARREN, 600);
		thresholds.set(kept);

		ThresholdOutcome outcome = tested.remove(UNOBTAINIUM);

		assertThat(outcome).isEqualTo(ThresholdOutcome.NOT_OFFERED);
		assertThat(thresholds.all()).containsExactly(kept);
	}

	private static StockHolding holding(Storage storage, String item, int quantity) {
		return new StockHolding(storage, item, Optional.empty(), Optional.empty(), quantity, Optional.empty());
	}

	private static StockItem item(String name, Optional<Integer> quality, Optional<String> variant) {
		return new StockItem(name, quality, variant);
	}
}
