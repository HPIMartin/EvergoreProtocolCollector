package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ChartScaleTest {
	private static final LocalDateTime FIRST = LocalDateTime.of(2026, 1, 1, 5, 0);
	private static final LocalDateTime LAST = LocalDateTime.of(2026, 1, 31, 5, 0);

	private final ChartScale tested = new ChartScale(FIRST, LAST, 1500);

	@Test
	void placesTheLeftEdgeAtTheFirstMoment() {
		LocalDateTime moment = tested.momentAt("0%");

		assertThat(moment).isEqualTo(FIRST);
	}

	@Test
	void placesTheRightEdgeAtTheLastMoment() {
		LocalDateTime moment = tested.momentAt("100%");

		assertThat(moment).isEqualTo(LAST);
	}

	@Test
	void placesAPointByItsShareOfTheTimeBetweenTheFirstAndTheLastMoment() {
		LocalDateTime moment = tested.momentAt("50%");

		assertThat(moment).isEqualTo(LocalDateTime.of(2026, 1, 16, 5, 0));
	}

	@Test
	void readsOneMinuteInThirtyDaysFromItsUnroundedShare() {
		LocalDateTime moment = tested.momentAt("0.0023148148148148147%");

		assertThat(moment).isEqualTo(FIRST.plusMinutes(1));
	}

	@Test
	void roundsAMomentToTheMinute() {
		LocalDateTime moment = tested.momentAt("0.0040%");

		assertThat(moment).isEqualTo(FIRST.plusMinutes(2));
	}

	@Test
	void readsAShareWrittenWithAnExponent() {
		LocalDateTime moment = tested.momentAt("1.1574074074074073e-1%");

		assertThat(moment).isEqualTo(FIRST.plusMinutes(50));
	}

	@Test
	void placesTheFootAtZero() {
		int quantity = tested.quantityAt("100%");

		assertThat(quantity).isZero();
	}

	@Test
	void placesTheTopAtTheHighestQuantity() {
		int quantity = tested.quantityAt("0%");

		assertThat(quantity).isEqualTo(1500);
	}

	@Test
	void placesAQuantityByItsShareOfTheHeightFromTheFoot() {
		ChartScale scale = new ChartScale(FIRST, LAST, 2000);

		int quantity = scale.quantityAt("75%");

		assertThat(quantity).isEqualTo(500);
	}

	@Test
	void roundsAQuantityToThePiece() {
		ChartScale scale = new ChartScale(FIRST, LAST, 3);

		int quantity = scale.quantityAt("66.66666666666667%");

		assertThat(quantity).isEqualTo(1);
	}

	@Test
	void readsEveryQuantityAsZeroWhereTheHighestIsZero() {
		ChartScale scale = new ChartScale(FIRST, LAST, 0);

		int quantity = scale.quantityAt("100%");

		assertThat(quantity).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = {"0%", "50%", "99.9%"})
	void refusesAPlaceAboveTheFootWhereTheHighestIsZero(String place) {
		ChartScale scale = new ChartScale(FIRST, LAST, 0);

		Throwable refusal = catchThrowable(() -> scale.quantityAt(place));

		assertThat(refusal).isInstanceOf(IllegalStateException.class).hasMessageContaining("names no top quantity");
	}
}
