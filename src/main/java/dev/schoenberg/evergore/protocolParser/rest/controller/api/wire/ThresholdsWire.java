package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.application.OfferedItem;

public record ThresholdsWire(@JsonProperty("items") List<ThresholdItemWire> items) {

	public static ThresholdsWire of(List<OfferedItem> offered) {
		return new ThresholdsWire(offered.stream().map(ThresholdItemWire::of).toList());
	}
}
