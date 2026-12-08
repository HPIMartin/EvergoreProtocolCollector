package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

public final class StockPageTexts {
	private static final int ROWS_A_PAGE = 20;

	private StockPageTexts() {}

	public static String row(Storage storage, String itemLine, String accessLine) {
		String row = itemLine + "\nEdelstein (Verarbeitung ab Stufe 0)\n25.000 kg 500 Gold / Stk.\n" + accessLine;
		return storage == Storage.GILDENLAGER ? row + "\n[Boten]" : row;
	}

	public static List<String> pages(List<String> rows) {
		return pages(rows, rows.size());
	}

	public static List<String> pages(List<String> rows, int announced) {
		int pages = Math.max(1, (rows.size() + ROWS_A_PAGE - 1) / ROWS_A_PAGE);
		List<String> texts = new ArrayList<>();
		IntStream.range(0, pages).forEach(page -> texts.add(pageOf(rows, page, announced)));
		return texts;
	}

	public static String bank(long gold) {
		return "Bankfach Gildenkasse Einstellungen\nGildenkasse " + gold + " Gold Gold\nCharakter 1098 Gold Gold";
	}

	private static String pageOf(List<String> rows, int page, int announced) {
		int from = page * ROWS_A_PAGE;
		List<String> shown = rows.subList(Math.min(from, rows.size()), Math.min(from + ROWS_A_PAGE, rows.size()));
		return "Kyllburg\n1098 Gold\nLager - Waren entnehmen\n\nLagerstand 240174.909 kg (max. 640000 kg)\n\n<< 1 bis 20 >>   (Gesamt: " + announced + ")\n"
				+ String.join("\n", shown) + "\n\nHilfe & Informationen\nBesitzer, Mitbesitzer und die Gildenzugehörigkeit\nImpressum";
	}
}
