package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

public record StockPage(String text, List<List<String>> stadtlager, List<List<String>> gildenlager, List<List<String>> warnings) {
	public List<List<String>> rowsOf(Storage storage) {
		return storage == Storage.STADTLAGER ? stadtlager : gildenlager;
	}
}
