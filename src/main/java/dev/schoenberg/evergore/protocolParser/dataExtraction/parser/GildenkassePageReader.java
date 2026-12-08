package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;

public class GildenkassePageReader {
	private static final Pattern BALANCE_LINE = Pattern.compile("^Gildenkasse (\\d{1,18}) Gold Gold$");

	public long read(String page) {
		List<Matcher> balances = page.lines().map(BALANCE_LINE::matcher).filter(Matcher::matches).toList();
		if (balances.size() != 1) {
			throw new StockReadFailure(StockPart.GILDENKASSE, Optional.empty());
		}
		return Long.parseLong(balances.getFirst().group(1));
	}
}
