package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongConsumer;

import dev.schoenberg.evergore.protocolParser.LogText;
import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.TransferTypeVisitor;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformation;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationSnapshot;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.ResolvedStorageEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTrip;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripAbstention;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripDetector;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripReport;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.BlueprintTwins;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepository;
import dev.schoenberg.evergore.protocolParser.domain.CatalogLookup;
import dev.schoenberg.evergore.protocolParser.domain.EvergoreItem;
import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.EINLAGERUNG;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankPlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getHuntDays;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageCraftSubsidy;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageDonation;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getSumsRecomputedAt;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.UNDEFINED;
import static java.time.temporal.ChronoUnit.MINUTES;
import static java.util.Arrays.asList;

public class EvergoreDataEvaluator {
	private final MetaInformationRepository metaRepo;
	private final BankRepository bankRepo;
	private final StorageRepository storageRepo;
	private final KnownAvatars knownAvatars;
	private final ShownBlueprintMovements shownMovements;
	private final Clock clock;
	private final Logger logger;

	public EvergoreDataEvaluator(MetaInformationRepository metaRepo, StorageRepository storageRepo, BankRepository bankRepo, KnownAvatars knownAvatars,
			ShownBlueprintMovements shownMovements, Clock clock, Logger logger) {
		this.metaRepo = metaRepo;
		this.bankRepo = bankRepo;
		this.storageRepo = storageRepo;
		this.knownAvatars = knownAvatars;
		this.shownMovements = shownMovements;
		this.clock = clock;
		this.logger = logger;
	}

	public EvaluationResult evaluateData() {
		List<String> unknownItemNames = new ArrayList<>();
		List<String> zeroValuedItemNames = new ArrayList<>();
		List<String> failedAvatarNames = new ArrayList<>();
		List<RoundTrip> roundTrips = new ArrayList<>();
		List<RoundTripAbstention> roundTripAbstentions = new ArrayList<>();
		List<MetaInformation<?>> recomputed = new ArrayList<>();
		MetaInformationSnapshot beforeThisRun = metaRepo.snapshot();
		Instant runInstant = clock.instant();
		List<String> guild = knownAvatars.sortedByName();
		Optional<Instant> runBeforeThisOne = beforeThisRun.lastRecomputeOf(guild.stream().filter(beforeThisRun::storesSumsOf).toList());

		BlueprintMovements blueprints = new BlueprintMovements(shownMovements.all(), shownMovements.legacyUntil().orElse(Instant.MIN));

		guild
				.forEach(avatar -> collectInformationOf(avatar, runInstant, blueprints, recomputed, unknownItemNames, zeroValuedItemNames, failedAvatarNames, roundTrips,
						roundTripAbstentions));
		failedAvatarNames.forEach(avatar -> seedRecomputeInstantOf(avatar, beforeThisRun, runBeforeThisOne, recomputed));
		recomputed.add(new MetaInformation<>(getLastUpdatedAtKey(), runInstant.truncatedTo(MINUTES)));
		metaRepo.add(recomputed);

		return new EvaluationResult(List.copyOf(unknownItemNames), List.copyOf(zeroValuedItemNames), List.copyOf(failedAvatarNames), List.copyOf(roundTrips),
				List.copyOf(roundTripAbstentions));
	}

	private static void seedRecomputeInstantOf(String avatar, MetaInformationSnapshot beforeThisRun, Optional<Instant> runBeforeThisOne, List<MetaInformation<?>> recomputed) {
		MetaInformationKey<Instant> key = getSumsRecomputedAt(avatar);
		if (!beforeThisRun.storesSumsOf(avatar) || beforeThisRun.get(key).isPresent()) {
			return;
		}

		runBeforeThisOne.ifPresent(previousRun -> recomputed.add(new MetaInformation<>(key, previousRun)));
	}

	private void collectInformationOf(String avatar, Instant runInstant, BlueprintMovements blueprints, List<MetaInformation<?>> recomputed, List<String> unknownItemNames,
			List<String> zeroValuedItemNames, List<String> failedAvatarNames, List<RoundTrip> roundTrips, List<RoundTripAbstention> roundTripAbstentions) {
		try {
			recomputed.addAll(informationOf(avatar, runInstant, blueprints, unknownItemNames, zeroValuedItemNames, roundTrips, roundTripAbstentions));
		} catch (RuntimeException failure) {
			logger.error("Unable to recompute the sums of " + LogText.quoted(avatar) + "; keeping the stored ones.", failure);
			failedAvatarNames.add(avatar);
		}
	}

	private List<MetaInformation<?>> informationOf(String avatar, Instant runInstant, BlueprintMovements blueprints, List<String> unknownItemNames,
			List<String> zeroValuedItemNames, List<RoundTrip> roundTrips, List<RoundTripAbstention> roundTripAbstentions) {
		List<MetaInformation<?>> information = new ArrayList<>(bankInformationOf(avatar));
		List<ResolvedStorageEntry> everyEntry = storageRepo
				.getAllFor(avatar)
				.stream()
				.map(entry -> new ResolvedStorageEntry(entry, findItem(entry, unknownItemNames, zeroValuedItemNames)))
				.toList();
		List<ResolvedStorageEntry> resolvedEntries = BlueprintTwins.counting(everyEntry, ResolvedStorageEntry::entry, blueprints.shown(), blueprints.legacyUntil());
		information.addAll(storageInformationOf(avatar, resolvedEntries));
		information.add(new MetaInformation<>(getHuntDays(avatar), huntDaysIn(everyEntry)));
		RoundTripReport report = RoundTripDetector.detect(avatar, resolvedEntries);
		roundTrips.addAll(report.roundTrips());
		roundTripAbstentions.addAll(report.abstentions());
		information.add(new MetaInformation<>(getSumsRecomputedAt(avatar), runInstant));
		return information;
	}

	private List<MetaInformation<Long>> bankInformationOf(String avatar) {
		MetaInformationKey<Long> bankPlacementKey = getBankPlacement(avatar);
		MetaInformationKey<Long> bankWithdrawalKey = getBankWithdrawal(avatar);

		BankStatus bank = new BankStatus(0L, 0L);
		bankRepo.getAllFor(avatar).forEach(e -> e.type().accept(bankVisitor).accept(bank, e));

		return asList(new MetaInformation<>(bankPlacementKey, bank.placement), new MetaInformation<>(bankWithdrawalKey, bank.withdrawal));
	}

	private List<MetaInformation<ExactGold>> storageInformationOf(String avatar, List<ResolvedStorageEntry> resolvedEntries) {
		MetaInformationKey<ExactGold> storagePlacementKey = getStoragePlacement(avatar);
		MetaInformationKey<ExactGold> storageWithdrawalKey = getStorageWithdrawal(avatar);
		MetaInformationKey<ExactGold> storageDonationKey = getStorageDonation(avatar);
		MetaInformationKey<ExactGold> storageCraftSubsidyKey = getStorageCraftSubsidy(avatar);

		StorageStatus storage = new StorageStatus();
		resolvedEntries.forEach(entry -> entry.entry().type().accept(storageEntryVisitor).accept(storage, entry));

		return asList(new MetaInformation<>(storagePlacementKey, storage.placement), new MetaInformation<>(storageWithdrawalKey, storage.withdrawal),
				new MetaInformation<>(storageDonationKey, storage.donation), new MetaInformation<>(storageCraftSubsidyKey, storage.craftSubsidy));
	}

	private static long huntDaysIn(List<ResolvedStorageEntry> everyEntry) {
		return everyEntry
				.stream()
				.filter(entry -> entry.entry().type() == EINLAGERUNG && entry.item().makesAHuntDay())
				.map(entry -> entry.entry().timeStamp().atZone(APP_ZONE).toLocalDate())
				.distinct()
				.count();
	}

	private static class StorageStatus {
		private ExactGold placement = ExactGold.NOTHING;
		private ExactGold withdrawal = ExactGold.NOTHING;
		private ExactGold donation = ExactGold.NOTHING;
		private ExactGold craftSubsidy = ExactGold.NOTHING;

		public void addPlacement(ExactGold credited, ExactGold goodsValueOfTheDeposit) {
			placement = placement.plus(credited);
			donation = donation.plus(goodsValueOfTheDeposit.excessOver(credited));
			craftSubsidy = craftSubsidy.plus(credited.excessOver(goodsValueOfTheDeposit));
		}

		public void addWithdrawal(ExactGold cost) {
			withdrawal = withdrawal.plus(cost);
		}
	}

	private final TransferTypeStorageEntryVisitor storageEntryVisitor = new TransferTypeStorageEntryVisitor();

	private static class TransferTypeStorageEntryVisitor implements TransferTypeVisitor<BiConsumer<StorageStatus, ResolvedStorageEntry>> {
		@Override
		public BiConsumer<StorageStatus, ResolvedStorageEntry> place() {
			return (status, entry) -> status.addPlacement(valueOf(entry, EvergoreItem::getStorageValue), valueOf(entry, EvergoreItem::getWithdrawalValue));
		}

		@Override
		public BiConsumer<StorageStatus, ResolvedStorageEntry> withdrawal() {
			return (status, entry) -> status.addWithdrawal(valueOf(entry, EvergoreItem::getWithdrawalValue));
		}

		private static ExactGold valueOf(ResolvedStorageEntry entry, Function<EvergoreItem, ExactGold> valueFunction) {
			return valueFunction.apply(entry.item()).times(entry.entry().quantity()).percent(entry.entry().quality());
		}
	}

	private EvergoreItem findItem(StorageEntry entry, List<String> unknownItemNames, List<String> zeroValuedItemNames) {
		Optional<EvergoreItem> found = CatalogLookup.itemFor(entry.name());
		if (found.isEmpty()) {
			logger.warn("Unable to find item: " + LogText.quoted(entry.name()));
			unknownItemNames.add(entry.name());
			return UNDEFINED;
		}
		if (found.get().marketValue == 0) {
			zeroValuedItemNames.add(entry.name());
		}
		return found.get();
	}

	private static class BankStatus {
		private long placement;
		private long withdrawal;

		public BankStatus(long bankPlacement, long bankWithdrawal) {
			placement = bankPlacement;
			withdrawal = bankWithdrawal;
		}

		public void addPlacement(long value) {
			placement += value;
		}

		public void addWithdrawal(long value) {
			withdrawal += value;
		}
	}

	private record BlueprintMovements(List<StorageEntry> shown, Instant legacyUntil) {}

	private final TransferTypeBankEntryVisitor bankVisitor = new TransferTypeBankEntryVisitor();

	private static class TransferTypeBankEntryVisitor implements TransferTypeVisitor<BiConsumer<BankStatus, BankEntry>> {
		@Override
		public BiConsumer<BankStatus, BankEntry> place() {
			return operation(s -> s::addPlacement);
		}

		@Override
		public BiConsumer<BankStatus, BankEntry> withdrawal() {
			return operation(s -> s::addWithdrawal);
		}

		private BiConsumer<BankStatus, BankEntry> operation(Function<BankStatus, LongConsumer> statusFunction) {
			return (status, value) -> statusFunction.apply(status).accept(value.amount());
		}
	}
}
