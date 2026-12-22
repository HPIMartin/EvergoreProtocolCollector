package dev.schoenberg.evergore.protocolParser.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static dev.schoenberg.evergore.protocolParser.domain.ExactGolds.gold;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ExactGoldTest {
	@ParameterizedTest(name = "{0} is shown as {1}")
	@CsvSource({"0.5, 1", "0.499, 0", "0, 0", "-0.499, 0", "-0.5, -1", "2.5, 3", "-2.5, -3", "1234.501, 1235"})
	void roundsToTheNearerWholeGoldAndAHalfAwayFromZero(String exact, long shown) {
		ExactGold tested = gold(exact);

		long wholeGold = tested.inWholeGold();

		assertThat(wholeGold).isEqualTo(shown);
	}

	@Test
	void countsAWholeGoldAsAThousandThousandths() {
		ExactGold tested = ExactGold.ofWholeGold(-7);

		assertThat(tested).isEqualTo(gold("-7"));
	}

	@Test
	void addsWithoutLosingAThousandth() {
		ExactGold sum = gold("0.1").plus(gold("0.7"));

		assertThat(sum).isEqualTo(gold("0.8"));
	}

	@Test
	void subtractsWithoutLosingAThousandth() {
		ExactGold rest = gold("0.7").minus(gold("0.2"));

		assertThat(rest).isEqualTo(gold("0.5"));
	}

	@Test
	void multipliesByAQuantity() {
		ExactGold worth = gold("4.2").times(3);

		assertThat(worth).isEqualTo(gold("12.6"));
	}

	@Test
	void takesAPercentageOfItself() {
		ExactGold worth = gold("4.2").percent(5);

		assertThat(worth).isEqualTo(gold("0.21"));
	}

	@Test
	void refusesAPercentageThatEndsBetweenTwoThousandths() {
		Throwable refusal = catchThrowable(() -> gold("0.001").percent(50));

		assertThat(refusal).isInstanceOf(ArithmeticException.class).hasMessage("50 % of 1 thousandths of a gold is no whole number of thousandths");
	}

	@ParameterizedTest(name = "{0} exceeds {1} by {2}")
	@CsvSource({"4, 2.4, 1.6", "2.4, 4, 0", "4, 4, 0"})
	void exceedsASmallerAmountByTheDifferenceAndALargerOneByNothing(String amount, String other, String excess) {
		ExactGold tested = gold(amount);

		ExactGold above = tested.excessOver(gold(other));

		assertThat(above).isEqualTo(gold(excess));
	}

	@Test
	void refusesAnAmountTooLargeToCountInsteadOfWrappingAround() {
		ExactGold largest = new ExactGold(Long.MAX_VALUE);

		Throwable wholeGold = catchThrowable(() -> ExactGold.ofWholeGold(Long.MAX_VALUE));
		Throwable sum = catchThrowable(() -> largest.plus(gold("0.001")));
		Throwable rest = catchThrowable(() -> gold("-0.002").minus(largest));
		Throwable product = catchThrowable(() -> largest.times(2));
		Throwable percentage = catchThrowable(() -> largest.percent(100));
		Throwable shown = catchThrowable(largest::inWholeGold);

		assertThat(new Throwable[]{wholeGold, sum, rest, product, percentage, shown}).allSatisfy(refusal -> assertThat(refusal).isInstanceOf(ArithmeticException.class));
	}
}
