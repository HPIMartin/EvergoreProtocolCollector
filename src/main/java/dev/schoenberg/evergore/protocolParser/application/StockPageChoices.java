package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;

public interface StockPageChoices {
	List<StockPageChoice> all();

	void choose(StockPageChoice choice);
}
