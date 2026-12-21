package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StockItemOrderTest {
	private static final StockItem AETHERKRISTALL = item("Ätherkristall", Optional.empty(), Optional.empty());
	private static final StockItem EISENBARREN = item("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_100 = item("Kurzschwert", Optional.of(100), Optional.empty());
	private static final StockItem KURZSCHWERT_100_PLUS_ONE = item("Kurzschwert", Optional.of(100), Optional.of("+1"));
	private static final StockItem KURZSCHWERT_80 = item("Kurzschwert", Optional.of(80), Optional.empty());
	private static final StockItem KURZSCHWERT_WITH_NO_QUALITY = item("Kurzschwert", Optional.empty(), Optional.empty());
	private static final StockItem ZUNDER = item("Zunder", Optional.empty(), Optional.empty());

	@Test
	void ordersNamesInGermanAlphabeticalOrderWithAnUmlautAsItsPlainLetter() {
		List<StockItem> given = List.of(ZUNDER, EISENBARREN, AETHERKRISTALL);

		List<StockItem> ordered = given.stream().sorted(StockItemOrder.GERMAN).toList();

		assertThat(ordered).containsExactly(AETHERKRISTALL, EISENBARREN, ZUNDER);
	}

	@Test
	void ordersTheQualitiesOfOneItemFromTheHighestDownAndItsPlainVariantBeforePlusOne() {
		List<StockItem> given = List.of(KURZSCHWERT_80, KURZSCHWERT_100_PLUS_ONE, KURZSCHWERT_100);

		List<StockItem> ordered = given.stream().sorted(StockItemOrder.GERMAN).toList();

		assertThat(ordered).containsExactly(KURZSCHWERT_100, KURZSCHWERT_100_PLUS_ONE, KURZSCHWERT_80);
	}

	@Test
	void ordersAnItemWithNoQualityAfterTheQualitiesOfTheSameItem() {
		List<StockItem> given = List.of(KURZSCHWERT_WITH_NO_QUALITY, KURZSCHWERT_80, KURZSCHWERT_100);

		List<StockItem> ordered = given.stream().sorted(StockItemOrder.GERMAN).toList();

		assertThat(ordered).containsExactly(KURZSCHWERT_100, KURZSCHWERT_80, KURZSCHWERT_WITH_NO_QUALITY);
	}

	private static StockItem item(String name, Optional<Integer> quality, Optional<String> variant) {
		return new StockItem(name, quality, variant);
	}
}
