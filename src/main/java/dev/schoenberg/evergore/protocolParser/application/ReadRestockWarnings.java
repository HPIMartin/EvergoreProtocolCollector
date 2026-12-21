package dev.schoenberg.evergore.protocolParser.application;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItemOrder;

public class ReadRestockWarnings {
	private final StockReadings readings;
	private final RestockThresholds thresholds;

	public ReadRestockWarnings(StockReadings readings, RestockThresholds thresholds) {
		this.readings = readings;
		this.thresholds = thresholds;
	}

	public List<RestockWarning> ofTheNewestStock() {
		Map<StockItem, Long> quantities = new HashMap<>();
		readings.newest().ifPresent(reading -> reading.holdings().forEach(holding -> quantities.merge(holding.stockItem(), (long) holding.quantity(), Long::sum)));
		return thresholds
				.all()
				.stream()
				.filter(threshold -> quantities.getOrDefault(threshold.item(), 0L) < threshold.threshold())
				.map(threshold -> new RestockWarning(threshold.item(), Math.toIntExact(quantities.getOrDefault(threshold.item(), 0L)), threshold.threshold()))
				.sorted(Comparator.comparing(RestockWarning::item, StockItemOrder.GERMAN))
				.toList();
	}
}
