package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongConsumer;
import java.util.function.ToDoubleFunction;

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

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankPlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankWithdrawl;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedKey;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageCraftSubsidy;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageDonation;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageWithdrawl;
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
		recomputed.add(new MetaInformation<>(getLastUpdatedKey(), LocalDateTime.ofInstant(runInstant, clock.getZone())));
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
		RoundTripReport report = RoundTripDetector.detect(avatar, resolvedEntries);
		roundTrips.addAll(report.roundTrips());
		roundTripAbstentions.addAll(report.abstentions());
		information.add(new MetaInformation<>(getSumsRecomputedAt(avatar), runInstant));
		return information;
	}

	private List<MetaInformation<Long>> bankInformationOf(String avatar) {
		MetaInformationKey<Long> bankPlacementKey = getBankPlacement(avatar);
		MetaInformationKey<Long> bankWithdrawlKey = getBankWithdrawl(avatar);

		BankStatus bank = new BankStatus(0L, 0L);
		bankRepo.getAllFor(avatar).forEach(e -> e.type().accept(bankVisitor).accept(bank, e));

		return asList(new MetaInformation<>(bankPlacementKey, bank.placement), new MetaInformation<>(bankWithdrawlKey, bank.withdrawl));
	}

	private List<MetaInformation<Double>> storageInformationOf(String avatar, List<ResolvedStorageEntry> resolvedEntries) {
		MetaInformationKey<Double> storagePlacementKey = getStoragePlacement(avatar);
		MetaInformationKey<Double> storageWithdrawlKey = getStorageWithdrawl(avatar);
		MetaInformationKey<Double> storageDonationKey = getStorageDonation(avatar);
		MetaInformationKey<Double> storageCraftSubsidyKey = getStorageCraftSubsidy(avatar);

		StorageStatus storage = new StorageStatus();
		resolvedEntries.forEach(entry -> entry.entry().type().accept(storageEntryVisitor).accept(storage, entry));

		return asList(new MetaInformation<>(storagePlacementKey, storage.placement), new MetaInformation<>(storageWithdrawlKey, storage.withdrawl),
				new MetaInformation<>(storageDonationKey, storage.donation), new MetaInformation<>(storageCraftSubsidyKey, storage.craftSubsidy));
	}

	private static class StorageStatus {
		private double placement;
		private double withdrawl;
		private double donation;
		private double craftSubsidy;

		public void addPlacement(double credited, double goodsValueOfTheDeposit) {
			placement += credited;
			donation += Math.max(goodsValueOfTheDeposit - credited, 0);
			craftSubsidy += Math.max(credited - goodsValueOfTheDeposit, 0);
		}

		public void addWithdrawl(double cost) {
			withdrawl += cost;
		}
	}

	private final TransferTypeStorageEntryVisitor storageEntryVisitor = new TransferTypeStorageEntryVisitor();

	private static class TransferTypeStorageEntryVisitor implements TransferTypeVisitor<BiConsumer<StorageStatus, ResolvedStorageEntry>> {
		@Override
		public BiConsumer<StorageStatus, ResolvedStorageEntry> place() {
			return (status, entry) -> status.addPlacement(valueOf(entry, EvergoreItem::getStorageValue), valueOf(entry, EvergoreItem::getWithdrawlValue));
		}

		@Override
		public BiConsumer<StorageStatus, ResolvedStorageEntry> withdrawl() {
			return (status, entry) -> status.addWithdrawl(valueOf(entry, EvergoreItem::getWithdrawlValue));
		}

		private static double valueOf(ResolvedStorageEntry entry, ToDoubleFunction<EvergoreItem> valueFunction) {
			return valueFunction.applyAsDouble(entry.item()) * entry.entry().quantity() * (entry.entry().quality() / 100D);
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
		private long withdrawl;

		public BankStatus(long bankPlacement, long bankWithdrawl) {
			placement = bankPlacement;
			withdrawl = bankWithdrawl;
		}

		public void addPlacement(long value) {
			placement += value;
		}

		public void addWithdrawl(long value) {
			withdrawl += value;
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
		public BiConsumer<BankStatus, BankEntry> withdrawl() {
			return operation(s -> s::addWithdrawl);
		}

		private BiConsumer<BankStatus, BankEntry> operation(Function<BankStatus, LongConsumer> statusFunction) {
			return (status, value) -> statusFunction.apply(status).accept(value.amount());
		}
	}
}
