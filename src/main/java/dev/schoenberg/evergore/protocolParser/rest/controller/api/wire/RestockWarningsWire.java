package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.application.RestockWarning;

public record RestockWarningsWire(@JsonProperty("warnings") List<RestockWarningWire> warnings) {

	public static RestockWarningsWire of(List<RestockWarning> warnings) {
		return new RestockWarningsWire(warnings.stream().map(RestockWarningWire::of).toList());
	}
}
