package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockReadingTest {
	private static final Instant READ_AT = Instant.parse("2026-01-02T04:00:00Z");
	private static final StockHolding ZWIRN = new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 5, Optional.empty());
	private static final StockHolding EISEN = new StockHolding(STADTLAGER, "Eisen", Optional.empty(), Optional.empty(), 3, Optional.empty());

	@Test
	void keepsTheHoldingsItWasGivenWhenTheListIsChangedAfterwards() {
		List<StockHolding> given = new ArrayList<>(List.of(ZWIRN));
		StockReading tested = new StockReading(READ_AT, 1L, given);

		given.add(EISEN);

		assertThat(tested.holdings()).containsExactly(ZWIRN);
	}

	@Test
	void refusesAChangeOfItsHoldings() {
		StockReading tested = new StockReading(READ_AT, 1L, new ArrayList<>(List.of(ZWIRN)));

		Throwable refusal = catchThrowable(() -> tested.holdings().add(EISEN));

		assertThat(refusal).isInstanceOf(UnsupportedOperationException.class);
	}
}
