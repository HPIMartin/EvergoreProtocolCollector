package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.List;

public record StockCourse(List<StockCourseReading> readings) {
	public StockCourse {
		if (readings.isEmpty()) {
			throw new IllegalArgumentException("A course holds at least one reading");
		}
		readings = List.copyOf(readings);
	}
}
