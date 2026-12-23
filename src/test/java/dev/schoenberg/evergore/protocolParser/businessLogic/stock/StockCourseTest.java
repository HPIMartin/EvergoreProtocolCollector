package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockCourseTest {
	@Test
	void refusesACourseWithoutAReading() {
		Throwable refusal = catchThrowable(() -> new StockCourse(List.of()));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class);
	}
}
