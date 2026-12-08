package dev.schoenberg.evergore.protocolParser.database.storage;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.SqliteFile;
import dev.schoenberg.evergore.protocolParser.database.metaInformation.MetaInformationDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.EINLAGERUNG;
import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.ENTNAHME;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLegacyMovementsUntil;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ShownBlueprintMovementDatabaseRepositoryTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/shownBlueprintMovementRepositoryTest.sqlite";
	private static final String ROW = "at_epoch_millis || '|' || avatar || '|' || quantity || '|' || item || '|' || quality || '|' || type";
	private static final Instant TAKEN = Instant.parse("2026-01-01T11:00:00.123Z");
	private static final Instant PUT = Instant.parse("2026-01-02T11:00:00Z");

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;
	private MetaInformationDatabaseRepository meta;
	private ShownBlueprintMovementDatabaseRepository tested;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = SqliteDatabase.open(configurationFor(FRESH_DB_PATH), () -> {}, new LoggerSpy());
		meta = new MetaInformationDatabaseRepository(database);
		tested = new ShownBlueprintMovementDatabaseRepository(database, meta);
	}

	@Test
	void remembersNoLegacyBoundaryBeforeOneWasGiven() {
		Optional<Instant> legacyUntil = tested.legacyUntil();

		assertThat(legacyUntil).isEmpty();
	}

	@Test
	void givesBackTheLegacyBoundaryItWasGivenToTheMillisecond() {
		tested.rememberLegacyUntil(TAKEN);

		Optional<Instant> legacyUntil = tested.legacyUntil();

		assertThat(legacyUntil).contains(TAKEN);
	}

	@Test
	void keepsTheFirstLegacyBoundaryWhenGivenAnotherOne() {
		tested.rememberLegacyUntil(TAKEN);
		tested.rememberLegacyUntil(PUT);

		Optional<Instant> legacyUntil = tested.legacyUntil();

		assertThat(legacyUntil).contains(TAKEN);
	}

	@Test
	void keepsTheLegacyBoundaryAsARowOfTheMetaStore() {
		tested.rememberLegacyUntil(TAKEN);

		Optional<Instant> inTheMetaStore = meta.snapshot().get(getLegacyMovementsUntil());

		assertThat(inTheMetaStore).contains(TAKEN);
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void showsNoMovementBeforeAnyWasStored() {
		List<StorageEntry> shown = tested.all();

		assertThat(shown).isEmpty();
	}

	@Test
	void storesEachMovementWithItsInstantAvatarQuantityItemQualityAndTheGermanTypeTheLedgersUse() {
		StorageEntry taken = new StorageEntry(TAKEN, "Aurora", 2, "Kristall-Schwert (Plan)", 100, ENTNAHME);
		StorageEntry put = new StorageEntry(PUT, "Boreas", 1, "Onyx-Hose (Plan)", 80, EINLAGERUNG);

		tested.replaceWith(List.of(taken, put));

		assertThat(databaseFile.committedTexts("shown_blueprint_movement", ROW))
				.containsExactlyInAnyOrder(TAKEN.toEpochMilli() + "|Aurora|2|Kristall-Schwert (Plan)|100|Entnahme",
						PUT.toEpochMilli() + "|Boreas|1|Onyx-Hose (Plan)|80|Einlagerung");
	}

	@Test
	void givesBackTheMovementsItWasGiven() {
		StorageEntry taken = new StorageEntry(TAKEN, "Aurora", 2, "Kristall-Schwert (Plan)", 100, ENTNAHME);
		StorageEntry put = new StorageEntry(PUT, "Boreas", 1, "Onyx-Hose (Plan)", 80, EINLAGERUNG);
		tested.replaceWith(List.of(taken, put));

		List<StorageEntry> shown = tested.all();

		assertThat(shown).containsExactlyInAnyOrder(taken, put);
	}

	@Test
	void keepsTwoIdenticalMovementsAsTwo() {
		StorageEntry taken = new StorageEntry(TAKEN, "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME);
		tested.replaceWith(List.of(taken, taken));

		List<StorageEntry> shown = tested.all();

		assertThat(shown).containsExactly(taken, taken);
	}

	@Test
	void replacesTheMovementsShownBeforeWithThoseItIsGivenNext() {
		StorageEntry before = new StorageEntry(TAKEN, "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME);
		StorageEntry after = new StorageEntry(PUT, "Boreas", 1, "Onyx-Hose (Plan)", 100, ENTNAHME);
		tested.replaceWith(List.of(before));
		tested.replaceWith(List.of(after));

		List<StorageEntry> shown = tested.all();

		assertThat(shown).containsExactly(after);
	}

	@Test
	void replacingWithNothingEmptiesTheMovementsShown() {
		tested.replaceWith(List.of(new StorageEntry(TAKEN, "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME)));
		tested.replaceWith(List.of());

		List<StorageEntry> shown = tested.all();

		assertThat(shown).isEmpty();
	}

	@Test
	void storesTheNameOfAMovementVerbatimWhateverCharactersItHolds() {
		StorageEntry odd = new StorageEntry(TAKEN, "Au'ro\u0000ra", 1, "Kristall'-\"Schwert\u0000 (Plan)", 100, ENTNAHME);
		tested.replaceWith(List.of(odd));

		List<StorageEntry> shown = tested.all();

		assertThat(shown).containsExactly(odd);
	}

	@Test
	void replacesTheMovementsInOneCommit() {
		StorageEntry first = new StorageEntry(TAKEN, "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME);
		StorageEntry second = new StorageEntry(PUT, "Boreas", 1, "Onyx-Hose (Plan)", 100, ENTNAHME);
		tested.replaceWith(List.of(first));

		int commits = databaseFile.commitsDuring(() -> tested.replaceWith(List.of(first, second)));

		assertThat(commits).isEqualTo(1);
	}

	@Test
	void aRefusedMovementLeavesTheMovementsShownBeforeAsTheyWere() {
		StorageEntry before = new StorageEntry(TAKEN, "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME);
		tested.replaceWith(List.of(before));
		StorageEntry accepted = new StorageEntry(PUT, "Boreas", 1, "Onyx-Hose (Plan)", 100, ENTNAHME);
		StorageEntry refused = new StorageEntry(PUT, null, 1, "Onyx-Hose (Plan)", 100, ENTNAHME);

		Throwable refusal = catchThrowable(() -> tested.replaceWith(List.of(accepted, refused)));

		List<StorageEntry> shown = tested.all();

		assertThat(refusal).isNotNull();
		assertThat(shown).containsExactly(before);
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
