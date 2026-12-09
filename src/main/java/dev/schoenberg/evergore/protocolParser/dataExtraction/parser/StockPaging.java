package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

public final class StockPaging {
	private static final int ROWS_A_PAGE = 20;
	private static final int MOST_ROWS_A_READ_TAKES = 10_000;
	private static final Pattern TOTAL = Pattern.compile("\\(Gesamt: (\\d{1,9})\\)\\s*$");

	private StockPaging() {}

	public static int pagesFor(int total) {
		return (total + ROWS_A_PAGE - 1) / ROWS_A_PAGE;
	}

	public static boolean isWithinReadBound(int total) {
		return total <= MOST_ROWS_A_READ_TAKES;
	}

	public static OptionalInt totalOn(String page) {
		return page.lines().map(TOTAL::matcher).filter(Matcher::find).mapToInt(matcher -> Integer.parseInt(matcher.group(1))).findFirst();
	}

	static OptionalInt lineOfTotal(List<String> lines) {
		return IntStream.range(0, lines.size()).filter(index -> TOTAL.matcher(lines.get(index)).find()).findFirst();
	}
}
