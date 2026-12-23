package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;

public record StockCourseWire(@JsonProperty("recentFrom") Instant recentFrom, @JsonProperty("readings") List<StockCourseReadingWire> readings) {

	public static StockCourseWire of(StockCourse course) {
		return new StockCourseWire(course.recentFrom(), course.readings().stream().map(StockCourseReadingWire::of).toList());
	}
}
