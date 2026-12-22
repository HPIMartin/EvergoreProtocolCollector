package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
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
	private final InMemoryStockPageChoices choices = new InMemoryStockPageChoices();
	private final ManageRestockThresholds tested = new ManageRestockThresholds(readings, thresholds, choices);

	@Test
	void offersNoItemBeforeAnyReadingWasKeptAndAnyThresholdWasSet() {
		List<OfferedItem> offered = tested.offer();

		assertThat(offered).isEmpty();
	}

	@Test
	void offersEveryItemOfTheNewestReadingOnceWithBothStoragesTogetherAndNoThreshold() {
		readings.holds(holding(GILDENLAGER, "Kristall", 240), holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Eisenbarren", 150));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(true)), new OfferedItem(KRISTALL, Optional.empty(), Optional.of(true)));
	}

	@Test
	void offersAnItemWithItsThreshold() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Kristall", 240));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.of(600), Optional.of(true)), new OfferedItem(KRISTALL, Optional.empty(), Optional.of(true)));
	}

	@Test
	void offersAnItemThatHoldsAThresholdAfterItLeftTheStockAndNoOtherItemOfAnOlderReading() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(KURZSCHWERT_80, 1));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(true)), new OfferedItem(KURZSCHWERT_80, Optional.of(1), Optional.empty()));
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

		assertThat(offered)
				.containsExactly(new OfferedItem(KURZSCHWERT_PLUS_ONE, Optional.empty(), Optional.of(true)), new OfferedItem(KURZSCHWERT_80, Optional.of(5), Optional.of(true)));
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

	@Test
	void offersAnItemNobodyChoseForAsShownWhereTheGameListsItUnderHandwerksmaterialAndAsHiddenUnderAnyOtherCategory() {
		readings.holds(categorized(STADTLAGER, "Zwirn", "Handwerksmaterial"), categorized(STADTLAGER, "Eisenbarren", "Rohstoffe"));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered)
				.containsExactly(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(false)),
						new OfferedItem(item("Zwirn", Optional.empty(), Optional.empty()), Optional.empty(), Optional.of(true)));
	}

	@Test
	void offersTheChoiceForAnItemTheNewestReadingHoldsInPlaceOfTheDefault() {
		readings.holds(categorized(STADTLAGER, "Zwirn", "Handwerksmaterial"), categorized(STADTLAGER, "Eisenbarren", "Rohstoffe"));
		choices.choose(new StockPageChoice(EISENBARREN, true));
		choices.choose(new StockPageChoice(item("Zwirn", Optional.empty(), Optional.empty()), false));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered)
				.containsExactly(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(true)),
						new OfferedItem(item("Zwirn", Optional.empty(), Optional.empty()), Optional.empty(), Optional.of(false)));
	}

	@Test
	void offersAnItemOfBothStoragesOnceAsShownWhereEitherStorageListsItUnderHandwerksmaterial() {
		readings.holds(categorized(STADTLAGER, "Eisenbarren", "Rohstoffe"), categorized(GILDENLAGER, "Eisenbarren", "Handwerksmaterial"));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(true)));
	}

	@Test
	void offersAnItemOfBothStoragesAsShownWhereOnlyTheFirstStorageListsItUnderHandwerksmaterial() {
		readings.holds(categorized(STADTLAGER, "Eisenbarren", "Handwerksmaterial"), categorized(GILDENLAGER, "Eisenbarren", "Rohstoffe"));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).containsExactly(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(true)));
	}

	@Test
	void offersNoChoiceForAnItemOfferedForItsThresholdAloneEvenWhereSomeoneChoseForIt() {
		readings.holds(categorized(STADTLAGER, "Zwirn", "Handwerksmaterial"));
		thresholds.set(new RestockThreshold(EISENBARREN, 600));
		choices.choose(new StockPageChoice(EISENBARREN, true));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered)
				.containsExactly(new OfferedItem(EISENBARREN, Optional.of(600), Optional.empty()),
						new OfferedItem(item("Zwirn", Optional.empty(), Optional.empty()), Optional.empty(), Optional.of(true)));
	}

	@Test
	void offersTheChoiceOfAnItemThatLeftTheStockAgainOnceItIsBackInTheNewestReading() {
		readings.holds(categorized(STADTLAGER, "Zwirn", "Handwerksmaterial"));
		choices.choose(new StockPageChoice(EISENBARREN, true));
		readings.holds(categorized(STADTLAGER, "Zwirn", "Handwerksmaterial"), categorized(STADTLAGER, "Eisenbarren", "Rohstoffe"));

		List<OfferedItem> offered = tested.offer();

		assertThat(offered).contains(new OfferedItem(EISENBARREN, Optional.empty(), Optional.of(true)));
	}

	@Test
	void takesAChoiceForAnItemEitherStorageOfTheNewestReadingHoldsAndKeepsIt() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400), holding(GILDENLAGER, "Kristall", 240));
		StockPageChoice ofTheStadtlager = new StockPageChoice(EISENBARREN, true);
		StockPageChoice ofTheGildenlager = new StockPageChoice(KRISTALL, false);

		ChoiceOutcome first = tested.choose(ofTheStadtlager);
		ChoiceOutcome second = tested.choose(ofTheGildenlager);
		List<StockPageChoice> kept = choices.all();

		assertThat(first).isEqualTo(ChoiceOutcome.TAKEN);
		assertThat(second).isEqualTo(ChoiceOutcome.TAKEN);
		assertThat(kept).containsExactlyInAnyOrder(ofTheStadtlager, ofTheGildenlager);
	}

	@Test
	void changesAChoiceTakenBefore() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		tested.choose(new StockPageChoice(EISENBARREN, true));
		StockPageChoice changed = new StockPageChoice(EISENBARREN, false);

		ChoiceOutcome outcome = tested.choose(changed);
		List<StockPageChoice> kept = choices.all();

		assertThat(outcome).isEqualTo(ChoiceOutcome.TAKEN);
		assertThat(kept).containsExactly(changed);
	}

	@Test
	void refusesAChoiceForAnItemNoStorageHoldsAndKeepsTheChoicesAsTheyWere() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		StockPageChoice kept = new StockPageChoice(EISENBARREN, true);
		choices.choose(kept);

		ChoiceOutcome outcome = tested.choose(new StockPageChoice(UNOBTAINIUM, true));
		List<StockPageChoice> held = choices.all();

		assertThat(outcome).isEqualTo(ChoiceOutcome.NOT_IN_STOCK);
		assertThat(held).containsExactly(kept);
	}

	@Test
	void refusesAChoiceForAnItemThatOnlyHoldsAThreshold() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		thresholds.set(new RestockThreshold(KURZSCHWERT_80, 1));

		ChoiceOutcome outcome = tested.choose(new StockPageChoice(KURZSCHWERT_80, true));
		List<StockPageChoice> held = choices.all();

		assertThat(outcome).isEqualTo(ChoiceOutcome.NOT_IN_STOCK);
		assertThat(held).isEmpty();
	}

	@Test
	void refusesAChoiceForAnotherQualityThanTheOnesTheNewestReadingHolds() {
		readings.holds(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty()));

		ChoiceOutcome outcome = tested.choose(new StockPageChoice(item("Kurzschwert", Optional.of(90), Optional.of("+1")), true));
		List<StockPageChoice> held = choices.all();

		assertThat(outcome).isEqualTo(ChoiceOutcome.NOT_IN_STOCK);
		assertThat(held).isEmpty();
	}

	@Test
	void refusesAChoiceBeforeAnyReadingWasKept() {
		ChoiceOutcome outcome = tested.choose(new StockPageChoice(EISENBARREN, true));
		List<StockPageChoice> held = choices.all();

		assertThat(outcome).isEqualTo(ChoiceOutcome.NOT_IN_STOCK);
		assertThat(held).isEmpty();
	}

	@Test
	void leavesTheThresholdOfAnItemWhereItsChoiceIsTaken() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		RestockThreshold threshold = new RestockThreshold(EISENBARREN, 600);
		thresholds.set(threshold);

		ChoiceOutcome outcome = tested.choose(new StockPageChoice(EISENBARREN, false));
		List<RestockThreshold> held = thresholds.all();

		assertThat(outcome).isEqualTo(ChoiceOutcome.TAKEN);
		assertThat(held).containsExactly(threshold);
	}

	@Test
	void leavesTheChoiceOfAnItemWhereItsThresholdIsSetChangedAndRemoved() {
		readings.holds(holding(STADTLAGER, "Eisenbarren", 400));
		StockPageChoice choice = new StockPageChoice(EISENBARREN, false);
		tested.choose(choice);

		ThresholdOutcome set = tested.set(new RestockThreshold(EISENBARREN, 600));
		ThresholdOutcome changed = tested.set(new RestockThreshold(EISENBARREN, 700));
		ThresholdOutcome removed = tested.remove(EISENBARREN);
		List<ThresholdOutcome> outcomes = List.of(set, changed, removed);
		List<StockPageChoice> held = choices.all();

		assertThat(outcomes).containsOnly(ThresholdOutcome.TAKEN);
		assertThat(held).containsExactly(choice);
	}

	private static StockHolding categorized(Storage storage, String item, String category) {
		return new StockHolding(storage, item, Optional.empty(), Optional.empty(), 1, Optional.of(category));
	}

	private static StockHolding holding(Storage storage, String item, int quantity) {
		return new StockHolding(storage, item, Optional.empty(), Optional.empty(), quantity, Optional.empty());
	}

	private static StockItem item(String name, Optional<Integer> quality, Optional<String> variant) {
		return new StockItem(name, quality, variant);
	}
}
