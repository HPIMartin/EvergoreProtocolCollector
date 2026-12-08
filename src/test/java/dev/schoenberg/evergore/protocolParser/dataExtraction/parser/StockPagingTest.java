package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StockPagingTest {
	@Test
	void readsTheTotalFromThePagingLine() {
		String page = "Lagerstand 240174.909 kg (max. 640000 kg)\n\n<< 1 bis 20 >>   (Gesamt: 460)\n2 Kurzschwert (100) +1";

		OptionalInt total = StockPaging.totalOn(page);

		assertThat(total).hasValue(460);
	}

	@Test
	void readsTheTotalOfAnEmptySelection() {
		String page = "<< 1 bis 20 >>   (Gesamt: 0)\n\nHilfe & Informationen";

		OptionalInt total = StockPaging.totalOn(page);

		assertThat(total).hasValue(0);
	}

	@Test
	void findsNoTotalOnAPageWithoutAPagingLine() {
		String page = "Kyllburg\n1098 Gold\nHilfe & Informationen";

		OptionalInt total = StockPaging.totalOn(page);

		assertThat(total).isEmpty();
	}
}
