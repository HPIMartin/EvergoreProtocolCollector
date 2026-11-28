package dev.schoenberg.evergore.protocolParser.application;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.GermanOrder;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;

final class LedgersOfOthers {
	private static final Comparator<OpenedLedger> AVATAR_THEN_BANK_BEFORE_STORAGE = Comparator
			.comparing(OpenedLedger::avatar, GermanOrder.NAMES)
			.thenComparing(OpenedLedger::ledger);

	private LedgersOfOthers() {}

	static List<MemberLedgers> of(List<Account> members, Map<String, List<UsageDetailCount>> details) {
		return members
				.stream()
				.map(member -> new MemberLedgers(member.avatar(), openedBy(member.nameKey(), details.getOrDefault(member.nameKey(), List.of()))))
				.filter(opened -> !opened.ledgers().isEmpty())
				.toList();
	}

	private static List<OpenedLedger> openedBy(String accountKey, List<UsageDetailCount> counts) {
		Map<LedgerOfAvatar, Integer> totals = new HashMap<>();
		for (UsageDetailCount count : counts) {
			if (count.detail().isPresent() && !UsageViews.isOwn(accountKey, count)) {
				ledgerOf(count.kind()).ifPresent(ledger -> totals.merge(new LedgerOfAvatar(ledger, count.detail().orElseThrow()), count.count(), Integer::sum));
			}
		}
		return totals
				.entrySet()
				.stream()
				.map(total -> new OpenedLedger(total.getKey().ledger(), total.getKey().avatar(), total.getValue()))
				.sorted(AVATAR_THEN_BANK_BEFORE_STORAGE)
				.toList();
	}

	private static Optional<UsageLedger> ledgerOf(UsageKind kind) {
		return switch (kind) {
			case VIEW_BANK -> Optional.of(UsageLedger.BANK);
			case VIEW_STORAGE -> Optional.of(UsageLedger.STORAGE);
			default -> Optional.empty();
		};
	}

	private record LedgerOfAvatar(UsageLedger ledger, String avatar) {}
}
