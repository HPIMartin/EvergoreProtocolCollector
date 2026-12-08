package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.time.Instant;
import java.util.List;

public record StockReading(Instant readAt, long gildenkasse, List<StockHolding> holdings) {
	public StockReading {
		holdings = List.copyOf(holdings);
	}
}
