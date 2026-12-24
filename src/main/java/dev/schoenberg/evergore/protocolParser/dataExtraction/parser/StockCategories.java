package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import dev.schoenberg.evergore.protocolParser.domain.BlueprintMark;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;

final class StockCategories {
	private static final String MENU_START = "Auswahl der Kategorie";
	private static final String AMMUNITION = "Munition";
	private static final String BLUEPRINTS = "Baupläne";
	private static final Pattern MENU_ENTRY = Pattern.compile("^(.+) \\((\\d{1,9})\\)$");
	private static final Pattern KIND_OF_GEAR = Pattern.compile("^[\\d.]+ kg, ([^,]+), Stufe");
	private static final Pattern KIND_OF_GOOD = Pattern.compile("^(.+) \\(Verarbeitung ");
	private static final Map<String, Set<String>> CATEGORIES_OF_KIND = Map
			.ofEntries(Map.entry("Bandagieren", Set.of("Bandagen")), Map.entry("Schwerter", Set.of("Schwerter", "Schwerter [2H]")), Map.entry("Dolche", Set.of("Dolche")),
					Map.entry("Äxte", Set.of("Äxte", "Äxte [2H]")), Map.entry("Keulen", Set.of("Keulen", "Keulen [2H]")), Map.entry("Stangenwaffen", Set.of("Stangenwaffen [2H]")),
					Map.entry("Bögen", Set.of("Bögen")), Map.entry("Armbrüste", Set.of("Armbrüste")), Map.entry("Feuermagie", Set.of("Feuerstäbe")),
					Map.entry("Wassermagie", Set.of("Wasserstäbe")), Map.entry("Erdmagie", Set.of("Erdstäbe")), Map.entry("Luftmagie", Set.of("Luftstäbe")),
					Map.entry("Leichte Rüstungen", Set.of("Leichte Rüstung (Stoff)", "Leichte Rüstung (Leder)", "Leichte Schilde")),
					Map.entry("Schwere Rüstungen", Set.of("Schwere Rüstung (Metall)", "Schwere Schilde")), Map.entry("Rohstoff", Set.of("Rohstoffe")),
					Map.entry("Handwerksmaterial", Set.of("Handwerksmaterial")), Map.entry("Edelstein", Set.of("Edelsteine")), Map.entry("Bauteil", Set.of("Bauteile")));

	private StockCategories() {}

	static Optional<List<String>> perRow(String page, int rows) {
		List<MenuEntry> menu = menuOf(page);
		if (menu.isEmpty() && rows > 0) {
			return Optional.empty();
		}
		List<String> counted = new ArrayList<>();
		for (MenuEntry entry : inTheOrderOfTheRows(menu)) {
			if (entry.rows() > rows - counted.size()) {
				return Optional.empty();
			}
			counted.addAll(Collections.nCopies(entry.rows(), entry.category()));
		}
		List<String> countedUnderNone = Collections.nCopies(rows - counted.size(), COUNTED_UNDER_NONE);
		return Optional.of(Stream.concat(countedUnderNone.stream(), counted.stream()).toList());
	}

	static boolean fit(String category, List<String> rowLines) {
		boolean blueprint = ItemLine.parseWhole(rowLines.getFirst()).map(ItemLine::name).filter(BlueprintMark::isMarked).isPresent();
		if (blueprint) {
			return BLUEPRINTS.equals(category);
		}
		return kindOf(rowLines.subList(1, rowLines.size())).map(CATEGORIES_OF_KIND::get).map(categories -> categories.contains(category)).orElse(true);
	}

	private static Optional<String> kindOf(List<String> lines) {
		return lines.stream().map(StockCategories::kindIn).flatMap(Optional::stream).filter(CATEGORIES_OF_KIND::containsKey).findFirst();
	}

	private static Optional<String> kindIn(String line) {
		return Stream.of(KIND_OF_GEAR, KIND_OF_GOOD).map(pattern -> pattern.matcher(line)).filter(Matcher::find).map(match -> match.group(1)).findFirst();
	}

	private static List<MenuEntry> menuOf(String page) {
		List<String> lines = page.lines().toList();
		OptionalInt start = IntStream.range(0, lines.size()).filter(index -> lines.get(index).startsWith(MENU_START)).findFirst();
		OptionalInt end = StockPaging.lineOfTotal(lines);
		if (start.isEmpty() || end.isEmpty() || start.getAsInt() >= end.getAsInt()) {
			return List.of();
		}
		return lines
				.subList(start.getAsInt() + 1, end.getAsInt())
				.stream()
				.map(MENU_ENTRY::matcher)
				.filter(Matcher::matches)
				.map(entry -> new MenuEntry(entry.group(1), Integer.parseInt(entry.group(2))))
				.toList();
	}

	private static List<MenuEntry> inTheOrderOfTheRows(List<MenuEntry> menu) {
		return Stream.concat(menu.stream().filter(entry -> !isAmmunition(entry)), menu.stream().filter(StockCategories::isAmmunition)).toList();
	}

	private static boolean isAmmunition(MenuEntry entry) {
		return entry.category().startsWith(AMMUNITION);
	}

	private record MenuEntry(String category, int rows) {}
}
