package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.application.RestockWarning;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RestockWarningWire(@JsonProperty("item") String item, @JsonProperty("quality") Integer quality, @JsonProperty("variant") String variant,
		@JsonProperty("quantity") int quantity, @JsonProperty("threshold") int threshold) {

	public static RestockWarningWire of(RestockWarning warning) {
		return new RestockWarningWire(warning.item().item(), warning.item().quality().orElse(null), warning.item().variant().orElse(null), warning.quantity(), warning.threshold());
	}
}
