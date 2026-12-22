package dev.schoenberg.evergore.protocolParser.businessLogic.contribution;

import java.util.Collection;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

public record Contribution(long bankDeposited, long bankWithdrawn, ExactGold storageDeposited, ExactGold storageWithdrawn, Optional<GuildShare> guildShare) {
	public static final Contribution NOTHING = new Contribution(0, 0, ExactGold.NOTHING, ExactGold.NOTHING, Optional.of(GuildShare.NOTHING));

	public ExactGold net() {
		return ExactGold.ofWholeGold(bankDeposited - bankWithdrawn).plus(storageDeposited).minus(storageWithdrawn);
	}

	public WholeGoldContribution inWholeGold() {
		return new WholeGoldContribution(bankDeposited, bankWithdrawn, storageDeposited.inWholeGold(), storageWithdrawn.inWholeGold(), net().inWholeGold(),
				guildShare.map(this::wholeGoldShareOf));
	}

	public Contribution plus(Contribution other) {
		return new Contribution(bankDeposited + other.bankDeposited, bankWithdrawn + other.bankWithdrawn, storageDeposited.plus(other.storageDeposited),
				storageWithdrawn.plus(other.storageWithdrawn), sumOf(guildShare, other.guildShare));
	}

	public static Contribution sumOf(Collection<Contribution> contributions) {
		return contributions.stream().reduce(NOTHING, Contribution::plus);
	}

	private static Optional<GuildShare> sumOf(Optional<GuildShare> one, Optional<GuildShare> other) {
		return one.flatMap(share -> other.map(share::plus));
	}

	private WholeGoldShare wholeGoldShareOf(GuildShare share) {
		ExactGold storageValue = storageDeposited.plus(share.donation()).minus(share.craftSubsidy()).minus(storageWithdrawn);
		ExactGold balance = net().plus(share.donation()).minus(share.craftSubsidy());
		return new WholeGoldShare(share.donation().inWholeGold(), share.craftSubsidy().inWholeGold(), storageValue.inWholeGold(), balance.inWholeGold());
	}
}
