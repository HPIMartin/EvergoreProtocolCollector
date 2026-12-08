package dev.schoenberg.evergore.protocolParser.dataExtraction;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

public enum StockPart {
	STOCK,
	STADTLAGER,
	GILDENLAGER,
	GILDENKASSE;

	public static StockPart of(Storage storage) {
		return switch (storage) {
			case STADTLAGER -> STADTLAGER;
			case GILDENLAGER -> GILDENLAGER;
		};
	}
}
