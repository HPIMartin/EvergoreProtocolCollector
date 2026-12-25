package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageContents;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.RecordingGameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.EntityParser;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.EntryFactory;
import dev.schoenberg.evergore.protocolParser.domain.Entry;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.EINLAGERUNG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class EvergoreDataExtractorTest {

	private static final List<String> BANK_LINES = List.of("11.12.2001 13:37 TestAvatar Einlagerung", "100 Gold");

	private static final List<String> LAGER_LINES = List.of("11.12.2001 13:37 TestAvatar Einlagerung", "5 Drachenhaut");

	private static final Instant BOUNDARY_TIMESTAMP = LocalDateTime.of(2001, 12, 11, 13, 37).atZone(APP_ZONE).toInstant();

	private final EntityParser parser = new EntityParser(new EntryFactory(new LoggerSpy()));

	private final List<String> events = new ArrayList<>();

	private CapturingBankRepository bankRepo;
	private CapturingStorageRepository storageRepo;
	private CapturingShownBlueprintMovements shownMovements;
	private RecordingAtomicWrite atomicWrite;
	private RecordingGameSession session;
	private GameSessionHolder sessions;
	private EvergoreDataExtractor tested;

	@BeforeEach
	void setup() {
		bankRepo = new CapturingBankRepository(events);
		storageRepo = new CapturingStorageRepository(events);
		shownMovements = new CapturingShownBlueprintMovements(events);
		atomicWrite = new RecordingAtomicWrite(events);
		session = new RecordingGameSession();
		sessions = new GameSessionHolder(() -> session, new LoggerSpy());
		tested = new EvergoreDataExtractor(new FakePageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);
	}

	@Test
	void readsThroughTheSessionTheHolderHolds() {
		List<Optional<GameSession>> handedIn = new ArrayList<>();
		tested = new EvergoreDataExtractor(given -> {
			handedIn.add(given);
			return new PageContents(List.of(), List.of());
		}, bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);
		sessions.open();

		tested.loadData();

		assertThat(handedIn).hasSize(1);
		assertThat(handedIn.getFirst()).containsSame(session);
	}

	@Test
	void handsNoSessionOnWhenTheHolderHoldsNone() {
		List<Optional<GameSession>> handedIn = new ArrayList<>();
		tested = new EvergoreDataExtractor(given -> {
			handedIn.add(given);
			return new PageContents(List.of(), List.of());
		}, bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		tested.loadData();

		assertThat(handedIn).containsExactly(Optional.empty());
	}

	@Test
	void parsedBankEntriesArePersistedViaRepository() {
		tested.loadData();

		assertThat(bankRepo.added).hasSize(1);
		assertThat(bankRepo.added.get(0).avatar()).isEqualTo("TestAvatar");
		assertThat(bankRepo.added.get(0).type()).isEqualTo(EINLAGERUNG);
	}

	@Test
	void parsedStorageEntriesArePersistedViaRepository() {
		tested.loadData();

		assertThat(storageRepo.added).hasSize(1);
		assertThat(storageRepo.added.get(0).avatar()).isEqualTo("TestAvatar");
		assertThat(storageRepo.added.get(0).name()).isEqualTo("Drachenhaut");
		assertThat(storageRepo.added.get(0).type()).isEqualTo(EINLAGERUNG);
	}

	// The healing case: a row is still visible in the scraped protocol but is missing from the
	// database (an earlier, buggy scrape dropped it), even though a newer row is already stored.
	@Test
	void ingestsAStillVisibleEntryOlderThanTheStoredMaxThatIsMissingFromTheDatabase() {
		Instant storedMaxTimestamp = LocalDateTime.of(2001, 12, 15, 13, 37).atZone(APP_ZONE).toInstant();
		BankEntry storedMaxEntry = new BankEntry(storedMaxTimestamp, "SomeoneElse", 100, EINLAGERUNG);
		bankRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		bankRepo.storedSince = List.of(storedMaxEntry);

		tested.loadData();

		assertThat(bankRepo.added).containsExactly(new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG));
	}

	@Test
	void doesNotDuplicateAnIdenticalAlreadyStoredRow() {
		BankEntry sameAsParsedEntry = new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG);
		bankRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		bankRepo.storedSince = List.of(sameAsParsedEntry);

		tested.loadData();

		assertThat(bankRepo.added).isEmpty();
	}

	@Test
	void doesNotDuplicateAnIdenticalAlreadyStoredStorageRow() {
		StorageEntry sameAsParsedEntry = new StorageEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 5, "Drachenhaut", 100, EINLAGERUNG);
		storageRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		storageRepo.storedSince = List.of(sameAsParsedEntry);

		tested.loadData();

		assertThat(storageRepo.added).isEmpty();
	}

	@Test
	void ingestsOnlyTheSurplusWhenAnIdenticalPairHasOneAlreadyStored() {
		tested = new EvergoreDataExtractor(new DuplicateBankLinePageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);
		BankEntry alreadyStored = new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG);
		bankRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		bankRepo.storedSince = List.of(alreadyStored);

		tested.loadData();

		assertThat(bankRepo.added).containsExactly(new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG));
	}

	// Two identical entries at the same minute are legitimate (occurrence counting, not set semantics).
	@Test
	void ingestsBothIdenticalScrapedRowsWhenNeitherIsStoredYet() {
		tested = new EvergoreDataExtractor(new DuplicateBankLinePageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		tested.loadData();

		assertThat(bankRepo.added)
				.containsExactly(new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG), new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG));
	}

	@Test // page source: newest entry first, as scraped
	void ingestsTheScrapedEntriesOldestFirst() {
		tested = new EvergoreDataExtractor(new NewestFirstPageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		tested.loadData();

		Instant newerTimestamp = LocalDateTime.of(2001, 12, 12, 13, 37).atZone(APP_ZONE).toInstant();
		assertThat(bankRepo.added)
				.containsExactly(new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG), new BankEntry(newerTimestamp, "TestAvatar", 100, EINLAGERUNG));
	}

	@Test // the dedup window must start at the OLDEST scraped timestamp, or older still-visible rows re-ingest forever
	void usesTheOldestScrapedTimestampAsTheDedupWindowBoundary() {
		tested = new EvergoreDataExtractor(new NewestFirstPageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);
		BankEntry olderAlreadyStored = new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG);
		bankRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		bankRepo.storedSince = List.of(olderAlreadyStored);

		tested.loadData();

		Instant newerTimestamp = LocalDateTime.of(2001, 12, 12, 13, 37).atZone(APP_ZONE).toInstant();
		assertThat(bankRepo.added).containsExactly(new BankEntry(newerTimestamp, "TestAvatar", 100, EINLAGERUNG));
	}

	@Test
	void keepsTheBlueprintMovementsTheReadFoundAsTheOnesTheGameShows() {
		tested = new EvergoreDataExtractor(new BlueprintPageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		tested.loadData();

		assertThat(shownMovements.shown).containsExactly(new StorageEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 1, "Kristall-Schwert (Plan)", 100, EINLAGERUNG));
	}

	@Test
	void keepsABlueprintMovementTheGameShowsThatIsAlreadyStored() {
		tested = new EvergoreDataExtractor(new BlueprintPageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);
		StorageEntry alreadyStored = new StorageEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 1, "Kristall-Schwert (Plan)", 100, EINLAGERUNG);
		storageRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		storageRepo.storedSince = List.of(alreadyStored);

		tested.loadData();

		assertThat(storageRepo.added).extracting(StorageEntry::name).containsExactly("Kristall-Schwert", "Drachenhaut");
		assertThat(shownMovements.shown).containsExactly(alreadyStored);
	}

	@Test
	void replacesTheShownBlueprintMovementsWithNoneWhenTheReadFoundNoBlueprint() {
		shownMovements.shown = List.of(new StorageEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 1, "Kristall-Schwert (Plan)", 100, EINLAGERUNG));

		tested.loadData();

		assertThat(shownMovements.shown).isEmpty();
	}

	@Test
	void remembersTheNewestMovementAlreadyStoredAsTheEndOfTheLegacyMovements() {
		Instant newest = Instant.parse("2026-01-01T11:00:00Z");
		storageRepo.latest = Map.of("Aurora", newest.minusSeconds(3600), "Boreas", newest);

		tested.loadData();

		assertThat(shownMovements.legacyUntil()).contains(newest);
	}

	@Test
	void remembersTheEpochWhenNoMovementIsStoredYet() {
		tested.loadData();

		assertThat(shownMovements.legacyUntil()).contains(Instant.EPOCH);
	}

	@Test
	void remembersTheBoundaryBeforeItStoresTheEntriesOfTheRead() {
		List<Boolean> rememberedWhenStoring = new ArrayList<>();
		storageRepo.onAdd = () -> rememberedWhenStoring.add(shownMovements.legacyUntil().isPresent());

		tested.loadData();

		assertThat(rememberedWhenStoring).containsExactly(true);
	}

	@Test
	void keepsTheFirstBoundaryWhenALaterReadFindsNewerMovementsStored() {
		storageRepo.latest = Map.of("Aurora", Instant.parse("2026-01-01T11:00:00Z"));
		tested.loadData();
		storageRepo.latest = Map.of("Aurora", Instant.parse("2026-01-02T11:00:00Z"));

		tested.loadData();

		assertThat(shownMovements.legacyUntil()).contains(Instant.parse("2026-01-01T11:00:00Z"));
	}

	@Test
	void remembersNoBoundaryWhenTheGameCannotBeRead() {
		tested = new EvergoreDataExtractor(handedIn -> {
			throw new IllegalStateException("the game cannot be reached");
		}, bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		catchThrowable(tested::loadData);

		assertThat(shownMovements.legacyUntil()).isEmpty();
	}

	@Test
	void leavesTheShownBlueprintMovementsAloneWhenTheGameCannotBeRead() {
		StorageEntry shown = new StorageEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 1, "Kristall-Schwert (Plan)", 100, EINLAGERUNG);
		shownMovements.shown = List.of(shown);
		tested = new EvergoreDataExtractor(handedIn -> {
			throw new IllegalStateException("the game cannot be reached");
		}, bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		catchThrowable(tested::loadData);

		assertThat(shownMovements.shown).containsExactly(shown);
	}

	@Test
	void leavesTheShownBlueprintMovementsAloneWhenTheStorageEntriesCannotBeStored() {
		StorageEntry shown = new StorageEntry(BOUNDARY_TIMESTAMP, "EarlierAvatar", 1, "Onyx-Hose (Plan)", 100, EINLAGERUNG);
		shownMovements.shown = List.of(shown);
		tested = new EvergoreDataExtractor(new BlueprintPageSource(), bankRepo, new RefusingStorageRepository(), shownMovements, atomicWrite, parser, sessions);

		catchThrowable(tested::loadData);

		assertThat(shownMovements.shown).containsExactly(shown);
	}

	@Test
	void readsAndComparesWithTheStoredRowsBeforeTheUnitOpens() {
		tested.loadData();

		List<String> beforeTheUnit = events.stream().takeWhile(event -> !event.equals("unit opens")).toList();
		assertThat(beforeTheUnit).containsExactly("bank getAllSince", "storage latestTimestampPerAvatar", "storage getAllSince");
	}

	@Test
	void doesAllItsWritesInsideTheUnitInTheOrderOfTheRun() {
		tested.loadData();

		List<String> inTheUnit = events.stream().dropWhile(event -> !event.equals("unit opens")).toList();
		assertThat(inTheUnit).containsExactly("unit opens", "bank add", "legacy boundary", "storage add", "shown replace", "unit closes");
	}

	@Test
	void throwsTheFailureOfTheUnitAsProtocolsNotStoredWithItsCauseAndWritesNothingElse() {
		IllegalStateException failure = new IllegalStateException("the ledgers cannot be saved");
		atomicWrite.failure = failure;

		Throwable thrown = catchThrowable(tested::loadData);

		assertThat(thrown).isInstanceOf(ProtocolsNotStored.class).hasCause(failure);
		assertThat(events).containsExactly("bank getAllSince", "storage latestTimestampPerAvatar", "storage getAllSince", "unit opens");
	}

	@Test
	void throwsTheFailureOfReadingTheStoredRowsAsProtocolsNotStoredWithItsCause() {
		IllegalStateException failure = new IllegalStateException("the stored rows cannot be read");
		bankRepo.readFailure = failure;

		Throwable thrown = catchThrowable(tested::loadData);

		assertThat(thrown).isInstanceOf(ProtocolsNotStored.class).hasCause(failure);
	}

	@Test
	void leavesTheFailureOfTheGameThatCannotBeReadAsItIs() {
		IllegalStateException failure = new IllegalStateException("the game cannot be reached");
		tested = new EvergoreDataExtractor(handedIn -> {
			throw failure;
		}, bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		Throwable thrown = catchThrowable(tested::loadData);

		assertThat(thrown).isSameAs(failure);
	}

	@Test
	void leavesTheFailureOfTheParseAsItIs() {
		IllegalStateException failure = new IllegalStateException("the protocols cannot be parsed");
		EntityParser refusing = new EntityParser(new EntryFactory(new LoggerSpy())) {
			@Override
			public List<Entry> parse(List<String> content) {
				throw failure;
			}
		};
		tested = new EvergoreDataExtractor(new FakePageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, refusing, sessions);

		Throwable thrown = catchThrowable(tested::loadData);

		assertThat(thrown).isSameAs(failure);
	}

	@Test
	void countsEveryRowItAddedToTheBankLedgerAndNoneToTheStorageLedger() {
		tested = new EvergoreDataExtractor(new DuplicateBankLinePageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		MovementsAdded added = tested.loadData();

		assertThat(added).isEqualTo(new MovementsAdded(2, 0));
	}

	@Test
	void countsNoRowAlreadyStoredAndTheRowsStillToStore() {
		BankEntry alreadyStored = new BankEntry(BOUNDARY_TIMESTAMP, "TestAvatar", 100, EINLAGERUNG);
		bankRepo.expectedSinceArgument = BOUNDARY_TIMESTAMP;
		bankRepo.storedSince = List.of(alreadyStored);

		MovementsAdded added = tested.loadData();

		assertThat(added).isEqualTo(new MovementsAdded(0, 1));
	}

	@Test
	void countsARowOfTheStorageLedgerWhateverItsQuantity() {
		tested = new EvergoreDataExtractor(new ManyOfOneItemPageSource(), bankRepo, storageRepo, shownMovements, atomicWrite, parser, sessions);

		MovementsAdded added = tested.loadData();

		assertThat(added).isEqualTo(new MovementsAdded(0, 1));
	}

	private static class RecordingAtomicWrite implements AtomicWrite {
		private final List<String> events;
		RuntimeException failure;

		RecordingAtomicWrite(List<String> events) {
			this.events = events;
		}

		@Override
		public void run(Runnable writes) {
			events.add("unit opens");
			if (failure != null) {
				throw failure;
			}
			writes.run();
			events.add("unit closes");
		}
	}

	private static class BlueprintPageSource implements PageSource {
		@Override
		public PageContents load(Optional<GameSession> handedIn) {
			return new PageContents(List.of("11.12.2001 13:37 TestAvatar Einlagerung", "1 Kristall-Schwert (Plan)", "1 Kristall-Schwert", "5 Drachenhaut"), List.of());
		}
	}

	private static class RefusingStorageRepository extends StorageRepositoryStub {
		@Override
		public void add(List<StorageEntry> newEntries) {
			throw new IllegalStateException("the storage entries cannot be stored");
		}
	}

	private static class CapturingShownBlueprintMovements implements ShownBlueprintMovements {
		List<StorageEntry> shown = List.of();
		private final List<String> events;
		private Optional<Instant> legacyUntil = Optional.empty();

		CapturingShownBlueprintMovements(List<String> events) {
			this.events = events;
		}

		@Override
		public List<StorageEntry> all() {
			return shown;
		}

		@Override
		public void replaceWith(List<StorageEntry> movements) {
			events.add("shown replace");
			shown = movements;
		}

		@Override
		public Optional<Instant> legacyUntil() {
			return legacyUntil;
		}

		@Override
		public void rememberLegacyUntil(Instant newestStored) {
			events.add("legacy boundary");
			if (legacyUntil.isEmpty()) {
				legacyUntil = Optional.of(newestStored);
			}
		}
	}

	private static class NewestFirstPageSource implements PageSource {
		@Override
		public PageContents load(Optional<GameSession> handedIn) {
			return new PageContents(List.of(), List.of("12.12.2001 13:37 TestAvatar Einzahlung", "100 Gold", "11.12.2001 13:37 TestAvatar Einzahlung", "100 Gold"));
		}
	}

	private static class FakePageSource implements PageSource {
		@Override
		public PageContents load(Optional<GameSession> handedIn) {
			return new PageContents(LAGER_LINES, BANK_LINES);
		}
	}

	private static class ManyOfOneItemPageSource implements PageSource {
		@Override
		public PageContents load(Optional<GameSession> handedIn) {
			return new PageContents(List.of("11.12.2001 13:37 TestAvatar Einlagerung", "500 Drachenhaut"), List.of());
		}
	}

	private static class DuplicateBankLinePageSource implements PageSource {
		@Override
		public PageContents load(Optional<GameSession> handedIn) {
			List<String> duplicatedBankLines = List.of("11.12.2001 13:37 TestAvatar Einlagerung", "100 Gold", "11.12.2001 13:37 TestAvatar Einlagerung", "100 Gold");
			return new PageContents(List.of(), duplicatedBankLines);
		}
	}

	private static class CapturingBankRepository extends BankRepositoryStub {
		final List<BankEntry> added = new ArrayList<>();
		Instant expectedSinceArgument;
		List<BankEntry> storedSince = List.of();
		RuntimeException readFailure;
		private final List<String> events;

		CapturingBankRepository(List<String> events) {
			this.events = events;
		}

		@Override
		public void add(List<BankEntry> newEntries) {
			events.add("bank add");
			added.addAll(newEntries);
		}

		// A mutant that passes the wrong argument (e.g. Instant.EPOCH) gets an empty result here,
		// which makes the dedup tests fail instead of silently passing.
		@Override
		public List<BankEntry> getAllSince(Instant timestampInclusive) {
			events.add("bank getAllSince");
			if (readFailure != null) {
				throw readFailure;
			}
			return timestampInclusive.equals(expectedSinceArgument) ? storedSince : List.of();
		}
	}

	private static class CapturingStorageRepository extends StorageRepositoryStub {
		final List<StorageEntry> added = new ArrayList<>();
		Instant expectedSinceArgument;
		List<StorageEntry> storedSince = List.of();
		Map<String, Instant> latest = Map.of();
		Runnable onAdd = () -> {};
		private final List<String> events;

		CapturingStorageRepository(List<String> events) {
			this.events = events;
		}

		@Override
		public void add(List<StorageEntry> newEntries) {
			events.add("storage add");
			onAdd.run();
			added.addAll(newEntries);
		}

		@Override
		public Map<String, Instant> latestTimestampPerAvatar() {
			events.add("storage latestTimestampPerAvatar");
			return latest;
		}

		// A mutant that passes the wrong argument (e.g. Instant.EPOCH) gets an empty result here,
		// which makes the dedup tests fail instead of silently passing.
		@Override
		public List<StorageEntry> getAllSince(Instant timestampInclusive) {
			events.add("storage getAllSince");
			return timestampInclusive.equals(expectedSinceArgument) ? storedSince : List.of();
		}
	}
}
