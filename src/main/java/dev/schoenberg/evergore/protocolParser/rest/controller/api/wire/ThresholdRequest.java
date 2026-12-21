package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

public record ThresholdRequest(@JsonProperty("item") Object item, @JsonProperty("quality") Object quality, @JsonProperty("variant") Object variant,
		@JsonProperty(value = "threshold", required = true) Object threshold) {

	public Optional<StockItem> stockItem() {
		if (!(item instanceof String name) || !isAbsentOr(quality, Integer.class) || !isAbsentOr(variant, String.class)) {
			return Optional.empty();
		}
		return Optional.of(new StockItem(name, Optional.ofNullable((Integer) quality), Optional.ofNullable((String) variant)));
	}

	public boolean removes() {
		return threshold == null;
	}

	public Optional<Integer> wholeThreshold() {
		if (!(threshold instanceof Integer whole) || !RestockThreshold.accepts(whole)) {
			return Optional.empty();
		}
		return Optional.of(whole);
	}

	private static boolean isAbsentOr(Object wireValue, Class<?> type) {
		return wireValue == null || type.isInstance(wireValue);
	}
}
