package dev.schoenberg.evergore.protocolParser.businessLogic.contribution;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationSnapshot;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepository;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankPlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getHuntDays;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageCraftSubsidy;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageDonation;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getSumsRecomputedAt;

public class AvatarContributions {
	private final KnownAvatars knownAvatars;
	private final MetaInformationRepository metaRepo;
	private final BankRepository bankRepo;
	private final StorageRepository storageRepo;

	public AvatarContributions(KnownAvatars knownAvatars, MetaInformationRepository metaRepo, BankRepository bankRepo, StorageRepository storageRepo) {
		this.knownAvatars = knownAvatars;
		this.metaRepo = metaRepo;
		this.bankRepo = bankRepo;
		this.storageRepo = storageRepo;
	}

	public GuildContributions ofEveryKnownAvatar() {
		MetaInformationSnapshot recompute = metaRepo.snapshot();
		Map<String, Instant> lastBankActivity = bankRepo.latestTimestampPerAvatar();
		Map<String, Instant> lastStorageActivity = storageRepo.latestTimestampPerAvatar();
		ActivityLine activityLine = ActivityLine.of(lastBankActivity, lastStorageActivity);
		List<String> guild = knownAvatars.sortedByName();
		Map<String, Contribution> computed = new LinkedHashMap<>();
		guild.forEach(avatar -> recomputedContributionOf(recompute, avatar).ifPresent(contribution -> computed.put(avatar, contribution)));
		Optional<Instant> lastCollection = recompute.lastRecomputeOf(computed.keySet());

		List<AvatarContribution> avatars = guild
				.stream()
				.map(avatar -> contributionOf(recompute, avatar, Optional.ofNullable(computed.get(avatar)), lastBankActivity.get(avatar), lastStorageActivity.get(avatar),
						lastCollection, activityLine))
				.toList();

		return new GuildContributions(recompute.get(getLastUpdatedAtKey()), avatars);
	}

	private static AvatarContribution contributionOf(MetaInformationSnapshot recompute, String avatar, Optional<Contribution> contribution, Instant lastBankActivity,
			Instant lastStorageActivity, Optional<Instant> lastCollection, ActivityLine activityLine) {
		Instant staleSumsFrom = contribution.isPresent() ? staleSumsFrom(recompute, avatar, lastCollection) : null;

		return new AvatarContribution(avatar, contribution, lastBankActivity, lastStorageActivity, staleSumsFrom, activityLine.isActive(avatar));
	}

	private static Optional<Contribution> recomputedContributionOf(MetaInformationSnapshot recompute, String avatar) {
		if (!recompute.storesSumsOf(avatar)) {
			return Optional.empty();
		}

		return Optional
				.of(new Contribution(recompute.get(getBankPlacement(avatar)).orElseThrow(), recompute.get(getBankWithdrawal(avatar)).orElseThrow(),
						recompute.get(getStoragePlacement(avatar)).orElseThrow(), recompute.get(getStorageWithdrawal(avatar)).orElseThrow(), guildShareOf(recompute, avatar),
						recompute.get(getHuntDays(avatar))));
	}

	private static Optional<GuildShare> guildShareOf(MetaInformationSnapshot recompute, String avatar) {
		return recompute
				.get(getStorageDonation(avatar))
				.flatMap(donation -> recompute.get(getStorageCraftSubsidy(avatar)).map(craftSubsidy -> new GuildShare(donation, craftSubsidy)));
	}

	private static Instant staleSumsFrom(MetaInformationSnapshot recompute, String avatar, Optional<Instant> lastCollection) {
		Optional<Instant> recomputedAt = recompute.get(getSumsRecomputedAt(avatar));
		if (recomputedAt.isEmpty() || lastCollection.isEmpty()) {
			return null;
		}

		return recomputedAt.get().isBefore(lastCollection.get()) ? recomputedAt.get() : null;
	}
}
