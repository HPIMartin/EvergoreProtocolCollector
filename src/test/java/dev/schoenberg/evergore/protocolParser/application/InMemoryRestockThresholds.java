package dev.schoenberg.evergore.protocolParser.application;

import java.util.ArrayList;
import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

public class InMemoryRestockThresholds implements RestockThresholds {
	private final List<RestockThreshold> held = new ArrayList<>();

	@Override
	public List<RestockThreshold> all() {
		return List.copyOf(held);
	}

	@Override
	public void set(RestockThreshold threshold) {
		remove(threshold.item());
		held.add(threshold);
	}

	@Override
	public void remove(StockItem item) {
		held.removeIf(threshold -> threshold.item().equals(item));
	}
}
