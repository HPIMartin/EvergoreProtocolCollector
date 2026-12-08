package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;

public final class RecordedStockPages {
	private static final String PAGES = "/gameStock/2026-12-07/page-";
	private static final int TOWN_PAGES = 23;
	private static final int GUILD_PAGES = 6;

	private RecordedStockPages() {}

	public static List<String> town() {
		return IntStream.rangeClosed(1, TOWN_PAGES).mapToObj(position -> resource("stock-out-town-selection-0-pos-" + position)).toList();
	}

	public static List<String> guild() {
		return IntStream.rangeClosed(1, GUILD_PAGES).mapToObj(position -> resource("stock-out-guild-selection-0-pos-" + position)).toList();
	}

	public static String bank() {
		return resource("bank-guild");
	}

	private static String resource(String name) {
		try (InputStream stream = RecordedStockPages.class.getResourceAsStream(PAGES + name + ".txt")) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
