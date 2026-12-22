package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

final class StockItemFields {
	private StockItemFields() {}

	static Optional<StockItem> stockItemOf(Object item, Object quality, Object variant) {
		if (!(item instanceof String name) || !isAbsentOr(quality, Integer.class) || !isAbsentOr(variant, String.class)) {
			return Optional.empty();
		}
		return Optional.of(new StockItem(name, Optional.ofNullable((Integer) quality), Optional.ofNullable((String) variant)));
	}

	private static boolean isAbsentOr(Object wireValue, Class<?> type) {
		return wireValue == null || type.isInstance(wireValue);
	}
}
