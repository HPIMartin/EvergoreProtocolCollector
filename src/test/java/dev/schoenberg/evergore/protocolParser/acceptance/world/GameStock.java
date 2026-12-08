package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageTexts;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;

public class GameStock {
	private static final String DEFAULT_OWNER = "Nilda";
	private static final String DEFAULT_ACCESS = "Lagerzugriff";

	private static final String UNREADABLE_PAGE = "Kyllburg\n1098 Gold\nLager - Waren entnehmen\n\nHilfe & Informationen";

	private final Map<Storage, List<Row>> storages = new EnumMap<>(Storage.class);
	private final Set<Storage> spoiled = ConcurrentHashMap.newKeySet();
	private volatile long gildenkasse;
	private volatile Duration readingTakes = Duration.ZERO;

	public GameStock() {
		for (Storage storage : Storage.values()) {
			storages.put(storage, List.of());
		}
	}

	public void holds(Storage storage, List<Row> rows) {
		storages.put(storage, List.copyOf(rows));
	}

	public void servesAnUnreadablePageOf(Storage storage) {
		spoiled.add(storage);
	}

	public void takes(Duration duration) {
		readingTakes = duration;
	}

	public Duration readingTakes() {
		return readingTakes;
	}

	public void gildenkasseHolds(long gold) {
		gildenkasse = gold;
	}

	public StockPages pages() {
		return new StockPages(pagesOf(Storage.STADTLAGER), pagesOf(Storage.GILDENLAGER), StockPageTexts.bank(gildenkasse));
	}

	private List<String> pagesOf(Storage storage) {
		if (spoiled.contains(storage)) {
			return List.of(UNREADABLE_PAGE);
		}
		List<String> rows = new ArrayList<>();
		for (Row row : storages.get(storage)) {
			rows.add(StockPageTexts.row(storage, row.itemLine(), row.accessLine()));
		}
		return StockPageTexts.pages(rows);
	}

	public record Row(String item, String quality, String variant, int quantity, Optional<String> owner, Optional<String> access) {
		public static Row of(String item, String quality, String variant, int quantity) {
			return new Row(item, quality, variant, quantity, Optional.empty(), Optional.empty());
		}

		public Row ownedBy(String newOwner, String newAccess) {
			return new Row(item, quality, variant, quantity, Optional.of(newOwner), Optional.of(newAccess));
		}

		String itemLine() {
			String qualityPart = quality.isBlank() ? "" : " (" + quality + ")";
			String variantPart = variant.isBlank() ? "" : " " + variant;
			return quantity + " " + item + qualityPart + variantPart;
		}

		String accessLine() {
			return access.orElse(DEFAULT_ACCESS) + " " + owner.orElse(DEFAULT_OWNER);
		}
	}
}
