package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StockPageShowing {
	private static final String SHOWN_BY_DEFAULT = "Handwerksmaterial";

	private final Map<StockItem, Boolean> chosen;

	private StockPageShowing(Map<StockItem, Boolean> chosen) {
		this.chosen = chosen;
	}

	public static StockPageShowing of(List<StockPageChoice> choices) {
		Map<StockItem, Boolean> chosen = new HashMap<>();
		choices.forEach(choice -> chosen.put(choice.item(), choice.shown()));
		return new StockPageShowing(chosen);
	}

	public boolean shows(StockHolding holding) {
		Boolean choice = chosen.get(holding.stockItem());
		if (choice != null) {
			return choice;
		}
		return holding.category().map(SHOWN_BY_DEFAULT::equals).orElse(true);
	}
}
