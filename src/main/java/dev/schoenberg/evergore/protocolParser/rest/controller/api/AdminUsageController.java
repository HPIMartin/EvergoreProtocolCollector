package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;

import dev.schoenberg.evergore.protocolParser.application.MemberLedgers;
import dev.schoenberg.evergore.protocolParser.application.UsageCounts;
import dev.schoenberg.evergore.protocolParser.application.UsageFigures;
import dev.schoenberg.evergore.protocolParser.application.UsageLedger;
import dev.schoenberg.evergore.protocolParser.application.UsageReport;
import dev.schoenberg.evergore.protocolParser.application.UsageViews;
import dev.schoenberg.evergore.protocolParser.application.UsageWindow;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.AccountUsageWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.MemberLedgersWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.OpenedLedgerWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.UsageCountsWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.UsageWindowWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.UsageWire;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(AdminUsageController.PATH)
public class AdminUsageController {
	public static final String PATH = "/api/v1/admin/usage";

	private final UsageFigures figures;

	public AdminUsageController(UsageFigures figures) {
		this.figures = figures;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public UsageWire usage() {
		UsageReport report = figures.report();
		return new UsageWire(wireOf(report.lastThirtyDays()), wireOf(report.allTheTime()), report.recordedSince().orElse(null), report.lostSinceStart());
	}

	private static UsageWindowWire wireOf(UsageWindow window) {
		return new UsageWindowWire(window.accounts().stream().map(account -> new AccountUsageWire(account.name(), wireOf(account.counts()))).toList(), wireOf(window.guild()),
				wireOf(window.adminKey()), window.ledgersOfOthers().stream().map(AdminUsageController::wireOf).toList());
	}

	private static MemberLedgersWire wireOf(MemberLedgers member) {
		return new MemberLedgersWire(member.member(),
				member.ledgers().stream().map(opened -> new OpenedLedgerWire(wireNameOf(opened.ledger()), opened.avatar(), opened.count())).toList());
	}

	private static String wireNameOf(UsageLedger ledger) {
		return switch (ledger) {
			case BANK -> "bank";
			case STORAGE -> "storage";
		};
	}

	private static UsageCountsWire wireOf(UsageCounts counts) {
		UsageViews views = counts.views();
		return new UsageCountsWire(counts.logins(), counts.pageLoads(), counts.logouts(), counts.daysUsed(), counts.latestUse().orElse(null), views.overview(), views.stock(),
				views.thresholds(), views.bankOwn(), views.bankOthers(), views.storageOwn(), views.storageOthers(), views.explanation(), views.passwordChange(), views.admin(),
				views.noView(), views.beforeDeductions(), views.overviewSorted(), views.ledgerSorted(), views.ledgerPaged());
	}
}
