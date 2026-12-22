package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.Optional;

public record StockHolding(Storage storage, String item, Optional<Integer> quality, Optional<String> variant, int quantity, Optional<String> category) {
	public StockItem stockItem() {
		return new StockItem(item, quality, variant);
	}
}
