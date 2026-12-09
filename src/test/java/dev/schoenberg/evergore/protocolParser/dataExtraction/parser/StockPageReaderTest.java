package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockPageReaderTest {
	private final StockPageReader tested = new StockPageReader();

	@Test
	void readsAGoodWithNeitherQualityNorVariant() {
		List<String> pages = List.of(page(1, townRow("1084 Zwirn")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1084));
	}

	@Test
	void readsTheQualityAndTheVariantOfAGearRow() {
		List<String> pages = List.of(page(1, townRow("2 Kurzschwert (100) +1")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2));
	}

	@Test
	void readsAGearRowWithAQualityAndNoVariant() {
		List<String> pages = List.of(page(1, townRow("1 Lilienklinge (21)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Lilienklinge", Optional.of(21), Optional.empty(), 1));
	}

	@Test
	void readsAnAmmunitionRowWithAVariantAndNoQuality() {
		List<String> pages = List.of(page(1, townRow("30 Eisenpfeil +1")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Eisenpfeil", Optional.empty(), Optional.of("+1"), 30));
	}

	@Test
	void keepsAnItemWithTheVariantApartFromTheSameItemWithout() {
		List<String> pages = List.of(page(2, townRow("1 Lilienklinge (100) +1"), townRow("3 Lilienklinge (100)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings)
				.containsExactlyInAnyOrder(holding(STADTLAGER, "Lilienklinge", Optional.of(100), Optional.of("+1"), 1),
						holding(STADTLAGER, "Lilienklinge", Optional.of(100), Optional.empty(), 3));
	}

	@Test
	void keepsABlueprintsMarkInItsName() {
		List<String> pages = List.of(page(1, townRow("2 Kristall-Schwert (Plan)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Kristall-Schwert (Plan)", Optional.empty(), Optional.empty(), 2));
	}

	@Test
	void sumsTheRowsOfOneHoldingOverOwnersAndPages() {
		List<String> pages = List.of(page(3, townRow("1 Lilienklinge (21)"), townRow("1 Lilienklinge (21)")), page(3, townRow("1 Lilienklinge (21)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Lilienklinge", Optional.of(21), Optional.empty(), 3));
	}

	@Test
	void endsARowAtItsAccessLineWhetherOrNotTheAccessIsMissing() {
		List<String> pages = List.of(page(2, row("1 Zwirn", "Lagerzugriff Nilda"), row("2 Eisen", "Kein Lagerzugriff Ilvar")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings)
				.containsExactlyInAnyOrder(holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1),
						holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 2));
	}

	@Test
	void readsAGildenlagerRowThroughItsGuildTag() {
		List<String> pages = List.of(page(2, guildRow("250 Kristall"), guildRow("203 Achat")));

		List<StockHolding> holdings = tested.read(GILDENLAGER, pages);

		assertThat(holdings)
				.containsExactlyInAnyOrder(holding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250),
						holding(GILDENLAGER, "Achat", Optional.empty(), Optional.empty(), 203));
	}

	@Test
	void readsNothingOfTheCharactersOwnGoldAboveTheRows() {
		List<String> pages = List.of(page(0));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages);

		assertThat(holdings).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"abc Kristall", "99999999999 Zwirn", " Zwirn", "Zwirn"})
	void failsNamingTheRowWhoseItemLineIsNoItemLine(String itemLine) {
		List<String> pages = List.of(page(1, townRow(itemLine)));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER).hasFieldOrPropertyWithValue("row", Optional.of(itemLine));
	}

	@ParameterizedTest
	@ValueSource(strings = {"5 Kristall (abc)", "3 Ring +2", "2 Kurzschwert +1 (100)", "1 Kurzschwert (100) +1 kaputt", "3 Heiltrank (klein)"})
	void failsNamingTheRowWhoseItemLineHoldsTextTheReaderDoesNotRead(String itemLine) {
		List<String> pages = List.of(page(1, townRow(itemLine)));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER).hasFieldOrPropertyWithValue("row", Optional.of(itemLine));
	}

	@ParameterizedTest(name = "the row \"{0}\" is named, as a row the game never shows")
	@ValueSource(strings = {"0 Zwirn", "5  (3)", "3 X ()", "3 X (150)"})
	void failsNamingTheRowOfAnItemLineTheGameNeverShows(String itemLine) {
		List<String> pages = List.of(page(1, townRow(itemLine)));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER).hasFieldOrPropertyWithValue("row", Optional.of(itemLine));
	}

	@Test
	void failsNamingTheRowWhenThePageEndsBeforeItsAccessLine() {
		List<String> pages = List.of(page(1, "1 Zwirn\nHandwerksmaterial (Verarbeitung ab Stufe 0)"));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown)
				.isInstanceOf(StockReadFailure.class)
				.hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER)
				.hasFieldOrPropertyWithValue("row", Optional.of("1 Zwirn"));
	}

	@Test
	void failsNamingTheRowOfAGildenlagerRowWithoutItsGuildTag() {
		List<String> pages = List.of(page(1, townRow("250 Kristall")));

		Throwable thrown = catchThrowable(() -> tested.read(GILDENLAGER, pages));

		assertThat(thrown)
				.isInstanceOf(StockReadFailure.class)
				.hasFieldOrPropertyWithValue("part", StockPart.GILDENLAGER)
				.hasFieldOrPropertyWithValue("row", Optional.of("250 Kristall"));
	}

	@Test
	void failsNamingTheStorageWhenAPageNamesNoTotal() {
		List<String> pages = List.of("Kyllburg\n1098 Gold\n" + townRow("1 Zwirn") + "\n\nHilfe & Informationen\nImpressum");

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void failsNamingTheStorageWhenAPageNamesNoEndOfItsRows() {
		List<String> pages = List.of("Kyllburg\n<< 1 bis 20 >>   (Gesamt: 1)\n" + townRow("1 Zwirn") + "\nImpressum");

		Throwable thrown = catchThrowable(() -> tested.read(GILDENLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.GILDENLAGER).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void failsNamingTheStorageWhenTheRowsDoNotAddUpToTheTotal() {
		List<String> pages = List.of(page(2, townRow("1 Zwirn")));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void failsNamingTheStorageWhenALaterPageNamesAnotherTotalThanTheFirst() {
		List<String> pages = List.of(page(2, townRow("1 Zwirn")), page(3, townRow("1 Eisen")));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void failsNamingTheRowWhoseQuantityAddsUpPastTheIntRange() {
		List<String> pages = List.of(page(2, townRow("2000000000 Zwirn"), townRow("2000000000 Zwirn")));

		Throwable thrown = catchThrowable(() -> tested.read(STADTLAGER, pages));

		assertThat(thrown)
				.isInstanceOf(StockReadFailure.class)
				.hasFieldOrPropertyWithValue("part", StockPart.STADTLAGER)
				.hasFieldOrPropertyWithValue("row", Optional.of("2000000000 Zwirn"));
	}

	@Test
	void failsNamingTheStorageWhenNoPageWasRead() {
		List<String> pages = List.of();

		Throwable thrown = catchThrowable(() -> tested.read(GILDENLAGER, pages));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.GILDENLAGER).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	private static StockHolding holding(Storage storage, String item, Optional<Integer> quality, Optional<String> variant, int quantity) {
		return new StockHolding(storage, item, quality, variant, quantity);
	}

	private static String page(int total, String... rows) {
		return "Kyllburg\n1098 Gold\nLager - Waren entnehmen\n\nLagerstand 240174.909 kg (max. 640000 kg)\n\n<< 1 bis 20 >>   (Gesamt: " + total + ")\n" + String.join("\n", rows)
				+ "\n\nHilfe & Informationen\nBesitzer, Mitbesitzer und die Gildenzugehörigkeit\nImpressum";
	}

	private static String townRow(String itemLine) {
		return row(itemLine, "Lagerzugriff Nilda");
	}

	private static String guildRow(String itemLine) {
		return row(itemLine, "Kein Lagerzugriff Ilvar") + "\n[Boten]";
	}

	private static String row(String itemLine, String accessLine) {
		return itemLine + "\nEdelstein (Verarbeitung ab Stufe 0)\n25.000 kg 500 Gold / Stk.\n" + accessLine;
	}
}
