package dev.schoenberg.evergore.protocolParser.businessLogic.usage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.LedgerSortColumns;

import static org.assertj.core.api.Assertions.assertThat;

class ReportedUseTest {
	private static final Path OVERVIEW_SORT_COLUMNS = Path.of("frontend/src/app/overviewSortColumns.test.json");
	private static final String SIXTY_FOUR = "a".repeat(64);
	private static final String ASTRAL = Character.toString(0x1D504);
	private static final String LINE_SEPARATOR = Character.toString(0x2028);
	private static final String PARAGRAPH_SEPARATOR = Character.toString(0x2029);
	private static final String NEXT_LINE = Character.toString(0x85);
	private static final String DELETE = Character.toString(0x7F);
	private static final String NUL = Character.toString(0);

	static Stream<Arguments> reportsThePageSends() {
		return Stream
				.of(Arguments.of(Map.of("view", "overview"), UsageKind.VIEW_OVERVIEW, Optional.empty()),
						Arguments.of(Map.of("view", "stock"), UsageKind.VIEW_STOCK, Optional.empty()),
						Arguments.of(Map.of("view", "thresholds"), UsageKind.VIEW_THRESHOLDS, Optional.empty()),
						Arguments.of(Map.of("view", "explanation"), UsageKind.VIEW_EXPLANATION, Optional.empty()),
						Arguments.of(Map.of("view", "admin"), UsageKind.VIEW_ADMIN, Optional.empty()),
						Arguments.of(Map.of("view", "password"), UsageKind.VIEW_PASSWORD_CHANGE, Optional.empty()),
						Arguments.of(Map.of("view", "none"), UsageKind.VIEW_NONE, Optional.empty()),
						Arguments.of(Map.of("view", "bank", "avatar", "Aurora"), UsageKind.VIEW_BANK, Optional.of("Aurora")),
						Arguments.of(Map.of("view", "storage", "avatar", "Älfrida"), UsageKind.VIEW_STORAGE, Optional.of("Älfrida")),
						Arguments.of(Map.of("view", "bank", "avatar", SIXTY_FOUR), UsageKind.VIEW_BANK, Optional.of(SIXTY_FOUR)),
						Arguments.of(Map.of("view", "bank", "avatar", ASTRAL.repeat(64)), UsageKind.VIEW_BANK, Optional.of(ASTRAL.repeat(64))),
						Arguments.of(Map.of("option", "lastColumn", "figure", "balance"), UsageKind.LAST_COLUMN_SWITCH, Optional.of("balance")),
						Arguments.of(Map.of("option", "lastColumn", "figure", "contribution"), UsageKind.LAST_COLUMN_SWITCH, Optional.of("contribution")),
						Arguments
								.of(Map.of("option", "overviewSort", "column", "lastBankActivity", "direction", "descending"), UsageKind.OVERVIEW_SORT,
										Optional.of("lastBankActivity descending")),
						Arguments
								.of(Map.of("option", "ledgerSort", "ledger", "bank", "column", "amount", "direction", "ascending"), UsageKind.LEDGER_SORT,
										Optional.of("bank amount ascending")),
						Arguments
								.of(Map.of("option", "ledgerSort", "ledger", "storage", "column", "quality", "direction", "descending"), UsageKind.LEDGER_SORT,
										Optional.of("storage quality descending")),
						Arguments.of(Map.of("option", "ledgerPage", "step", "next"), UsageKind.LEDGER_PAGE, Optional.of("next")),
						Arguments.of(Map.of("option", "ledgerPage", "step", "previous"), UsageKind.LEDGER_PAGE, Optional.of("previous")));
	}

	static Stream<Map<String, String>> reportsThePageNeverSends() {
		return Stream
				.of(Map.of(), Map.of("view", "kalender"), Map.of("view", ""), Map.of("view", "Overview"), Map.of("option", "columnsHidden"),
						Map.of("view", "overview", "option", "lastColumn"), Map.of("view", "overview", "avatar", "Aurora"), Map.of("view", "overview", "extra", "x"),
						Map.of("view", "bank"), Map.of("view", "bank", "avatar", ""), Map.of("view", "bank", "avatar", "a".repeat(65)),
						Map.of("view", "bank", "avatar", "Aur\nora"), Map.of("view", "bank", "avatar", "Aur" + NUL + "ora"),
						Map.of("view", "storage", "avatar", "Aur" + LINE_SEPARATOR + "ora"), Map.of("view", "storage", "avatar", "Aur" + PARAGRAPH_SEPARATOR + "ora"),
						Map.of("view", "bank", "avatar", "Aur" + NEXT_LINE + "ora"), Map.of("view", "bank", "avatar", "Aur" + DELETE + "ora"),
						Map.of("view", "bank", "avatar", ASTRAL.repeat(65)), Map.of("view", "bank", "avatar", "Au<ra"), Map.of("view", "bank", "avatar", "Au>ra"),
						Map.of("view", "bank", "avatar", "Aurora", "extra", "x"), Map.of("avatar", "Aurora"), Map.of("option", "lastColumn"),
						Map.of("option", "lastColumn", "figure", "avatar"), Map.of("option", "lastColumn", "figure", "balance", "extra", "x"),
						Map.of("option", "overviewSort", "column", "timestamp", "direction", "ascending"), Map.of("option", "overviewSort", "column", "avatar", "direction", "up"),
						Map.of("option", "overviewSort", "column", "avatar"), Map.of("option", "ledgerSort", "column", "amount", "direction", "ascending"),
						Map.of("option", "ledgerSort", "ledger", "bank", "column", "quality", "direction", "ascending"),
						Map.of("option", "ledgerSort", "ledger", "storage", "column", "amount", "direction", "ascending"),
						Map.of("option", "ledgerSort", "ledger", "cash", "column", "amount", "direction", "ascending"),
						Map.of("option", "ledgerSort", "ledger", "bank", "column", "amount", "direction", "sideways"), Map.of("option", "ledgerPage", "step", "last"),
						Map.of("option", "ledgerPage"));
	}

	static Stream<String> overviewColumnsThePageSortsBy() throws IOException {
		return Stream.of(new ObjectMapper().readValue(OVERVIEW_SORT_COLUMNS.toFile(), String[].class));
	}

	static Stream<Arguments> ledgerColumnsTheLedgerSortTakes() {
		return Stream
				.concat(LedgerSortColumns.BANK.keySet().stream().map(column -> Arguments.of("bank", column)),
						LedgerSortColumns.STORAGE.keySet().stream().map(column -> Arguments.of("storage", column)));
	}

	@ParameterizedTest
	@MethodSource("reportsThePageSends")
	void readsEachReportThePageSendsAsItsKindAndDetail(Map<String, String> sent, UsageKind kind, Optional<String> detail) {
		Optional<ReportedUse> read = ReportedUse.read(sent);

		assertThat(read).contains(new ReportedUse(kind, detail));
	}

	@ParameterizedTest
	@MethodSource("overviewColumnsThePageSortsBy")
	void readsEveryOverviewColumnThePageSortsBy(String column) {
		Map<String, String> sent = Map.of("option", "overviewSort", "column", column, "direction", "ascending");

		Optional<ReportedUse> read = ReportedUse.read(sent);

		assertThat(read).contains(new ReportedUse(UsageKind.OVERVIEW_SORT, Optional.of(column + " ascending")));
	}

	@Test
	void listsExactlyTheOverviewColumnsOfTheSharedFixture() throws IOException {
		List<String> sortedBy = overviewColumnsThePageSortsBy().toList();

		Set<String> taken = ReportedUse.OVERVIEW_COLUMNS;

		assertThat(taken).containsExactlyInAnyOrderElementsOf(sortedBy);
	}

	@ParameterizedTest
	@MethodSource("ledgerColumnsTheLedgerSortTakes")
	void readsEveryColumnTheLedgerSortTakes(String ledger, String column) {
		Map<String, String> sent = Map.of("option", "ledgerSort", "ledger", ledger, "column", column, "direction", "descending");

		Optional<ReportedUse> read = ReportedUse.read(sent);

		assertThat(read).contains(new ReportedUse(UsageKind.LEDGER_SORT, Optional.of(ledger + " " + column + " descending")));
	}

	@ParameterizedTest
	@MethodSource("reportsThePageNeverSends")
	void refusesAnythingThePageNeverSends(Map<String, String> sent) {
		Optional<ReportedUse> read = ReportedUse.read(sent);

		assertThat(read).isEmpty();
	}
}
