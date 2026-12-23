package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.CourseChartReading.Line;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.CourseChartReading.Mark;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.CourseChartReading.Segment;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

class CourseChartReadingTest {
	private static final Mark LEFT_HIGH = new Mark("0%", "0%");
	private static final Mark MIDDLE_LOW = new Mark("50%", "100%");
	private static final Mark RIGHT_HALF = new Mark("100%", "50%");
	private static final Mark RIGHT_FOOT = new Mark("100%", "100%");
	private static final Segment LEFT_TO_MIDDLE = new Segment("0%", "50%", "0%", "0%");
	private static final Segment FIRST_TO_SECOND = new Segment("0%", "0%", "50%", "100%");
	private static final Segment SECOND_TO_THIRD = new Segment("50%", "100%", "100%", "50%");
	private static final Segment FIRST_TO_THIRD = new Segment("0%", "0%", "100%", "50%");
	private static final Line EMPTY = new Line(List.of(), List.of());

	@Test
	void readsEveryPointAsTheMomentAndTheQuantityItsPlaceNamesAgainstTheScale() {
		Line line = new Line(List.of(LEFT_HIGH, MIDDLE_LOW, RIGHT_HALF), List.of(FIRST_TO_SECOND, SECOND_TO_THIRD));
		CourseChartReading tested = reading("1.500", line);

		List<ChartPoint> points = tested.pointsOf(Storage.STADTLAGER);

		assertThat(points)
				.extracting(ChartPoint::moment, ChartPoint::quantity)
				.containsExactly(tuple(LocalDateTime.of(2026, 1, 1, 5, 0), 1500), tuple(LocalDateTime.of(2026, 1, 16, 5, 0), 0), tuple(LocalDateTime.of(2026, 1, 31, 5, 0), 750));
	}

	@Test
	void readsEveryPointAtTheFootAsZeroWhereTheChartNamesNoTopQuantity() {
		CourseChartReading tested = reading(null, new Line(List.of(MIDDLE_LOW, RIGHT_FOOT), List.of()));

		List<ChartPoint> points = tested.pointsOf(Storage.STADTLAGER);

		assertThat(points).extracting(ChartPoint::quantity).containsExactly(0, 0);
	}

	@ParameterizedTest
	@ValueSource(strings = {"0%", "50%"})
	void refusesAPointAboveTheFootWhereTheChartNamesNoTopQuantity(String height) {
		CourseChartReading tested = reading(null, new Line(List.of(MIDDLE_LOW, new Mark("100%", height)), List.of()));

		Throwable refusal = catchThrowable(() -> tested.pointsOf(Storage.STADTLAGER));

		assertThat(refusal).isInstanceOf(IllegalStateException.class).hasMessageContaining("names no top quantity");
	}

	@Test
	void keepsTheOrderTheMarksStandInTheDrawing() {
		CourseChartReading tested = reading("1.500", new Line(List.of(RIGHT_HALF, LEFT_HIGH), List.of()));

		List<ChartPoint> points = tested.pointsOf(Storage.STADTLAGER);

		assertThat(points).extracting(ChartPoint::x).containsExactly(100.0, 0.0);
	}

	@Test
	void readsTheLineOfTheGildenlagerApartFromThatOfTheStadtlager() {
		CourseChartReading tested = new CourseChartReading("01.01.2026 05:00", "31.01.2026 05:00", "1.500", EMPTY, new Line(List.of(MIDDLE_LOW), List.of()));

		List<ChartPoint> stadtlager = tested.pointsOf(Storage.STADTLAGER);
		List<ChartPoint> gildenlager = tested.pointsOf(Storage.GILDENLAGER);

		assertThat(stadtlager).isEmpty();
		assertThat(gildenlager).hasSize(1);
	}

	@Test
	void acceptsALineWhoseSegmentsJoinEachPointToTheNextAndNothingElse() {
		Line line = new Line(List.of(LEFT_HIGH, MIDDLE_LOW, RIGHT_HALF), List.of(FIRST_TO_SECOND, SECOND_TO_THIRD));
		CourseChartReading tested = reading("1.500", line);

		boolean joined = tested.joinsEachPointToTheNext(Storage.STADTLAGER);

		assertThat(joined).isTrue();
	}

	@Test
	void refusesALineThatSkipsAPoint() {
		Line line = new Line(List.of(LEFT_HIGH, MIDDLE_LOW, RIGHT_HALF), List.of(FIRST_TO_THIRD, SECOND_TO_THIRD));
		CourseChartReading tested = reading("1.500", line);

		boolean joined = tested.joinsEachPointToTheNext(Storage.STADTLAGER);

		assertThat(joined).isFalse();
	}

	@Test
	void refusesALineWithAnExtraSegment() {
		Line line = new Line(List.of(LEFT_HIGH, MIDDLE_LOW, RIGHT_HALF), List.of(FIRST_TO_SECOND, SECOND_TO_THIRD, LEFT_TO_MIDDLE));
		CourseChartReading tested = reading("1.500", line);

		boolean joined = tested.joinsEachPointToTheNext(Storage.STADTLAGER);

		assertThat(joined).isFalse();
	}

	@Test
	void refusesALineWithASegmentTooFew() {
		Line line = new Line(List.of(LEFT_HIGH, MIDDLE_LOW, RIGHT_HALF), List.of(FIRST_TO_SECOND));
		CourseChartReading tested = reading("1.500", line);

		boolean joined = tested.joinsEachPointToTheNext(Storage.STADTLAGER);

		assertThat(joined).isFalse();
	}

	@Test
	void refusesALineWhoseSegmentsRunInTheWrongDirection() {
		Line line = new Line(List.of(LEFT_HIGH, MIDDLE_LOW), List.of(new Segment("50%", "100%", "0%", "0%")));
		CourseChartReading tested = reading("1.500", line);

		boolean joined = tested.joinsEachPointToTheNext(Storage.STADTLAGER);

		assertThat(joined).isFalse();
	}

	@Test
	void acceptsALineOfASinglePointWithoutASegment() {
		CourseChartReading tested = reading("1.500", new Line(List.of(LEFT_HIGH), List.of()));

		boolean joined = tested.joinsEachPointToTheNext(Storage.STADTLAGER);

		assertThat(joined).isTrue();
	}

	private static CourseChartReading reading(String top, Line stadtlager) {
		return new CourseChartReading("01.01.2026 05:00", "31.01.2026 05:00", top, stadtlager, EMPTY);
	}
}
