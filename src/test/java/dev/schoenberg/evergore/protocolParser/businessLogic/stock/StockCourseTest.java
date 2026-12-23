package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockCourseTest {
	@Test
	void refusesACourseWithoutAReading() {
		Throwable refusal = catchThrowable(() -> new StockCourse(List.of()));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest(name = "{0}: newest reading {1}, recent from {2}")
	@CsvSource(delimiter = '|', value = {"in winter time|2026-01-31T12:00:00Z|2026-01-01T12:00:00Z", "in summer time|2026-07-20T10:00:00Z|2026-06-20T10:00:00Z",
			"over the change to summer time, the wall-clock hour staying|2026-04-15T10:00:00Z|2026-03-16T11:00:00Z",
			"over the change to winter time, the wall-clock hour staying|2026-11-20T11:00:00Z|2026-10-21T10:00:00Z",
			"on a wall-clock time the change to summer time skips, the moment the clock skips|2026-04-28T00:30:00Z|2026-03-29T01:00:00Z",
			"on a wall-clock time the change to winter time doubles, its first pass|2026-11-24T01:30:00Z|2026-10-25T00:30:00Z"})
	void countsAReadingAsRecentFromThirtyCalendarDaysBeforeTheNewestOnTheBerlinClock(String when, Instant newest, Instant recentFrom) {
		StockCourse tested = new StockCourse(List.of(new StockCourseReading(newest, 1, 0)));

		Instant from = tested.recentFrom();

		assertThat(from).isEqualTo(recentFrom);
	}

	@Test
	void countsFromTheNewestReadingOfSeveral() {
		StockCourse tested = new StockCourse(List
				.of(new StockCourseReading(Instant.parse("2026-01-31T12:00:00Z"), 1, 0), new StockCourseReading(Instant.parse("2026-01-10T12:00:00Z"), 2, 0),
						new StockCourseReading(Instant.parse("2025-12-01T12:00:00Z"), 3, 0)));

		Instant from = tested.recentFrom();

		assertThat(from).isEqualTo(Instant.parse("2026-01-01T12:00:00Z"));
	}
}
