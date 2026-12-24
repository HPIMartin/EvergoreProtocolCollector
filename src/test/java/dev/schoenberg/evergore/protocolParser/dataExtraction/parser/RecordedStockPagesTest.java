package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static org.assertj.core.api.Assertions.assertThat;

class RecordedStockPagesTest {
	private static final String RECORDED = "/gameStock/";
	private static final String PAGES = RECORDED + "2026-12-07/";
	private static final String FACTS = RECORDED + "stock-facts.tsv";
	private static final String STOCK_KIND = "stock";
	private static final Map<Storage, List<Counted>> ROWS_PER_CATEGORY = Map
			.of(Storage.STADTLAGER, List
					.of(new Counted("Schwerter", 12), new Counted("Schwerter [2H]", 9), new Counted("Dolche", 8), new Counted("Äxte", 12), new Counted("Äxte [2H]", 10),
							new Counted("Keulen", 10), new Counted("Keulen [2H]", 8), new Counted("Stangenwaffen [2H]", 13), new Counted("Bögen", 2), new Counted("Armbrüste", 1),
							new Counted("Feuerstäbe", 4), new Counted("Wasserstäbe", 2), new Counted("Erdstäbe", 9), new Counted("Luftstäbe", 8),
							new Counted("Leichte Rüstung (Stoff)", 56), new Counted("Leichte Rüstung (Leder)", 77), new Counted("Schwere Rüstung (Metall)", 75),
							new Counted("Leichte Schilde", 13), new Counted("Schwere Schilde", 12), new Counted("Rohstoffe", 54), new Counted("Handwerksmaterial", 29),
							new Counted("Bauteile", 1), new Counted("Edelsteine", 9), new Counted("Baupläne", 2), new Counted("Bandagen", 8), new Counted("Munition - Bögen", 6),
							new Counted("Munition - Armbrüste", 4), new Counted("Munition - Magiestäbe", 6)),
					Storage.GILDENLAGER,
					List.of(new Counted("Edelsteine", 15), new Counted("Baupläne", 97), new Counted("Munition - Armbrüste", 1), new Counted("Munition - Magiestäbe", 1)));

	private final StockPageReader tested = new StockPageReader();

	@ParameterizedTest
	@EnumSource(Storage.class)
	void readsTheRecordedPagesOfAStorageAsTheFactsOfThatReadHoldIt(Storage storage) {
		List<String> pages = recordedPages(storage);

		List<StockHolding> holdings = tested.read(storage, pages).holdings();

		assertThat(holdings).containsExactlyInAnyOrderElementsOf(factsOf(storage));
	}

	@ParameterizedTest(name = "the {0}''s category \"{1}\" runs from \"{2}\" to \"{3}\"")
	@CsvSource(delimiter = '|', value = {"STADTLAGER|Schwerter|Kurzschwert|Lilienklinge", "STADTLAGER|Schwerter [2H]|Bastardschwert [2H]|Engelsklinge [2H]",
			"STADTLAGER|Äxte|Axt|Franziska", "STADTLAGER|Stangenwaffen [2H]|Speer [2H]|Kriegspike [2H]", "STADTLAGER|Leichte Rüstung (Stoff)|Leinen-Schuhe|Äther-Stiefel",
			"STADTLAGER|Leichte Rüstung (Leder)|Weichleder-Haube|Drachenleder-Stiefel", "STADTLAGER|Schwere Rüstung (Metall)|Kupfer-Kettenhaube|Mithril-Plattenstiefel",
			"STADTLAGER|Leichte Schilde|Lederschild|Nebelschild", "STADTLAGER|Schwere Schilde|Eckschild|Monarchenschild", "STADTLAGER|Rohstoffe|Kupfererz|Sternenstaub",
			"STADTLAGER|Handwerksmaterial|Schmiedeöl|Drachinschneiden", "STADTLAGER|Bauteile|Eiben-Dachkonstrukt|Eiben-Dachkonstrukt", "STADTLAGER|Edelsteine|Kristall|Onyx",
			"STADTLAGER|Baupläne|Smaragd-Prunkaxt (Plan)|Jade-Feuerstab (Plan)", "STADTLAGER|Bandagen|Improvisierte Leinenbinde|Magische Ätherbinde",
			"STADTLAGER|Munition - Bögen|Mystischer Pfeil|Panzerbrecher", "STADTLAGER|Munition - Armbrüste|Mystischer Bolzen|Steinbrecher",
			"STADTLAGER|Munition - Magiestäbe|Mystische Essenz|Sternenessenz", "GILDENLAGER|Munition - Armbrüste|Mystischer Bolzen|Mystischer Bolzen",
			"GILDENLAGER|Munition - Magiestäbe|Mystische Essenz|Mystische Essenz"})
	void readsTheCategoryOfTheRecordedPagesFromTheFirstItemToTheLastOfIt(Storage storage, String category, String first, String last) {
		List<String> pages = recordedPages(storage);

		List<StockHolding> holdings = tested.read(storage, pages).holdings();

		List<String> items = holdings.stream().filter(holding -> holding.category().equals(Optional.of(category))).map(StockHolding::item).toList();
		assertThat(items).isNotEmpty();
		assertThat(items.getFirst()).isEqualTo(first);
		assertThat(items.getLast()).isEqualTo(last);
	}

	private static List<String> recordedPages(Storage storage) {
		String name = storage == Storage.STADTLAGER ? "town" : "guild";
		int count = storage == Storage.STADTLAGER ? 23 : 6;
		return IntStream.rangeClosed(1, count).mapToObj(position -> resource(PAGES + "page-stock-out-" + name + "-selection-0-pos-" + position + ".txt")).toList();
	}

	private static List<StockHolding> factsOf(Storage storage) {
		List<String> categoryOfEachRow = categoryOfEachRow(storage);
		Map<StockHolding, Integer> summed = new LinkedHashMap<>();
		int row = 0;
		for (String line : resource(FACTS).split("\n")) {
			String[] columns = line.split("\t", -1);
			if (STOCK_KIND.equals(columns[0]) && storage.name().equalsIgnoreCase(columns[1])) {
				StockHolding key = new StockHolding(storage, columns[2], optional(columns[3]).map(Integer::valueOf), optional(columns[4]), 0,
						Optional.of(categoryOfEachRow.get(row)));
				summed.merge(key, Integer.parseInt(columns[5]), Integer::sum);
				row++;
			}
		}
		List<StockHolding> holdings = new ArrayList<>();
		summed.forEach((key, quantity) -> holdings.add(new StockHolding(key.storage(), key.item(), key.quality(), key.variant(), quantity, key.category())));
		return holdings;
	}

	private static List<String> categoryOfEachRow(Storage storage) {
		List<String> categories = new ArrayList<>();
		ROWS_PER_CATEGORY.get(storage).forEach(counted -> IntStream.range(0, counted.rows()).forEach(row -> categories.add(counted.category())));
		return categories;
	}

	private static Optional<String> optional(String column) {
		return column.isEmpty() ? Optional.empty() : Optional.of(column);
	}

	private static String resource(String path) {
		try (InputStream stream = RecordedStockPagesTest.class.getResourceAsStream(path)) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private record Counted(String category, int rows) {}
}
