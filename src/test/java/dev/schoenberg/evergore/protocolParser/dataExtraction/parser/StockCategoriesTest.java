package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;
import static org.assertj.core.api.Assertions.assertThat;

class StockCategoriesTest {
	@Test
	void givesEachRowTheCategoryItsPositionFallsUnderInTheOrderOfTheMenu() {
		String page = page("Schwerter (2)", "Dolche (1)", "Rohstoffe (3)");

		Optional<List<String>> categories = StockCategories.perRow(page, 6);

		assertThat(categories).contains(List.of("Schwerter", "Schwerter", "Dolche", "Rohstoffe", "Rohstoffe", "Rohstoffe"));
	}

	@Test
	void putsTheCategoriesOfAmmunitionAfterTheOthersWhereverTheMenuNamesThem() {
		String page = page("Luftstäbe (1)", "Munition - Bögen (2)", "Munition - Armbrüste (1)", "Leichte Rüstung (Stoff) (1)", "Bandagen (1)");

		Optional<List<String>> categories = StockCategories.perRow(page, 6);

		assertThat(categories).contains(List.of("Luftstäbe", "Leichte Rüstung (Stoff)", "Bandagen", "Munition - Bögen", "Munition - Bögen", "Munition - Armbrüste"));
	}

	@Test
	void givesNoRowToACategoryTheMenuCountsZeroRowsFor() {
		String page = page("Schwerter (0)", "Dolche (1)");

		Optional<List<String>> categories = StockCategories.perRow(page, 1);

		assertThat(categories).contains(List.of("Dolche"));
	}

	@Test
	void readsACategoryNameThatHoldsParenthesesAndTakesOnlyTheLastNumberAsItsCount() {
		String page = page("Leichte Rüstung (Stoff) (2)");

		Optional<List<String>> categories = StockCategories.perRow(page, 2);

		assertThat(categories).contains(List.of("Leichte Rüstung (Stoff)", "Leichte Rüstung (Stoff)"));
	}

	@Test
	void givesNoCategoryWhenTheMenuCountsMoreRowsThanThePageHolds() {
		String page = page("Schwerter (2)", "Dolche (1)");

		Optional<List<String>> categories = StockCategories.perRow(page, 2);

		assertThat(categories).isEmpty();
	}

	@Test
	void givesNoCategoryWithoutBuildingTheListWhenAMenuEntryCountsMoreRowsThanTheStorageCouldHold() {
		String page = page("Schwerter (999999999)");

		Optional<List<String>> categories = StockCategories.perRow(page, 1);

		assertThat(categories).isEmpty();
	}

	@Test
	void givesNoCategoryWhenTheMenuStandsBelowThePagingLine() {
		String page = "Kyllburg\n\n<< 1 bis 20 >>   (Gesamt: 1)\nAuswahl der Kategorie (alle anzeigen)\nSchwerter (1)\n1 Zwirn\nHilfe & Informationen";

		Optional<List<String>> categories = StockCategories.perRow(page, 1);

		assertThat(categories).isEmpty();
	}

	@Test
	void countsTheFirstRowsUnderNoneWhenTheMenuCountsFewerRowsThanThePageHolds() {
		String page = page("Munition - Bögen (1)", "Schwerter (1)");

		Optional<List<String>> categories = StockCategories.perRow(page, 4);

		assertThat(categories).contains(List.of(COUNTED_UNDER_NONE, COUNTED_UNDER_NONE, "Schwerter", "Munition - Bögen"));
	}

	@Test
	void countsEveryRowUnderNoneWhenTheMenuCountsNoRowAtAll() {
		String page = page("Schwerter (0)", "Dolche (0)");

		Optional<List<String>> categories = StockCategories.perRow(page, 1);

		assertThat(categories).contains(List.of(COUNTED_UNDER_NONE));
	}

	@Test
	void givesNoCategoryToARowOfAPageWithoutAMenu() {
		String page = "Kyllburg\n\n<< 1 bis 20 >>   (Gesamt: 1)\n1 Zwirn";

		Optional<List<String>> categories = StockCategories.perRow(page, 1);

		assertThat(categories).isEmpty();
	}

	@Test
	void givesNoRowsToAPageWithoutAMenuThatHoldsNoRows() {
		String page = "Kyllburg\n\n<< 1 bis 20 >>   (Gesamt: 0)";

		Optional<List<String>> categories = StockCategories.perRow(page, 0);

		assertThat(categories).contains(List.of());
	}

	@ParameterizedTest(name = "a row of the kind \"{1}\" fits \"{0}\": {2}")
	@CsvSource(delimiter = '|', value = {"Schwerter|4.000 kg, Schwerter, Stufe 1 1200 Gold|true", "''|4.000 kg, Schwerter, Stufe 1 1200 Gold|false",
			"''|3.000 kg 100 Gold / Stk.|true", "Schwerter [2H]|4.000 kg, Schwerter, Stufe 1 1200 Gold|true", "Dolche|4.000 kg, Schwerter, Stufe 1 1200 Gold|false",
			"Äxte [2H]|4.000 kg, Äxte, Stufe 1 1200 Gold|true", "Keulen|4.000 kg, Äxte, Stufe 1 1200 Gold|false",
			"Stangenwaffen [2H]|4.000 kg, Stangenwaffen, Stufe 1 1200 Gold|true", "Feuerstäbe|4.000 kg, Feuermagie, Stufe 1 1200 Gold|true",
			"Wasserstäbe|4.000 kg, Feuermagie, Stufe 1 1200 Gold|false", "Leichte Schilde|2.700 kg, Leichte Rüstungen, Stufe 1 1000 Gold|true",
			"Leichte Rüstung (Leder)|2.700 kg, Leichte Rüstungen, Stufe 1 1000 Gold|true", "Schwere Schilde|2.700 kg, Schwere Rüstungen, Stufe 1 1000 Gold|true",
			"Leichte Schilde|2.700 kg, Schwere Rüstungen, Stufe 1 1000 Gold|false", "Bögen|1.000 kg, Armbrüste, Stufe 3 5500 Gold|false",
			"Armbrüste|1.000 kg, Armbrüste, Stufe 3 5500 Gold|true", "Baupläne|1.000 kg, Schmieden (Dolche), Stufe 13 11400 Gold / Stk.|true",
			"Bandagen|174.000 kg, Bandagieren, Stufe 10 65 Gold / Stk.|true", "Munition - Bögen|345.000 kg 0 Gold / Stk.|true",
			"Leichte Rüstung (Stoff)|2.700 kg, Schwere Rüstungen, Stufe 25, Hergestellt von Eskil für Merrin 21500 Gold|false",
			"Schwerter|4.000 kg, Dolche, Stufe 1 1200 Gold|false", "Dolche|4.000 kg, Dolche, Stufe 1 1200 Gold|true", "Äxte|4.000 kg, Äxte, Stufe 1 1200 Gold|true",
			"Äxte|4.000 kg, Keulen, Stufe 1 1200 Gold|false", "Keulen|4.000 kg, Keulen, Stufe 1 1200 Gold|true", "Keulen [2H]|4.000 kg, Keulen, Stufe 1 1200 Gold|true",
			"Schwerter [2H]|4.000 kg, Stangenwaffen, Stufe 1 1200 Gold|false", "Bögen|4.000 kg, Bögen, Stufe 1 1200 Gold|true",
			"Armbrüste|4.000 kg, Bögen, Stufe 1 1200 Gold|false", "Feuerstäbe|4.000 kg, Wassermagie, Stufe 1 1200 Gold|false",
			"Wasserstäbe|4.000 kg, Wassermagie, Stufe 1 1200 Gold|true", "Luftstäbe|4.000 kg, Erdmagie, Stufe 1 1200 Gold|false",
			"Erdstäbe|4.000 kg, Erdmagie, Stufe 1 1200 Gold|true", "Erdstäbe|4.000 kg, Luftmagie, Stufe 1 1200 Gold|false", "Luftstäbe|4.000 kg, Luftmagie, Stufe 1 1200 Gold|true",
			"Schwere Schilde|2.700 kg, Leichte Rüstungen, Stufe 1 1000 Gold|false", "Leichte Rüstung (Stoff)|2.700 kg, Leichte Rüstungen, Stufe 1 1000 Gold|true",
			"Schwere Rüstung (Metall)|2.700 kg, Schwere Rüstungen, Stufe 1 1000 Gold|true", "Dietriche|174.000 kg, Bandagieren, Stufe 10 65 Gold / Stk.|false"})
	void fitsARowToTheCategoryOnlyWhereTheKindItNamesIsOneOfThatCategory(String category, String valueLine, boolean expected) {
		List<String> rowLines = List.of("1 Gegenstand (100)", valueLine, "Lagerzugriff Nilda");

		boolean fits = StockCategories.fit(category, rowLines);

		assertThat(fits).isEqualTo(expected);
	}

	@ParameterizedTest(name = "a good of the kind \"{1}\" fits \"{0}\": {2}")
	@CsvSource(delimiter = '|', value = {"Rohstoffe|Rohstoff|true", "Handwerksmaterial|Rohstoff|false", "Handwerksmaterial|Handwerksmaterial|true", "Edelsteine|Edelstein|true",
			"Bauteile|Edelstein|false", "Bauteile|Bauteil|true", "Rohstoffe|Bauteil|false", "Rohstoffe|Handwerksmaterial|false"})
	void fitsAGoodToTheCategoryOnlyWhereTheKindItNamesIsOneOfThatCategory(String category, String kind, boolean expected) {
		List<String> rowLines = List.of("1 Gegenstand", kind + " (Verarbeitung ab Stufe 0)", "25.000 kg 500 Gold / Stk.", "Lagerzugriff Nilda");

		boolean fits = StockCategories.fit(category, rowLines);

		assertThat(fits).isEqualTo(expected);
	}

	@ParameterizedTest(name = "a blueprint fits \"{0}\": {1}")
	@CsvSource(delimiter = '|', value = {"Baupläne|true", "''|false", "Edelsteine|false", "Schwerter|false", "Handwerksmaterial|false"})
	void fitsABlueprintToItsCategoryOnly(String category, boolean expected) {
		List<String> rowLines = List.of("2 Smaragd-Prunkaxt (Plan)", "25.000 kg 500 Gold / Stk.", "Kein Lagerzugriff Ilvar", "[Boten]");

		boolean fits = StockCategories.fit(category, rowLines);

		assertThat(fits).isEqualTo(expected);
	}

	@Test
	void fitsARowThatNamesNoKindAtAllToAnyCategory() {
		List<String> rowLines = List.of("11500 Mystischer Pfeil", "+11% Wirkung", "345.000 kg 0 Gold / Stk.", "Lagerzugriff Garrow");

		boolean fits = StockCategories.fit("Schwerter", rowLines);

		assertThat(fits).isTrue();
	}

	private static String page(String... menuEntries) {
		return "Kyllburg\nLager - Waren entnehmen\n\nAlle Lager Stadtlager Gildenlager Lager durchsuchen\n\nAuswahl der Kategorie (alle anzeigen)\n"
				+ String.join("\n", menuEntries) + "\nLagerstand 240174.909 kg (max. 640000 kg)\n\n<< 1 bis 20 >>   (Gesamt: 6)\n1 Zwirn\nHilfe & Informationen";
	}
}
