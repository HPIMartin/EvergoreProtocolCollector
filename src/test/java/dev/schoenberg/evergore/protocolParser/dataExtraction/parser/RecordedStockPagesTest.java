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
import org.junit.jupiter.params.provider.EnumSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static org.assertj.core.api.Assertions.assertThat;

class RecordedStockPagesTest {
	private static final String RECORDED = "/gameStock/";
	private static final String PAGES = RECORDED + "2026-12-07/";
	private static final String FACTS = RECORDED + "stock-facts.tsv";
	private static final String STOCK_KIND = "stock";

	private final StockPageReader tested = new StockPageReader();

	@ParameterizedTest
	@EnumSource(Storage.class)
	void readsTheRecordedPagesOfAStorageAsTheFactsOfThatReadHoldIt(Storage storage) {
		List<String> pages = recordedPages(storage);

		List<StockHolding> holdings = tested.read(storage, pages);

		assertThat(holdings).containsExactlyInAnyOrderElementsOf(factsOf(storage));
	}

	private static List<String> recordedPages(Storage storage) {
		String name = storage == Storage.STADTLAGER ? "town" : "guild";
		int count = storage == Storage.STADTLAGER ? 23 : 6;
		return IntStream.rangeClosed(1, count).mapToObj(position -> resource(PAGES + "page-stock-out-" + name + "-selection-0-pos-" + position + ".txt")).toList();
	}

	private static List<StockHolding> factsOf(Storage storage) {
		Map<StockHolding, Integer> summed = new LinkedHashMap<>();
		for (String line : resource(FACTS).split("\n")) {
			String[] columns = line.split("\t", -1);
			if (STOCK_KIND.equals(columns[0]) && storage.name().equalsIgnoreCase(columns[1])) {
				StockHolding key = new StockHolding(storage, columns[2], optional(columns[3]).map(Integer::valueOf), optional(columns[4]), 0);
				summed.merge(key, Integer.parseInt(columns[5]), Integer::sum);
			}
		}
		List<StockHolding> holdings = new ArrayList<>();
		summed.forEach((key, quantity) -> holdings.add(new StockHolding(key.storage(), key.item(), key.quality(), key.variant(), quantity)));
		return holdings;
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
}
