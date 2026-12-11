package dev.schoenberg.evergore.protocolParser.database;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.database.bank.BankDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.metaInformation.MetaInformationDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.storage.ShownBlueprintMovementDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.storage.StorageDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.EINLAGERUNG;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class SqliteAtomicWriteTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/sqliteAtomicWriteTest.sqlite";
	private static final Instant EARLIER = Instant.parse("2026-01-01T11:00:00Z");
	private static final Instant LATER = Instant.parse("2026-01-02T11:00:00Z");
	private static final BankEntry BANK_ROW = new BankEntry(LATER, "Aurora", 50, EINLAGERUNG);
	private static final StorageEntry STORAGE_ROW = new StorageEntry(LATER, "Aurora", 1, "Eisenbarren", 100, EINLAGERUNG);
	private static final StorageEntry SHOWN_BEFORE = new StorageEntry(EARLIER, "Aurora", 1, "Kristall-Schwert (Plan)", 100, EINLAGERUNG);
	private static final StorageEntry SHOWN_AFTER = new StorageEntry(LATER, "Boreas", 1, "Onyx-Hose (Plan)", 100, EINLAGERUNG);

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;
	private BankDatabaseRepository bank;
	private StorageDatabaseRepository storage;
	private ShownBlueprintMovementDatabaseRepository shown;
	private SqliteAtomicWrite tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = SqliteDatabase.open(configurationFor(FRESH_DB_PATH), () -> {}, new LoggerSpy());
		bank = new BankDatabaseRepository(database);
		storage = new StorageDatabaseRepository(database);
		shown = new ShownBlueprintMovementDatabaseRepository(database, new MetaInformationDatabaseRepository(database));
		shown.replaceWith(List.of(SHOWN_BEFORE));
		tested = new SqliteAtomicWrite(database);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void storesTheBatchesOfBothLedgersAndTheShownMovementsWithOneCommit() {
		int commits = databaseFile.commitsDuring(() -> tested.run(() -> {
			bank.add(List.of(BANK_ROW));
			shown.rememberLegacyUntil(EARLIER);
			storage.add(List.of(STORAGE_ROW));
			shown.replaceWith(List.of(SHOWN_AFTER));
		}));

		List<BankEntry> storedBank = bank.getAllSince(Instant.EPOCH);
		List<StorageEntry> storedStorage = storage.getAllSince(Instant.EPOCH);
		List<StorageEntry> shownMovements = shown.all();
		Optional<Instant> legacyUntil = shown.legacyUntil();
		assertThat(commits).isEqualTo(1);
		assertThat(storedBank).containsExactly(BANK_ROW);
		assertThat(storedStorage).containsExactly(STORAGE_ROW);
		assertThat(shownMovements).containsExactly(SHOWN_AFTER);
		assertThat(legacyUntil).contains(EARLIER);
	}

	@Test
	void aFailureAfterTheStorageWriteStoresNothingAndPassesOutUnchanged() {
		IllegalStateException failure = new IllegalStateException("the shown movements cannot be replaced");

		Throwable thrown = catchThrowable(() -> tested.run(() -> {
			bank.add(List.of(BANK_ROW));
			shown.rememberLegacyUntil(EARLIER);
			storage.add(List.of(STORAGE_ROW));
			shown.replaceWith(List.of(SHOWN_AFTER));
			throw failure;
		}));

		List<BankEntry> storedBank = bank.getAllSince(Instant.EPOCH);
		List<StorageEntry> storedStorage = storage.getAllSince(Instant.EPOCH);
		List<StorageEntry> shownMovements = shown.all();
		Optional<Instant> legacyUntil = shown.legacyUntil();
		assertThat(thrown).isSameAs(failure);
		assertThat(storedBank).isEmpty();
		assertThat(storedStorage).isEmpty();
		assertThat(shownMovements).containsExactly(SHOWN_BEFORE);
		assertThat(legacyUntil).isEmpty();
	}

	@Test
	void aTransactionInsideAnotherOneFailsAgainOnceTheUnitHasRun() {
		tested.run(() -> {});

		Throwable nested = catchThrowable(() -> database.inTransaction(() -> database.inTransaction(() -> null)));

		assertThat(nested).hasStackTraceContaining("cannot start a transaction within a transaction");
	}

	@Test
	void aTransactionInsideAnotherOneFailsAgainOnceAUnitHasFailed() {
		catchThrowable(() -> tested.run(() -> {
			throw new IllegalStateException("fails");
		}));

		Throwable nested = catchThrowable(() -> database.inTransaction(() -> database.inTransaction(() -> null)));

		assertThat(nested).hasStackTraceContaining("cannot start a transaction within a transaction");
	}

	@Test
	void aUnitInsideAnotherOneJoinsItAndLeavesItJoinable() {
		tested.run(() -> {
			tested.run(() -> {});
			bank.add(List.of(BANK_ROW));
		});

		List<BankEntry> storedBank = bank.getAllSince(Instant.EPOCH);
		assertThat(storedBank).containsExactly(BANK_ROW);
	}

	private static Configuration configurationFor(String databasePath) {
		return new Configuration() {
			@Override
			public String getDatabasePath() {
				return databasePath;
			}
		};
	}
}
