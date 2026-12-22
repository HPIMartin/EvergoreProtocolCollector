package dev.schoenberg.evergore.protocolParser.businessLogic.contribution;

import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

public record GuildShare(ExactGold donation, ExactGold craftSubsidy) {
	public static final GuildShare NOTHING = new GuildShare(ExactGold.NOTHING, ExactGold.NOTHING);

	public GuildShare plus(GuildShare other) {
		return new GuildShare(donation.plus(other.donation), craftSubsidy.plus(other.craftSubsidy));
	}
}
