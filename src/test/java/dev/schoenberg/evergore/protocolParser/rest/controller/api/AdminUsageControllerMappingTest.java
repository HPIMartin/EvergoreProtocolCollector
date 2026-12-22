package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.MemberLedgers;
import dev.schoenberg.evergore.protocolParser.application.OpenedLedger;
import dev.schoenberg.evergore.protocolParser.application.UsageCounts;
import dev.schoenberg.evergore.protocolParser.application.UsageFigures;
import dev.schoenberg.evergore.protocolParser.application.UsageLedger;
import dev.schoenberg.evergore.protocolParser.application.UsageReport;
import dev.schoenberg.evergore.protocolParser.application.UsageViews;
import dev.schoenberg.evergore.protocolParser.application.UsageWindow;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.MemberLedgersWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.OpenedLedgerWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.UsageWire;

import static org.assertj.core.api.Assertions.assertThat;

class AdminUsageControllerMappingTest {
	private static final UsageViews NO_VIEWS = new UsageViews(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
	private static final UsageCounts NOTHING = new UsageCounts(0, 0, 0, 0, Optional.empty(), NO_VIEWS);
	private static final UsageWindow NO_ACCOUNTS = new UsageWindow(List.of(), NOTHING, NOTHING, List.of());

	@Test
	void answersTheLedgersOfOthersOfEachWindowWithTheLedgerNamedAsThePageNamesIt() {
		UsageWindow recent = new UsageWindow(List.of(), NOTHING, NOTHING,
				List.of(new MemberLedgers("Aurora", List.of(new OpenedLedger(UsageLedger.BANK, "Boreas", 2), new OpenedLedger(UsageLedger.STORAGE, "Boreas", 1)))));
		UsageWindow allTheTime = new UsageWindow(List.of(), NOTHING, NOTHING, List.of(new MemberLedgers("Boreas", List.of(new OpenedLedger(UsageLedger.STORAGE, "Ärger", 4)))));
		UsageReport report = new UsageReport(recent, allTheTime, Optional.empty(), 0);

		UsageWire answer = new AdminUsageController(figuresGiving(report)).usage();

		assertThat(List.of(answer.lastThirtyDays().ledgersOfOthers(), answer.allTheTime().ledgersOfOthers()))
				.containsExactly(List.of(new MemberLedgersWire("Aurora", List.of(new OpenedLedgerWire("bank", "Boreas", 2), new OpenedLedgerWire("storage", "Boreas", 1)))),
						List.of(new MemberLedgersWire("Boreas", List.of(new OpenedLedgerWire("storage", "Ärger", 4)))));
	}

	@Test
	void answersTheRecordsLostSinceTheStartTheReportGives() {
		UsageReport report = new UsageReport(NO_ACCOUNTS, NO_ACCOUNTS, Optional.of(LocalDate.parse("2026-11-01")), 4);

		UsageWire answer = new AdminUsageController(figuresGiving(report)).usage();

		assertThat(answer.lostSinceStart()).isEqualTo(4);
	}

	private static UsageFigures figuresGiving(UsageReport report) {
		return new UsageFigures(null, null, null, null) {
			@Override
			public UsageReport report() {
				return report;
			}
		};
	}
}
