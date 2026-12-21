package dev.schoenberg.evergore.protocolParser.application;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItemOrder;

public class ManageRestockThresholds {
	private final StockReadings readings;
	private final RestockThresholds thresholds;

	public ManageRestockThresholds(StockReadings readings, RestockThresholds thresholds) {
		this.readings = readings;
		this.thresholds = thresholds;
	}

	public List<OfferedItem> offer() {
		Map<StockItem, Optional<Integer>> offered = new LinkedHashMap<>();
		readings.newest().ifPresent(reading -> reading.holdings().stream().map(StockHolding::stockItem).forEach(item -> offered.put(item, Optional.empty())));
		thresholds.all().forEach(threshold -> offered.put(threshold.item(), Optional.of(threshold.threshold())));
		return offered
				.entrySet()
				.stream()
				.map(entry -> new OfferedItem(entry.getKey(), entry.getValue()))
				.sorted(Comparator.comparing(OfferedItem::item, StockItemOrder.GERMAN))
				.toList();
	}

	public ThresholdOutcome set(RestockThreshold threshold) {
		if (!isOffered(threshold.item())) {
			return ThresholdOutcome.NOT_OFFERED;
		}
		thresholds.set(threshold);
		return ThresholdOutcome.TAKEN;
	}

	public ThresholdOutcome remove(StockItem item) {
		if (!isOffered(item)) {
			return ThresholdOutcome.NOT_OFFERED;
		}
		thresholds.remove(item);
		return ThresholdOutcome.TAKEN;
	}

	private boolean isOffered(StockItem item) {
		return offer().stream().anyMatch(offered -> offered.item().equals(item));
	}
}
