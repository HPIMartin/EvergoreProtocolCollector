package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourseReading;

public record StockCourseReadingWire(@JsonProperty("readAt") Instant readAt, @JsonProperty("stadtlager") int stadtlager, @JsonProperty("gildenlager") int gildenlager) {

	public static StockCourseReadingWire of(StockCourseReading reading) {
		return new StockCourseReadingWire(reading.readAt(), reading.stadtlager(), reading.gildenlager());
	}
}
