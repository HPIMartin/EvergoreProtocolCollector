package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.Optional;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class RestockThresholdTest {
	private static final StockItem EISENBARREN = new StockItem("Eisenbarren", Optional.empty(), Optional.empty());

	@ParameterizedTest
	@ValueSource(ints = {1, 550, 1_000_000})
	void takesAThresholdOfAWholeNumberFromOneToAMillion(int threshold) {
		RestockThreshold tested = new RestockThreshold(EISENBARREN, threshold);

		assertThat(tested.threshold()).isEqualTo(threshold);
	}

	@ParameterizedTest
	@CsvSource({"1,true", "550,true", "1000000,true", "0,false", "-1,false", "1000001,false", "9999999999,false", "-9999999999,false"})
	void tellsWhichWholeNumbersAreAThreshold(long value, boolean expected) {
		boolean accepted = RestockThreshold.accepts(value);

		assertThat(accepted).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 1_000_001, Integer.MAX_VALUE})
	void refusesAThresholdOutsideOneToAMillion(int threshold) {
		Throwable refusal = catchThrowable(() -> new RestockThreshold(EISENBARREN, threshold));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class);
	}
}
