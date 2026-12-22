package dev.schoenberg.evergore.protocolParser.application;

import java.util.ArrayList;
import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;

public class InMemoryStockPageChoices implements StockPageChoices {
	private final List<StockPageChoice> held = new ArrayList<>();

	@Override
	public List<StockPageChoice> all() {
		return List.copyOf(held);
	}

	public void forgetEveryChoice() {
		held.clear();
	}

	@Override
	public void choose(StockPageChoice choice) {
		held.removeIf(chosen -> chosen.item().equals(choice.item()));
		held.add(choice);
	}
}
