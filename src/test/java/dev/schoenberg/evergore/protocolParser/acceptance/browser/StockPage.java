package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

public record StockPage(String text, List<List<String>> stadtlager, List<List<String>> gildenlager, List<List<String>> warnings, List<String> stadtlagerHeadings,
		List<String> gildenlagerHeadings) {
	public List<List<String>> rowsWithTheirCategoryOf(Storage storage) {
		return storage == Storage.STADTLAGER ? stadtlager : gildenlager;
	}

	public List<List<String>> rowsOf(Storage storage) {
		return rowsWithTheirCategoryOf(storage).stream().map(row -> row.subList(1, row.size())).toList();
	}

	public List<String> headingsOf(Storage storage) {
		return storage == Storage.STADTLAGER ? stadtlagerHeadings : gildenlagerHeadings;
	}
}
