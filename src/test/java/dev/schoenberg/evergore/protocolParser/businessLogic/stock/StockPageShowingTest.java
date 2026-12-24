package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;

class StockPageShowingTest {
	private static final StockItem EISENBARREN = new StockItem("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1"));
	private static final StockItem KURZSCHWERT_PLAIN = new StockItem("Kurzschwert", Optional.of(100), Optional.empty());
	private static final StockItem KURZSCHWERT_OF_80 = new StockItem("Kurzschwert", Optional.of(80), Optional.empty());

	@Test
	void showsAHoldingThatHoldsNoCategoryWhereNobodyChose() {
		StockPageShowing tested = StockPageShowing.of(List.of());

		boolean shown = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.empty()));

		assertThat(shown).isTrue();
	}

	@Test
	void showsAHoldingOfTheCategoryHandwerksmaterialWhereNobodyChose() {
		StockPageShowing tested = StockPageShowing.of(List.of());

		boolean shown = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.of("Handwerksmaterial")));

		assertThat(shown).isTrue();
	}

	@ParameterizedTest(name = "a holding of the category {0}")
	@ValueSource(strings = {"", "Rohstoffe", "Schwerter [2H]", "Edelsteine", "Munition - Bögen", "handwerksmaterial", "Handwerksmaterial "})
	void hidesAHoldingOfAnyOtherCategoryWhereNobodyChose(String category) {
		StockPageShowing tested = StockPageShowing.of(List.of());

		boolean shown = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.of(category)));

		assertThat(shown).isFalse();
	}

	@Test
	void showsAHoldingSomeoneChoseToShowWhateverItsCategory() {
		StockPageShowing tested = StockPageShowing.of(List.of(new StockPageChoice(EISENBARREN, true)));

		boolean shown = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.of("Rohstoffe")));

		assertThat(shown).isTrue();
	}

	@Test
	void hidesAHandwerksmaterialSomeoneChoseToHide() {
		StockPageShowing tested = StockPageShowing.of(List.of(new StockPageChoice(EISENBARREN, false)));

		boolean shown = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.of("Handwerksmaterial")));

		assertThat(shown).isFalse();
	}

	@Test
	void hidesAHoldingOfNoCategorySomeoneChoseToHide() {
		StockPageShowing tested = StockPageShowing.of(List.of(new StockPageChoice(EISENBARREN, false)));

		boolean shown = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.empty()));

		assertThat(shown).isFalse();
	}

	@Test
	void holdsAChoiceForBothStorages() {
		StockPageShowing tested = StockPageShowing.of(List.of(new StockPageChoice(EISENBARREN, true)));

		boolean inTheStadtlager = tested.shows(holding(STADTLAGER, EISENBARREN, Optional.of("Rohstoffe")));
		boolean inTheGildenlager = tested.shows(holding(GILDENLAGER, EISENBARREN, Optional.of("Rohstoffe")));

		assertThat(inTheStadtlager).isTrue();
		assertThat(inTheGildenlager).isTrue();
	}

	@Test
	void holdsAChoiceForAnItemWithItsQualityAndVariantAndForNoOtherOfTheSameName() {
		StockPageShowing tested = StockPageShowing.of(List.of(new StockPageChoice(KURZSCHWERT_PLUS_ONE, true)));

		boolean chosen = tested.shows(holding(STADTLAGER, KURZSCHWERT_PLUS_ONE, Optional.of("Schwerter")));
		boolean ofTheSameQualityWithNoVariant = tested.shows(holding(STADTLAGER, KURZSCHWERT_PLAIN, Optional.of("Schwerter")));
		boolean ofAnotherQuality = tested.shows(holding(STADTLAGER, KURZSCHWERT_OF_80, Optional.of("Schwerter")));

		assertThat(chosen).isTrue();
		assertThat(ofTheSameQualityWithNoVariant).isFalse();
		assertThat(ofAnotherQuality).isFalse();
	}

	@Test
	void letsAChoiceToHideForOneItemLeaveTheDefaultForTheOthers() {
		StockPageShowing tested = StockPageShowing.of(List.of(new StockPageChoice(KURZSCHWERT_PLUS_ONE, false)));

		boolean otherHandwerksmaterial = tested.shows(holding(STADTLAGER, KURZSCHWERT_PLAIN, Optional.of("Handwerksmaterial")));

		assertThat(otherHandwerksmaterial).isTrue();
	}

	private static StockHolding holding(Storage storage, StockItem item, Optional<String> category) {
		return new StockHolding(storage, item.item(), item.quality(), item.variant(), 1, category);
	}
}
