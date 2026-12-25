package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageTexts;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;

public class GameStock {
	private static final String DEFAULT_OWNER = "Nilda";
	private static final String DEFAULT_ACCESS = "Lagerzugriff";

	private static final String ANOTHER_CATEGORY_NAME = "Dolche";
	private static final String UNREADABLE_PAGE = "Kyllburg\n1098 Gold\nLager - Waren entnehmen\n\nHilfe & Informationen";
	private static final String UNREADABLE_BANK_PAGE = "Bankfach Gildenkasse Einstellungen\nCharakter 1098 Gold Gold";

	private final Map<Storage, List<Row>> storages = new EnumMap<>(Storage.class);
	private final Map<Storage, Fault> faults = new ConcurrentHashMap<>();
	private final Map<Storage, String> unreadableRows = new ConcurrentHashMap<>();
	private volatile Fault bankFault;
	private volatile boolean reachable = true;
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

	public List<Row> rowsHeldIn(Storage storage) {
		return storages.get(storage);
	}

	public void servesAnUnreadablePageOf(Storage storage) {
		faults.put(storage, Fault.UNREADABLE_PAGE);
	}

	public void doesNotServe(Storage storage) {
		faults.put(storage, Fault.NOT_SERVED);
	}

	public void servesFewerRowsThanItAnnounces(Storage storage) {
		faults.put(storage, Fault.FEWER_ROWS);
	}

	public void countsMoreRowsUnderItsCategoriesThanItAnnounces(Storage storage) {
		faults.put(storage, Fault.MORE_COUNTED);
	}

	public void countsFewerRowsUnderItsCategoriesThanItAnnounces(Storage storage) {
		faults.put(storage, Fault.FEWER_COUNTED);
	}

	public void countsARowUnderAnotherCategoryThanItsKind(Storage storage) {
		faults.put(storage, Fault.ANOTHER_CATEGORY);
	}

	public void splits(Storage storage, String item, List<Row> parts) {
		List<Row> others = storages.get(storage).stream().filter(row -> !row.item().equals(item)).toList();
		holds(storage, Stream.concat(others.stream(), parts.stream().map(Row::namingNoKind)).toList());
	}

	public void servesTheRowWithNoNumber(Storage storage, String row) {
		unreadableRows.put(storage, row);
	}

	public void servesAgain(Storage storage) {
		faults.remove(storage);
		unreadableRows.remove(storage);
	}

	public void doesNotServeTheGildenkasse() {
		bankFault = Fault.NOT_SERVED;
	}

	public void servesAnUnreadableBalance() {
		bankFault = Fault.UNREADABLE_PAGE;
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

	public void cutOff() {
		reachable = false;
	}

	public void reconnect() {
		reachable = true;
	}

	public StockPages pages() {
		if (!reachable) {
			throw new StockReadFailure(StockPart.STOCK, Optional.empty());
		}
		return new StockPages(pagesOf(Storage.STADTLAGER), pagesOf(Storage.GILDENLAGER), bankPage());
	}

	private List<String> pagesOf(Storage storage) {
		Fault fault = faults.get(storage);
		if (fault == Fault.NOT_SERVED) {
			throw new StockReadFailure(StockPart.of(storage), Optional.empty());
		}
		if (fault == Fault.UNREADABLE_PAGE) {
			return List.of(UNREADABLE_PAGE);
		}
		List<StockPageTexts.Entry> rows = new ArrayList<>();
		for (Row row : storages.get(storage)) {
			rows.add(row.asServedBy(storage));
		}
		Optional.ofNullable(unreadableRows.get(storage)).ifPresent(text -> rows.add(StockPageTexts.row(storage, text, DEFAULT_ACCESS + " " + DEFAULT_OWNER)));
		return StockPageTexts.pages(rows, fault == Fault.FEWER_ROWS ? rows.size() + 1 : rows.size(), countedUnder(fault, rows));
	}

	private static Map<String, Integer> countedUnder(Fault fault, List<StockPageTexts.Entry> rows) {
		Map<String, Integer> counts = StockPageTexts.countsOf(rows);
		if (fault == Fault.MORE_COUNTED) {
			counts.merge(StockPageTexts.HANDWERKSMATERIAL, 1, Integer::sum);
		}
		if (fault == Fault.FEWER_COUNTED) {
			rows.stream().findFirst().ifPresent(first -> counts.merge(first.category(), -1, Integer::sum));
		}
		if (fault == Fault.ANOTHER_CATEGORY) {
			counts.replaceAll((category, count) -> 0);
			counts.put(ANOTHER_CATEGORY_NAME, rows.size());
		}
		return counts;
	}

	private String bankPage() {
		Fault fault = bankFault;
		if (fault == Fault.NOT_SERVED) {
			throw new StockReadFailure(StockPart.GILDENKASSE, Optional.empty());
		}
		return fault == Fault.UNREADABLE_PAGE ? UNREADABLE_BANK_PAGE : StockPageTexts.bank(gildenkasse);
	}

	private enum Fault {
		NOT_SERVED,
		FEWER_ROWS,
		MORE_COUNTED,
		FEWER_COUNTED,
		ANOTHER_CATEGORY,
		UNREADABLE_PAGE
	}

	public record Row(String item, String quality, String variant, int quantity, Optional<String> owner, Optional<String> access, Optional<String> category, boolean namesItsKind) {
		public static Row of(String item, String quality, String variant, int quantity) {
			return new Row(item, quality, variant, quantity, Optional.empty(), Optional.empty(), Optional.empty(), true);
		}

		public Row ownedBy(String newOwner, String newAccess) {
			return new Row(item, quality, variant, quantity, Optional.of(newOwner), Optional.of(newAccess), category, namesItsKind);
		}

		public Row inCategory(String newCategory) {
			return new Row(item, quality, variant, quantity, owner, access, Optional.of(newCategory), namesItsKind);
		}

		Row namingNoKind() {
			return new Row(item, quality, variant, quantity, owner, access, category, false);
		}

		StockPageTexts.Entry asServedBy(Storage storage) {
			return namesItsKind
					? StockPageTexts.row(storage, itemLine(), accessLine(), listedCategory())
					: StockPageTexts.rowNamingNoKind(storage, itemLine(), accessLine(), listedCategory());
		}

		String listedCategory() {
			return category.orElseGet(() -> StockPageTexts.categoryOf(itemLine()));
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
