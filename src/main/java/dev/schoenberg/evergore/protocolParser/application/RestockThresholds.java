package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;

public interface RestockThresholds {
	List<RestockThreshold> all();

	void set(RestockThreshold threshold);

	void remove(StockItem item);
}
