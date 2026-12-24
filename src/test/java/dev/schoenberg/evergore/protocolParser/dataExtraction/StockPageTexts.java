package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;

public final class StockPageTexts {
	public static final String HANDWERKSMATERIAL = "Handwerksmaterial";
	public static final String BLUEPRINTS = "Baupläne";

	private static final int ROWS_A_PAGE = 20;
	private static final String BLUEPRINT_MARK = " (Plan)";
	private static final String AMMUNITION = "Munition";
	private static final List<String> MENU = List
			.of("Schwerter", "Schwerter [2H]", "Dolche", "Äxte", "Äxte [2H]", "Keulen", "Keulen [2H]", "Stangenwaffen [2H]", "Bögen", "Armbrüste", "Feuerstäbe", "Wasserstäbe",
					"Erdstäbe", "Luftstäbe", "Munition - Bögen", "Munition - Armbrüste", "Munition - Magiestäbe", "Leichte Rüstung (Stoff)", "Leichte Rüstung (Leder)",
					"Schwere Rüstung (Metall)", "Leichte Schilde", "Schwere Schilde", "Rohstoffe", HANDWERKSMATERIAL, "Bauteile", "Edelsteine", BLUEPRINTS, "Sprengstoffe",
					"Dietriche", "Bandagen");
	private static final String WEIGHT_AND_PRICE = "25.000 kg 500 Gold / Stk.";
	private static final Map<String, String> KIND_LINES = kindLines();

	private StockPageTexts() {}

	public record Entry(String category, String text) {}

	public static String categoryOf(String itemLine) {
		return itemLine.contains(BLUEPRINT_MARK) ? BLUEPRINTS : HANDWERKSMATERIAL;
	}

	public static Entry row(Storage storage, String itemLine, String accessLine) {
		return row(storage, itemLine, accessLine, categoryOf(itemLine));
	}

	public static Entry row(Storage storage, String itemLine, String accessLine, String category) {
		return row(storage, itemLine, KIND_LINES.getOrDefault(category, WEIGHT_AND_PRICE), accessLine, category);
	}

	public static Entry rowNamingNoKind(Storage storage, String itemLine, String accessLine, String category) {
		return row(storage, itemLine, WEIGHT_AND_PRICE, accessLine, category);
	}

	private static Entry row(Storage storage, String itemLine, String valueLines, String accessLine, String category) {
		String row = itemLine + "\n" + valueLines + "\n" + accessLine;
		return new Entry(category, storage == Storage.GILDENLAGER ? row + "\n[Boten]" : row);
	}

	public static List<String> pages(List<Entry> rows) {
		return pages(rows, rows.size());
	}

	public static List<String> pages(List<Entry> rows, int announced) {
		return pages(rows, announced, countsOf(rows));
	}

	public static List<String> pages(List<Entry> rows, int announced, Map<String, Integer> counted) {
		List<String> texts = new ArrayList<>();
		List<Entry> inTheGamesOrder = rows.stream().sorted(Comparator.comparingInt(entry -> rank(entry.category()))).toList();
		int pages = Math.max(1, (rows.size() + ROWS_A_PAGE - 1) / ROWS_A_PAGE);
		IntStream.range(0, pages).forEach(page -> texts.add(pageOf(inTheGamesOrder, page, announced, counted)));
		return texts;
	}

	public static Map<String, Integer> countsOf(List<Entry> rows) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		MENU.forEach(category -> counts.put(category, 0));
		rows.stream().filter(entry -> !COUNTED_UNDER_NONE.equals(entry.category())).forEach(entry -> counts.merge(entry.category(), 1, Integer::sum));
		return counts;
	}

	public static String bank(long gold) {
		return "Bankfach Gildenkasse Einstellungen\nGildenkasse " + gold + " Gold Gold\nCharakter 1098 Gold Gold";
	}

	private static int rank(String category) {
		int position = MENU.indexOf(category);
		return category.startsWith(AMMUNITION) ? MENU.size() + position : position;
	}

	private static String pageOf(List<Entry> rows, int page, int announced, Map<String, Integer> counted) {
		int from = page * ROWS_A_PAGE;
		List<String> shown = rows.subList(Math.min(from, rows.size()), Math.min(from + ROWS_A_PAGE, rows.size())).stream().map(Entry::text).toList();
		return "Kyllburg\n1098 Gold\nLager - Waren entnehmen\n\n" + menu(counted) + "Lagerstand 240174.909 kg (max. 640000 kg)\n\n<< 1 bis 20 >>   (Gesamt: " + announced + ")\n"
				+ String.join("\n", shown) + "\n\nHilfe & Informationen\nBesitzer, Mitbesitzer und die Gildenzugehörigkeit\nImpressum";
	}

	private static String menu(Map<String, Integer> counted) {
		StringBuilder menu = new StringBuilder("Auswahl der Kategorie (alle anzeigen)\n");
		counted.forEach((category, count) -> menu.append(category).append(" (").append(count).append(")\n"));
		return menu.toString();
	}

	private static Map<String, String> kindLines() {
		Map<String, String> lines = new LinkedHashMap<>();
		Map<String, String> gear = Map
				.ofEntries(Map.entry("Schwerter", "Schwerter"), Map.entry("Schwerter [2H]", "Schwerter"), Map.entry("Dolche", "Dolche"), Map.entry("Äxte", "Äxte"),
						Map.entry("Äxte [2H]", "Äxte"), Map.entry("Keulen", "Keulen"), Map.entry("Keulen [2H]", "Keulen"), Map.entry("Stangenwaffen [2H]", "Stangenwaffen"),
						Map.entry("Bögen", "Bögen"), Map.entry("Armbrüste", "Armbrüste"), Map.entry("Feuerstäbe", "Feuermagie"), Map.entry("Wasserstäbe", "Wassermagie"),
						Map.entry("Erdstäbe", "Erdmagie"), Map.entry("Luftstäbe", "Luftmagie"), Map.entry("Leichte Rüstung (Stoff)", "Leichte Rüstungen"),
						Map.entry("Leichte Rüstung (Leder)", "Leichte Rüstungen"), Map.entry("Leichte Schilde", "Leichte Rüstungen"),
						Map.entry("Schwere Rüstung (Metall)", "Schwere Rüstungen"), Map.entry("Schwere Schilde", "Schwere Rüstungen"));
		gear.forEach((category, kind) -> lines.put(category, "4.000 kg, " + kind + ", Stufe 1 1200 Gold"));
		Map
				.of("Rohstoffe", "Rohstoff", HANDWERKSMATERIAL, "Handwerksmaterial", "Bauteile", "Bauteil", "Edelsteine", "Edelstein")
				.forEach((category, kind) -> lines.put(category, kind + " (Verarbeitung ab Stufe 0)\n" + WEIGHT_AND_PRICE));
		return lines;
	}
}
