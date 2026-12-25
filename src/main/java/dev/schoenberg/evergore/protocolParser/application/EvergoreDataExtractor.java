package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepository;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageContents;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.EntityParser;
import dev.schoenberg.evergore.protocolParser.domain.BlueprintMark;
import dev.schoenberg.evergore.protocolParser.domain.Entry;

public class EvergoreDataExtractor {
	private final PageSource pageSource;
	private final BankRepository bankRepo;
	private final StorageRepository storageRepo;
	private final ShownBlueprintMovements shownMovements;
	private final AtomicWrite atomicWrite;
	private final EntityParser parser;
	private final GameSessionHolder sessions;

	public EvergoreDataExtractor(PageSource pageSource, BankRepository bankRepo, StorageRepository storageRepo, ShownBlueprintMovements shownMovements, AtomicWrite atomicWrite,
			EntityParser parser, GameSessionHolder sessions) {
		this.atomicWrite = atomicWrite;
		this.pageSource = pageSource;
		this.bankRepo = bankRepo;
		this.storageRepo = storageRepo;
		this.shownMovements = shownMovements;
		this.parser = parser;
		this.sessions = sessions;
	}

	public MovementsAdded loadData() {
		PageContents load = pageSource.load(sessions.current());
		List<BankEntry> parsedBank = parser.parse(load.bank()).stream().map(this::mapBank).flatMap(List::stream).toList();
		List<StorageEntry> parsedStorage = parser.parse(load.storage()).stream().map(this::mapStorage).flatMap(List::stream).toList();
		try {
			return store(parsedBank, parsedStorage);
		} catch (RuntimeException e) {
			throw new ProtocolsNotStored(e);
		}
	}

	private MovementsAdded store(List<BankEntry> parsedBank, List<StorageEntry> parsedStorage) {
		List<BankEntry> newBank = selectEntriesToIngest(parsedBank, BankEntry::timeStamp, bankRepo::getAllSince);
		Instant newestStored = storageRepo.latestTimestampPerAvatar().values().stream().max(Comparator.naturalOrder()).orElse(Instant.EPOCH);
		List<StorageEntry> newStorage = selectEntriesToIngest(parsedStorage, StorageEntry::timeStamp, storageRepo::getAllSince);
		List<StorageEntry> shownBlueprints = parsedStorage.stream().filter(movement -> BlueprintMark.isMarked(movement.name())).toList();
		atomicWrite.run(() -> {
			bankRepo.add(newBank);
			shownMovements.rememberLegacyUntil(newestStored);
			storageRepo.add(newStorage);
			shownMovements.replaceWith(shownBlueprints);
		});
		return new MovementsAdded(newBank.size(), newStorage.size());
	}

	// Dedup against the whole scraped window heals a still-visible entry an earlier scrape dropped.
	private <T> List<T> selectEntriesToIngest(List<T> parsed, Function<T, Instant> timestampOf, Function<Instant, List<T>> allSince) {
		if (parsed.isEmpty()) {
			return List.of();
		}
		Instant minParsed = parsed.stream().map(timestampOf).min(Comparator.naturalOrder()).orElseThrow();
		List<T> stored = allSince.apply(minParsed);
		return sortedByTimestamp(surplusOverStored(parsed, stored), timestampOf);
	}

	private <T> List<T> sortedByTimestamp(List<T> entries, Function<T, Instant> timestampOf) {
		return entries.stream().sorted(Comparator.comparing(timestampOf)).toList();
	}

	private <T> List<T> surplusOverStored(List<T> scraped, List<T> stored) {
		Map<T, Long> remainingStored = new HashMap<>(stored.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting())));
		List<T> surplus = new ArrayList<>();
		for (T entry : scraped) {
			long remaining = remainingStored.getOrDefault(entry, 0L);
			if (remaining > 0) {
				remainingStored.put(entry, remaining - 1);
			} else {
				surplus.add(entry);
			}
		}
		return surplus;
	}

	private List<BankEntry> mapBank(Entry e) {
		Instant time = e.date();
		String avatar = e.avatar();
		TransferType type = e.type();
		return e.items().stream().map(i -> new BankEntry(time, avatar, i.quantity(), type)).toList();
	}

	private List<StorageEntry> mapStorage(Entry e) {
		Instant time = e.date();
		String avatar = e.avatar();
		TransferType type = e.type();
		return e.items().stream().map(i -> new StorageEntry(time, avatar, i.quantity(), i.name(), i.quality(), type)).toList();
	}
}
