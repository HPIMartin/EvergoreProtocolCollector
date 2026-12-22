package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.application.OfferedItem;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ThresholdItemWire(@JsonProperty("item") String item, @JsonProperty("quality") Integer quality, @JsonProperty("variant") String variant,
		@JsonProperty("threshold") @JsonInclude(JsonInclude.Include.ALWAYS) Integer threshold, @JsonProperty("shown") @JsonInclude(JsonInclude.Include.ALWAYS) Boolean shown) {

	public static ThresholdItemWire of(OfferedItem offered) {
		return new ThresholdItemWire(offered.item().item(), offered.item().quality().orElse(null), offered.item().variant().orElse(null), offered.threshold().orElse(null),
				offered.shown().orElse(null));
	}
}
