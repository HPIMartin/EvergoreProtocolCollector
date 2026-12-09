package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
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

	public List<StockHolding> read(Storage storage, List<String> pages) {
		StockPart part = StockPart.of(storage);
		if (pages.isEmpty()) {
			throw new StockReadFailure(part, Optional.empty());
		}
		int total = StockPaging.totalOn(pages.getFirst()).orElseThrow(() -> new StockReadFailure(part, Optional.empty()));
		Map<StockHolding, Integer> sums = new LinkedHashMap<>();
		int rows = 0;
		for (String page : pages) {
			if (StockPaging.totalOn(page).orElse(NO_TOTAL) != total) {
				throw new StockReadFailure(part, Optional.empty());
			}
			rows += addRowsOf(storage, page, sums);
		}
		if (rows != total) {
			throw new StockReadFailure(part, Optional.empty());
		}
		return sums.entrySet().stream().map(sum -> withQuantity(sum.getKey(), sum.getValue())).toList();
	}

	private int addRowsOf(Storage storage, String page, Map<StockHolding, Integer> sums) {
		StockPart part = StockPart.of(storage);
		List<String> lines = page.lines().toList();
		int totalLine = StockPaging.lineOfTotal(lines).orElseThrow(() -> new StockReadFailure(part, Optional.empty()));
		int end = lines.subList(totalLine, lines.size()).indexOf(END_OF_ROWS);
		if (end < 0) {
			throw new StockReadFailure(part, Optional.empty());
		}
		List<String> window = lines.subList(totalLine + 1, totalLine + end).stream().filter(line -> !line.isBlank()).toList();
		int rows = 0;
		int next = 0;
		while (next < window.size()) {
			String itemLine = window.get(next);
			int last = lastLineOfRow(storage, window, next).orElseThrow(() -> new StockReadFailure(part, Optional.of(itemLine)));
			add(storage, itemLine, sums);
			rows++;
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

	private void add(Storage storage, String itemLine, Map<StockHolding, Integer> sums) {
		ItemLine line = ItemLine.parseWhole(itemLine).orElseThrow(() -> unreadable(storage, itemLine));
		try {
			int quantity = Integer.parseInt(line.quantity());
			Optional<Integer> quality = line.quality().map(Integer::valueOf);
			if (quantity == 0 || line.name().isEmpty() || quality.filter(value -> value > HIGHEST_QUALITY).isPresent()) {
				throw unreadable(storage, itemLine);
			}
			sums.merge(new StockHolding(storage, line.name(), quality, line.variant(), 0), quantity, Math::addExact);
		} catch (NumberFormatException | ArithmeticException e) {
			throw unreadable(storage, itemLine);
		}
	}

	private StockReadFailure unreadable(Storage storage, String itemLine) {
		return new StockReadFailure(StockPart.of(storage), Optional.of(itemLine));
	}

	private StockHolding withQuantity(StockHolding key, int quantity) {
		return new StockHolding(key.storage(), key.item(), key.quality(), key.variant(), quantity);
	}
}
