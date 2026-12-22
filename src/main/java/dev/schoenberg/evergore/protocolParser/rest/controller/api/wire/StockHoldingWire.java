package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record StockHoldingWire(@JsonProperty("storage") String storage, @JsonProperty("item") String item, @JsonProperty("quality") Integer quality,
		@JsonProperty("variant") String variant, @JsonProperty("category") String category, @JsonProperty("quantity") int quantity) {

	public static StockHoldingWire of(StockHolding holding) {
		return new StockHoldingWire(holding.storage().name().toLowerCase(Locale.ROOT), holding.item(), holding.quality().orElse(null), holding.variant().orElse(null),
				holding.category().orElse(null), holding.quantity());
	}
}
