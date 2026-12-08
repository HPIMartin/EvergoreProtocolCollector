package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class GildenkassePageReaderTest {
	private static final String RECORDED_PAGE = "/gameStock/2026-12-07/page-bank-guild.txt";
	private static final String RECORDED_FACTS = "/gameStock/stock-facts.tsv";

	private final GildenkassePageReader tested = new GildenkassePageReader();

	@Test
	void readsTheBalanceOfTheRecordedGuildBankPageAsTheFactsOfThatReadHoldIt() {
		String page = resource(RECORDED_PAGE);
		long expected = balanceOfTheFacts();

		long balance = tested.read(page);

		assertThat(balance).isEqualTo(expected);
		assertThat(balance).isEqualTo(124009471L);
	}

	@Test
	void readsTheBalanceFromItsLineAndNotFromTheCharactersLine() {
		String page = "Bankfach Gildenkasse Einstellungen\nGildenkasse 5000 Gold Gold\nCharakter 1098 Gold Gold";

		long balance = tested.read(page);

		assertThat(balance).isEqualTo(5000L);
	}

	@Test
	void readsAnEmptyGuildBank() {
		String page = "Gildenkasse 0 Gold Gold\nCharakter 1098 Gold Gold";

		long balance = tested.read(page);

		assertThat(balance).isZero();
	}

	@Test
	void failsWhenOnlyTheCharactersLineHoldsGold() {
		String page = "Gildenkasse\nBankfach Gildenkasse Einstellungen\nCharakter 1098 Gold Gold";

		Throwable thrown = catchThrowable(() -> tested.read(page));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.GILDENKASSE).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void failsWhenTheBalanceStandsOnTwoLines() {
		String page = "Gildenkasse 5000 Gold Gold\nGildenkasse 6000 Gold Gold";

		Throwable thrown = catchThrowable(() -> tested.read(page));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.GILDENKASSE).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	private static long balanceOfTheFacts() {
		return resource(RECORDED_FACTS)
				.lines()
				.map(line -> line.split("\t", -1))
				.filter(columns -> "balance".equals(columns[0]))
				.mapToLong(columns -> Long.parseLong(columns[5]))
				.sum();
	}

	private static String resource(String path) {
		try (InputStream stream = GildenkassePageReaderTest.class.getResourceAsStream(path)) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
