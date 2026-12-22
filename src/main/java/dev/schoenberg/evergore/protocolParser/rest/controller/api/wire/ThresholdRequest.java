package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

public record ThresholdRequest(@JsonProperty("item") Object item, @JsonProperty("quality") Object quality, @JsonProperty("variant") Object variant,
		@JsonProperty(value = "threshold", required = true) Object threshold) {

	public Optional<StockItem> stockItem() {
		return StockItemFields.stockItemOf(item, quality, variant);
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
}
