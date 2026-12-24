package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.Optional;

public record StockHolding(Storage storage, String item, Optional<Integer> quality, Optional<String> variant, int quantity, Optional<String> category) {
	public static final String COUNTED_UNDER_NONE = "";

	public StockItem stockItem() {
		return new StockItem(item, quality, variant);
	}

	public Optional<String> heading() {
		return category.filter(name -> !COUNTED_UNDER_NONE.equals(name));
	}
}
