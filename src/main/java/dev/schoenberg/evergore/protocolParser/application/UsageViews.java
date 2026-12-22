package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginName;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.ReportedUse;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;

public record UsageViews(int overview, int stock, int thresholds, int bankOwn, int bankOthers, int storageOwn, int storageOthers, int explanation, int passwordChange, int admin,
		int noView, int beforeDeductions, int overviewSorted, int ledgerSorted, int ledgerPaged) {
	public static UsageViews of(String accountKey, List<UsageDetailCount> counts) {
		Predicate<UsageDetailCount> own = count -> isOwn(accountKey, count);
		return new UsageViews(total(counts, UsageKind.VIEW_OVERVIEW, count -> true), total(counts, UsageKind.VIEW_STOCK, count -> true),
				total(counts, UsageKind.VIEW_THRESHOLDS, count -> true), total(counts, UsageKind.VIEW_BANK, own), total(counts, UsageKind.VIEW_BANK, own.negate()),
				total(counts, UsageKind.VIEW_STORAGE, own), total(counts, UsageKind.VIEW_STORAGE, own.negate()), total(counts, UsageKind.VIEW_EXPLANATION, count -> true),
				total(counts, UsageKind.VIEW_PASSWORD_CHANGE, count -> true), total(counts, UsageKind.VIEW_ADMIN, count -> true), total(counts, UsageKind.VIEW_NONE, count -> true),
				total(counts, UsageKind.LAST_COLUMN_SWITCH, count -> count.detail().filter(ReportedUse.BALANCE_FIGURE::equals).isPresent()),
				total(counts, UsageKind.OVERVIEW_SORT, count -> true), total(counts, UsageKind.LEDGER_SORT, count -> true), total(counts, UsageKind.LEDGER_PAGE, count -> true));
	}

	static boolean isOwn(String accountKey, UsageDetailCount count) {
		return count.detail().map(name -> new LoginName(name).key().equals(accountKey)).orElse(false);
	}

	public static UsageViews sum(List<UsageViews> members) {
		return new UsageViews(sum(members, UsageViews::overview), sum(members, UsageViews::stock), sum(members, UsageViews::thresholds), sum(members, UsageViews::bankOwn),
				sum(members, UsageViews::bankOthers), sum(members, UsageViews::storageOwn), sum(members, UsageViews::storageOthers), sum(members, UsageViews::explanation),
				sum(members, UsageViews::passwordChange), sum(members, UsageViews::admin), sum(members, UsageViews::noView), sum(members, UsageViews::beforeDeductions),
				sum(members, UsageViews::overviewSorted), sum(members, UsageViews::ledgerSorted), sum(members, UsageViews::ledgerPaged));
	}

	private static int total(List<UsageDetailCount> counts, UsageKind kind, Predicate<UsageDetailCount> which) {
		return counts.stream().filter(count -> count.kind() == kind).filter(which).mapToInt(UsageDetailCount::count).sum();
	}

	private static int sum(List<UsageViews> members, ToIntFunction<UsageViews> figure) {
		return members.stream().mapToInt(figure).sum();
	}
}
