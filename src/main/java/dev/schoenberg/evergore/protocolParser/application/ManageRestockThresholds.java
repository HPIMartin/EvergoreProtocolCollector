package dev.schoenberg.evergore.protocolParser.application;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItemOrder;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageShowing;

public class ManageRestockThresholds {
	private final StockReadings readings;
	private final RestockThresholds thresholds;
	private final StockPageChoices choices;

	public ManageRestockThresholds(StockReadings readings, RestockThresholds thresholds, StockPageChoices choices) {
		this.readings = readings;
		this.thresholds = thresholds;
		this.choices = choices;
	}

	public List<OfferedItem> offer() {
		Map<StockItem, Boolean> shownOf = shownPerItemOfTheStock();
		Map<StockItem, Integer> thresholdOf = new HashMap<>();
		thresholds.all().forEach(threshold -> thresholdOf.put(threshold.item(), threshold.threshold()));
		Set<StockItem> offered = new LinkedHashSet<>(shownOf.keySet());
		offered.addAll(thresholdOf.keySet());
		return offered
				.stream()
				.map(item -> new OfferedItem(item, Optional.ofNullable(thresholdOf.get(item)), Optional.ofNullable(shownOf.get(item))))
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

	public ChoiceOutcome choose(StockPageChoice choice) {
		if (!isInTheNewestStock(choice.item())) {
			return ChoiceOutcome.NOT_IN_STOCK;
		}
		choices.choose(choice);
		return ChoiceOutcome.TAKEN;
	}

	private boolean isInTheNewestStock(StockItem item) {
		return readings.newest().stream().flatMap(reading -> reading.holdings().stream()).anyMatch(holding -> holding.stockItem().equals(item));
	}

	private Map<StockItem, Boolean> shownPerItemOfTheStock() {
		StockPageShowing showing = StockPageShowing.of(choices.all());
		Map<StockItem, Boolean> shownOf = new HashMap<>();
		readings.newest().ifPresent(reading -> reading.holdings().forEach(holding -> shownOf.merge(holding.stockItem(), showing.shows(holding), Boolean::logicalOr)));
		return shownOf;
	}

	private boolean isOffered(StockItem item) {
		return offer().stream().anyMatch(offered -> offered.item().equals(item));
	}
}
