package dev.schoenberg.evergore.protocolParser.businessLogic.usage;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.schoenberg.evergore.protocolParser.businessLogic.LedgerSortColumns;

public record ReportedUse(UsageKind kind, Optional<String> detail) {
	public static final String BALANCE_FIGURE = "balance";

	private static final String VIEW = "view";
	private static final String OPTION = "option";
	private static final String AVATAR = "avatar";
	private static final String FIGURE = "figure";
	private static final String COLUMN = "column";
	private static final String DIRECTION = "direction";
	private static final String LEDGER = "ledger";
	private static final String STEP = "step";
	private static final String BANK = "bank";
	private static final String STORAGE = "storage";
	private static final int LONGEST_NAME = 64;
	private static final Map<String, UsageKind> VIEWS = Map
			.of("overview", UsageKind.VIEW_OVERVIEW, "stock", UsageKind.VIEW_STOCK, "thresholds", UsageKind.VIEW_THRESHOLDS, "explanation", UsageKind.VIEW_EXPLANATION, "admin",
					UsageKind.VIEW_ADMIN, "password", UsageKind.VIEW_PASSWORD_CHANGE, "none", UsageKind.VIEW_NONE);
	private static final Map<String, UsageKind> LEDGER_VIEWS = Map.of(BANK, UsageKind.VIEW_BANK, STORAGE, UsageKind.VIEW_STORAGE);
	private static final Set<String> FIGURES = Set.of(BALANCE_FIGURE, "contribution");
	static final Set<String> OVERVIEW_COLUMNS = Set
			.of(AVATAR, "bankDeposited", "bankWithdrawn", "storageDeposited", "storageWithdrawn", "huntDays", "lastStorageActivity", "lastBankActivity", FIGURE);
	private static final Map<String, Set<String>> LEDGER_COLUMNS = Map.of(BANK, LedgerSortColumns.BANK.keySet(), STORAGE, LedgerSortColumns.STORAGE.keySet());
	private static final Set<String> DIRECTIONS = LedgerSortColumns.DIRECTIONS.keySet();
	private static final Set<String> STEPS = Set.of("next", "previous");

	public static Optional<ReportedUse> read(Map<String, String> sent) {
		if (sent.containsKey(VIEW) && !sent.containsKey(OPTION)) {
			return readView(sent);
		}
		if (sent.containsKey(OPTION) && !sent.containsKey(VIEW)) {
			return readOption(sent);
		}
		return Optional.empty();
	}

	private static Optional<ReportedUse> readView(Map<String, String> sent) {
		String view = sent.get(VIEW);
		if (VIEWS.containsKey(view) && hasExactly(sent, VIEW)) {
			return Optional.of(new ReportedUse(VIEWS.get(view), Optional.empty()));
		}
		if (LEDGER_VIEWS.containsKey(view) && hasExactly(sent, VIEW, AVATAR) && isAnAvatarName(sent.get(AVATAR))) {
			return Optional.of(new ReportedUse(LEDGER_VIEWS.get(view), Optional.of(sent.get(AVATAR))));
		}
		return Optional.empty();
	}

	private static Optional<ReportedUse> readOption(Map<String, String> sent) {
		return switch (sent.get(OPTION)) {
			case "lastColumn" -> hasExactly(sent, OPTION, FIGURE) && FIGURES.contains(sent.get(FIGURE)) ? detail(UsageKind.LAST_COLUMN_SWITCH, sent.get(FIGURE)) : Optional.empty();
			case "overviewSort" -> hasExactly(sent, OPTION, COLUMN, DIRECTION) && OVERVIEW_COLUMNS.contains(sent.get(COLUMN)) && DIRECTIONS.contains(sent.get(DIRECTION))
					? detail(UsageKind.OVERVIEW_SORT, sent.get(COLUMN) + " " + sent.get(DIRECTION))
					: Optional.empty();
			case "ledgerSort" -> readLedgerSort(sent);
			case "ledgerPage" -> hasExactly(sent, OPTION, STEP) && STEPS.contains(sent.get(STEP)) ? detail(UsageKind.LEDGER_PAGE, sent.get(STEP)) : Optional.empty();
			default -> Optional.empty();
		};
	}

	private static Optional<ReportedUse> readLedgerSort(Map<String, String> sent) {
		if (!hasExactly(sent, OPTION, LEDGER, COLUMN, DIRECTION)) {
			return Optional.empty();
		}
		Set<String> columns = LEDGER_COLUMNS.getOrDefault(sent.get(LEDGER), Set.of());
		if (columns.contains(sent.get(COLUMN)) && DIRECTIONS.contains(sent.get(DIRECTION))) {
			return detail(UsageKind.LEDGER_SORT, sent.get(LEDGER) + " " + sent.get(COLUMN) + " " + sent.get(DIRECTION));
		}
		return Optional.empty();
	}

	private static Optional<ReportedUse> detail(UsageKind kind, String detail) {
		return Optional.of(new ReportedUse(kind, Optional.of(detail)));
	}

	private static boolean hasExactly(Map<String, String> sent, String... fields) {
		return sent.keySet().equals(Set.of(fields));
	}

	private static boolean isAnAvatarName(String name) {
		return !name.isEmpty() && name.codePointCount(0, name.length()) <= LONGEST_NAME && name.codePoints().noneMatch(ReportedUse::isNoAvatarCharacter);
	}

	private static boolean isNoAvatarCharacter(int character) {
		int type = Character.getType(character);
		return Character.isISOControl(character) || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR || character == '<' || character == '>';
	}
}
