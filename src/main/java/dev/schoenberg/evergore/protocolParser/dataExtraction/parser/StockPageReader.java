package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;

public class StockPageReader {
	private static final int NO_TOTAL = -1;
	private static final int HIGHEST_QUALITY = 100;
	private static final String END_OF_ROWS = "Hilfe & Informationen";
	private static final List<String> ACCESS_LINE_STARTS = List.of("Lagerzugriff ", "Kein Lagerzugriff ");
	private static final Pattern GUILD_TAG = Pattern.compile("^\\[.*\\]$");

	public StorageStock read(Storage storage, List<String> pages) {
		StockPart part = StockPart.of(storage);
		if (pages.isEmpty()) {
			throw new StockReadFailure(part, Optional.empty());
		}
		int total = StockPaging.totalOn(pages.getFirst()).orElseThrow(() -> new StockReadFailure(part, Optional.empty()));
		List<Row> rows = new ArrayList<>();
		for (String page : pages) {
			if (StockPaging.totalOn(page).orElse(NO_TOTAL) != total) {
				throw new StockReadFailure(part, Optional.empty());
			}
			rows.addAll(rowsOf(storage, page));
		}
		if (rows.size() != total) {
			throw new StockReadFailure(part, Optional.empty());
		}
		List<String> categories = StockCategories.perRow(pages.getFirst(), total).orElseThrow(() -> new StockReadFailure(part, Optional.empty()));
		for (String page : pages.subList(1, pages.size())) {
			if (!Optional.of(categories).equals(StockCategories.perRow(page, total))) {
				throw new StockReadFailure(part, Optional.empty());
			}
		}
		Map<StockHolding, Integer> sums = new LinkedHashMap<>();
		for (int position = 0; position < rows.size(); position++) {
			add(storage, rows.get(position), categories.get(position), sums);
		}
		refuseOneItemUnderTwoCategories(storage, sums.keySet());
		return new StorageStock(sums.entrySet().stream().map(sum -> withQuantity(sum.getKey(), sum.getValue())).toList());
	}

	private void refuseOneItemUnderTwoCategories(Storage storage, Set<StockHolding> holdings) {
		Set<StockHolding> items = new HashSet<>();
		for (StockHolding holding : holdings) {
			if (!items.add(new StockHolding(holding.storage(), holding.item(), holding.quality(), holding.variant(), 0, Optional.empty()))) {
				throw new StockReadFailure(StockPart.of(storage), Optional.empty());
			}
		}
	}

	private List<Row> rowsOf(Storage storage, String page) {
		StockPart part = StockPart.of(storage);
		List<String> lines = page.lines().toList();
		int totalLine = StockPaging.lineOfTotal(lines).orElseThrow(() -> new StockReadFailure(part, Optional.empty()));
		int end = lines.subList(totalLine, lines.size()).indexOf(END_OF_ROWS);
		if (end < 0) {
			throw new StockReadFailure(part, Optional.empty());
		}
		List<String> window = lines.subList(totalLine + 1, totalLine + end).stream().filter(line -> !line.isBlank()).toList();
		List<Row> rows = new ArrayList<>();
		int next = 0;
		while (next < window.size()) {
			String itemLine = window.get(next);
			int last = lastLineOfRow(storage, window, next).orElseThrow(() -> new StockReadFailure(part, Optional.of(itemLine)));
			rows.add(rowOf(storage, window.subList(next, last + 1)));
			next = last + 1;
		}
		return rows;
	}

	private OptionalInt lastLineOfRow(Storage storage, List<String> window, int itemLine) {
		OptionalInt access = IntStream.range(itemLine + 1, window.size()).filter(index -> isAccessLine(window.get(index))).findFirst();
		if (access.isEmpty() || storage == Storage.STADTLAGER) {
			return access;
		}
		int tag = access.getAsInt() + 1;
		return tag < window.size() && GUILD_TAG.matcher(window.get(tag)).matches() ? OptionalInt.of(tag) : OptionalInt.empty();
	}

	private boolean isAccessLine(String line) {
		return ACCESS_LINE_STARTS.stream().anyMatch(line::startsWith);
	}

	private Row rowOf(Storage storage, List<String> lines) {
		String itemLine = lines.getFirst();
		ItemLine line = ItemLine.parseWhole(itemLine).orElseThrow(() -> unreadable(storage, itemLine));
		try {
			int quantity = Integer.parseInt(line.quantity());
			Optional<Integer> quality = line.quality().map(Integer::valueOf);
			if (quantity == 0 || line.name().isEmpty() || quality.filter(value -> value > HIGHEST_QUALITY).isPresent()) {
				throw unreadable(storage, itemLine);
			}
			return new Row(lines, line, quantity, quality);
		} catch (NumberFormatException e) {
			throw unreadable(storage, itemLine);
		}
	}

	private void add(Storage storage, Row row, String category, Map<StockHolding, Integer> sums) {
		if (!StockCategories.fit(category, row.lines())) {
			throw new StockReadFailure(StockPart.of(storage), Optional.empty());
		}
		try {
			sums.merge(new StockHolding(storage, row.line().name(), row.quality(), row.line().variant(), 0, Optional.of(category)), row.quantity(), Math::addExact);
		} catch (ArithmeticException e) {
			throw unreadable(storage, row.lines().getFirst());
		}
	}

	private StockReadFailure unreadable(Storage storage, String itemLine) {
		return new StockReadFailure(StockPart.of(storage), Optional.of(itemLine));
	}

	private StockHolding withQuantity(StockHolding key, int quantity) {
		return new StockHolding(key.storage(), key.item(), key.quality(), key.variant(), quantity, key.category());
	}

	private record Row(List<String> lines, ItemLine line, int quantity, Optional<Integer> quality) {}
}
