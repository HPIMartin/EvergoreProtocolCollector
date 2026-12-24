package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

class StockPageReaderTest {
	private final StockPageReader tested = new StockPageReader();

	@Test
	void readsAGoodWithNeitherQualityNorVariant() {
		List<String> pages = List.of(page(1, townRow("1084 Zwirn")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1084));
	}

	@Test
	void readsTheQualityAndTheVariantOfAGearRow() {
		List<String> pages = List.of(page(1, townRow("2 Kurzschwert (100) +1")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2));
	}

	@Test
	void readsAGearRowWithAQualityAndNoVariant() {
		List<String> pages = List.of(page(1, townRow("1 Lilienklinge (21)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Lilienklinge", Optional.of(21), Optional.empty(), 1));
	}

	@Test
	void readsAnAmmunitionRowWithAVariantAndNoQuality() {
		List<String> pages = List.of(page(1, townRow("30 Eisenpfeil +1")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Eisenpfeil", Optional.empty(), Optional.of("+1"), 30));
	}

	@Test
	void keepsAnItemWithTheVariantApartFromTheSameItemWithout() {
		List<String> pages = List.of(page(2, townRow("1 Lilienklinge (100) +1"), townRow("3 Lilienklinge (100)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings)
				.containsExactlyInAnyOrder(holding(STADTLAGER, "Lilienklinge", Optional.of(100), Optional.of("+1"), 1),
						holding(STADTLAGER, "Lilienklinge", Optional.of(100), Optional.empty(), 3));
	}

	@Test
	void keepsABlueprintsMarkInItsName() {
		List<String> pages = List.of(pageCounting("Baupläne (1)", 1, townRow("2 Kristall-Schwert (Plan)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Kristall-Schwert (Plan)", Optional.empty(), Optional.empty(), 2, Optional.of("Baupläne")));
	}

	@Test
	void sumsTheRowsOfOneHoldingOverOwnersAndPages() {
		List<String> pages = List.of(page(3, townRow("1 Lilienklinge (21)"), townRow("1 Lilienklinge (21)")), page(3, townRow("1 Lilienklinge (21)")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).containsExactly(holding(STADTLAGER, "Lilienklinge", Optional.of(21), Optional.empty(), 3));
	}

	@Test
	void endsARowAtItsAccessLineWhetherOrNotTheAccessIsMissing() {
		List<String> pages = List.of(page(2, row("1 Zwirn", "Lagerzugriff Nilda"), row("2 Eisen", "Kein Lagerzugriff Ilvar")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings)
				.containsExactlyInAnyOrder(holding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 1),
						holding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 2));
	}

	@Test
	void readsAGildenlagerRowThroughItsGuildTag() {
		List<String> pages = List.of(page(2, guildRow("250 Kristall"), guildRow("203 Achat")));

		List<StockHolding> holdings = tested.read(GILDENLAGER, pages).holdings();

		assertThat(holdings)
				.containsExactlyInAnyOrder(holding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250),
						holding(GILDENLAGER, "Achat", Optional.empty(), Optional.empty(), 203));
	}

	@Test
	void readsTheCategoryOfEachRowFromTheMenuInTheOrderOfTheRows() {
		List<String> pages = List
				.of(pageCounting("Schwerter (1)\nDolche (2)", 3, gearRow("1 Kurzschwert (100) +1", "Schwerter"), gearRow("1 Stoßdolch (100) +1", "Dolche"),
						gearRow("1 Spitzdolch (100)", "Dolche")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings)
				.extracting(StockHolding::item, StockHolding::category)
				.containsExactly(tuple("Kurzschwert", Optional.of("Schwerter")), tuple("Stoßdolch", Optional.of("Dolche")), tuple("Spitzdolch", Optional.of("Dolche")));
	}

	@Test
	void readsACategoryThatRunsOverThePagesWhereEveryPageCarriesTheSameMenu() {
		String[] swords = IntStream.rangeClosed(1, 22).mapToObj(number -> gearRow("1 Schwert " + number + " (100)", "Schwerter")).toArray(String[]::new);
		String[] firstPageSwords = Arrays.copyOfRange(swords, 0, 20);
		String[] secondPageRows = Stream.concat(Arrays.stream(swords, 20, 22), Stream.of(gearRow("1 Stoßdolch (100)", "Dolche"))).toArray(String[]::new);
		List<String> pages = List.of(pageCounting("Schwerter (22)\nDolche (1)", 23, firstPageSwords), pageCounting("Schwerter (22)\nDolche (1)", 23, secondPageRows));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		List<Optional<String>> expected = Stream.concat(Collections.nCopies(22, Optional.of("Schwerter")).stream(), Stream.of(Optional.of("Dolche"))).toList();
		assertThat(holdings).extracting(StockHolding::category).containsExactlyElementsOf(expected);
	}

	@Test
	void readsAmmunitionLastEvenWhereTheMenuNamesItBeforeTheArmour() {
		List<String> pages = List
				.of(pageCounting("Munition - Bögen (1)\nLeichte Rüstung (Stoff) (1)", 2, gearRow("1 Leinen-Schuhe (100)", "Leichte Rüstungen"),
						ammunitionRow("7 Mystischer Pfeil")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings)
				.extracting(StockHolding::item, StockHolding::category)
				.containsExactly(tuple("Leinen-Schuhe", Optional.of("Leichte Rüstung (Stoff)")), tuple("Mystischer Pfeil", Optional.of("Munition - Bögen")));
	}

	@Test
	void readsNoRowUnderACategoryTheMenuCountsNoRowsFor() {
		List<String> pages = List.of(pageCounting("Schwerter (0)\nDolche (1)", 1, gearRow("1 Stoßdolch (100)", "Dolche")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings).extracting(StockHolding::category).containsExactly(Optional.of("Dolche"));
	}

	@Test
	void keepsTheFirstRowsTheMenuCountsUnderNoCategoryAsSuchAndEveryOtherRowUnderItsOwn() {
		List<String> pages = List
				.of(pageCounting("Schwerter (1)\nDolche (1)", 4, practiceRow("3 Übungsstück-Adamantrüstung +1"), practiceRow("1 Festtagsbanner"),
						gearRow("1 Kurzschwert (100)", "Schwerter"), gearRow("1 Stoßdolch (100)", "Dolche")));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

		assertThat(holdings)
				.extracting(StockHolding::item, StockHolding::category)
				.containsExactly(tuple("Übungsstück-Adamantrüstung", Optional.of(COUNTED_UNDER_NONE)), tuple("Festtagsbanner", Optional.of(COUNTED_UNDER_NONE)),
						tuple("Kurzschwert", Optional.of("Schwerter")), tuple("Stoßdolch", Optional.of("Dolche")));
	}

	@Test
	void keepsTheStockWithoutCategoriesWhenTheMenuCountsMoreRowsThanThePageTotal() {
		List<String> pages = List.of(pageCounting("Schwerter (2)", 1, gearRow("1 Kurzschwert (100)", "Schwerter")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Kurzschwert", Optional.of(100), 1));
	}

	@Test
	void keepsTheStockWithoutCategoriesWhenTheMenuCountsFewerRowsAndTheFirstRowNamesItsKind() {
		List<String> pages = List.of(pageCounting("Schwerter (1)", 2, gearRow("1 Kurzschwert (100)", "Schwerter"), gearRow("1 Langschwert (100)", "Schwerter")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Kurzschwert", Optional.of(100), 1), uncategorised("Langschwert", Optional.of(100), 1));
	}

	@Test
	void keepsTheStockWithoutCategoriesWhenAPageHasNoMenuAndRows() {
		List<String> pages = List.of("Kyllburg\n\n<< 1 bis 20 >>   (Gesamt: 1)\n" + practiceRow("1 Festtagsbanner") + "\n\nHilfe & Informationen\nImpressum");

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Festtagsbanner", Optional.empty(), 1));
	}

	@ParameterizedTest(name = "the row \"{1}\" counted under \"{0}\"")
	@CsvSource(delimiter = '|', value = {"Dolche|1 Kurzschwert (100) +1|4.000 kg, Schwerter, Stufe 1 1200 Gold", "Rohstoffe|1 Kristall|Edelstein (Verarbeitung ab Stufe 0)",
			"Edelsteine|1 Kristall-Schwert (Plan)|25.000 kg 500 Gold / Stk."})
	void keepsTheStockWithoutCategoriesWhenARowIsCountedUnderAnotherCategoryThanTheKindItNames(String category, String itemLine, String kindLine) {
		List<String> pages = List.of(pageCounting(category + " (1)", 1, itemLine + "\n" + kindLine + "\nLagerzugriff Nilda"));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).hasSize(1).extracting(StockHolding::category).containsOnly(Optional.empty());
	}

	@Test
	void keepsTheStockWithoutCategoriesWhenALaterPagesMenuCountsOtherwiseThanTheFirst() {
		String[] cloth = IntStream.rangeClosed(1, 20).mapToObj(number -> gearRow("1 Stoff " + number + " (100)", "Leichte Rüstungen")).toArray(String[]::new);
		List<String> pages = List
				.of(pageCounting("Leichte Rüstung (Stoff) (21)\nLeichte Rüstung (Leder) (1)", 22, cloth), pageCounting("Leichte Rüstung (Stoff) (20)\nLeichte Rüstung (Leder) (2)",
						22, gearRow("1 Leder 1 (100)", "Leichte Rüstungen"), gearRow("1 Leder 2 (100)", "Leichte Rüstungen")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).hasSize(22).extracting(StockHolding::category).containsOnly(Optional.empty());
	}

	@Test
	void keepsTheStockWithoutCategoriesAndSumsTheItemWhenItStandsUnderTwoCategories() {
		String row = gearRow("1 Haube (100)", "Leichte Rüstungen");
		List<String> pages = List.of(pageCounting("Leichte Rüstung (Stoff) (1)\nLeichte Rüstung (Leder) (1)", 2, row, row));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Haube", Optional.of(100), 2));
	}

	@Test
	void keepsTheStockWithoutCategoriesWhenABlueprintIsCountedUnderNone() {
		List<String> pages = List.of(pageCounting("Schwerter (0)", 1, practiceRow("1 Kristall-Schwert (Plan)")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Kristall-Schwert (Plan)", Optional.empty(), 1));
	}

	@Test
	void keepsTheStockWithoutCategoriesWhenOneItemStandsUnderACategoryAndUnderNone() {
		List<String> pages = List.of(pageCounting("Sprengstoffe (1)", 2, practiceRow("1 Festtagsbanner"), practiceRow("4 Festtagsbanner")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Festtagsbanner", Optional.empty(), 5));
	}

	@Test
	void keepsAPracticePieceWithoutACategoryLikeTheRestWhereTheCategoriesDoNotFit() {
		List<String> pages = List.of(pageCounting("Dolche (1)", 2, practiceRow("3 Übungsstück-Adamantrüstung"), gearRow("1 Kurzschwert (100)", "Schwerter")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isFalse();
		assertThat(stock.holdings()).containsExactly(uncategorised("Übungsstück-Adamantrüstung", Optional.empty(), 3), uncategorised("Kurzschwert", Optional.of(100), 1));
	}

	@Test
	void saysThatTheCategoriesFitWhereOnlyARowThatNamesNoKindIsCountedUnderNone() {
		List<String> pages = List.of(pageCounting("Schwerter (1)", 2, practiceRow("3 Übungsstück-Adamantrüstung"), gearRow("1 Kurzschwert (100)", "Schwerter")));

		StorageStock stock = tested.read(STADTLAGER, pages);

		assertThat(stock.categoriesFit()).isTrue();
	}

	@Test
	void readsNothingOfTheCharactersOwnGoldAboveTheRows() {
		List<String> pages = List.of(page(0));

		List<StockHolding> holdings = tested.read(STADTLAGER, pages).holdings();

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
		return new StockHolding(storage, item, quality, variant, quantity, Optional.of("Edelsteine"));
	}

	private static StockHolding uncategorised(String item, Optional<Integer> quality, int quantity) {
		return new StockHolding(STADTLAGER, item, quality, Optional.empty(), quantity, Optional.empty());
	}

	private static String page(int total, String... rows) {
		return pageCounting("Edelsteine (" + total + ")", total, rows);
	}

	private static String pageCounting(String menuEntries, int total, String... rows) {
		return "Kyllburg\n1098 Gold\nLager - Waren entnehmen\n\nAuswahl der Kategorie (alle anzeigen)\n" + menuEntries
				+ "\nLagerstand 240174.909 kg (max. 640000 kg)\n\n<< 1 bis 20 >>   (Gesamt: " + total + ")\n" + String.join("\n", rows)
				+ "\n\nHilfe & Informationen\nBesitzer, Mitbesitzer und die Gildenzugehörigkeit\nImpressum";
	}

	private static String gearRow(String itemLine, String kind) {
		return itemLine + "\n9-13 Schaden, schnell\n4.000 kg, " + kind + ", Stufe 1 1200 Gold\nLagerzugriff Nilda";
	}

	private static String practiceRow(String itemLine) {
		return itemLine + "\n\n3.000 kg 100 Gold / Stk.\nLagerzugriff Nilda";
	}

	private static String ammunitionRow(String itemLine) {
		return itemLine + "\n+11% Wirkung\n345.000 kg 0 Gold / Stk.\nLagerzugriff Nilda";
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
