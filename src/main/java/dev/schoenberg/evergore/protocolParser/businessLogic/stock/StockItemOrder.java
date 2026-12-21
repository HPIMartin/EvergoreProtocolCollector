package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.Comparator;

import dev.schoenberg.evergore.protocolParser.businessLogic.GermanOrder;

public final class StockItemOrder {
	private static final int NO_QUALITY = -1;
	private static final String NO_VARIANT = "";

	public static final Comparator<StockItem> GERMAN = Comparator
			.comparing(StockItem::item, GermanOrder.NAMES)
			.thenComparing(item -> item.quality().orElse(NO_QUALITY), Comparator.reverseOrder())
			.thenComparing(item -> item.variant().orElse(NO_VARIANT));

	private StockItemOrder() {}
}
