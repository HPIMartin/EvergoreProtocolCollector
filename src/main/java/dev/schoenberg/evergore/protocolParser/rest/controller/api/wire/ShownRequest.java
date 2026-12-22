package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;

public record ShownRequest(@JsonProperty("item") Object item, @JsonProperty("quality") Object quality, @JsonProperty("variant") Object variant,
		@JsonProperty("shown") Object shown) {

	public Optional<StockPageChoice> choice() {
		Optional<StockItem> stockItem = StockItemFields.stockItemOf(item, quality, variant);
		if (stockItem.isEmpty() || !(shown instanceof Boolean whether)) {
			return Optional.empty();
		}
		return Optional.of(new StockPageChoice(stockItem.get(), whether));
	}
}
