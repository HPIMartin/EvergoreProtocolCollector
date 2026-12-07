package dev.schoenberg.evergore.protocolParser.database.metaInformation;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformation;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationSnapshot;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.SqliteFile;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class MetaInformationDatabaseRepositoryTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/metaInformationRepositoryTest.sqlite";

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private SqliteDatabase database;

	@BeforeEach
	void openAFreshDatabase() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		database = SqliteDatabase.open(configurationFor(FRESH_DB_PATH), () -> {}, new LoggerSpy());
	}

	@AfterEach
	void closeTheDatabase() {
		database.close();
	}

	@Test
	void storesEveryEntryOfABatch() {
		MetaInformationDatabaseRepository repo = repositoryOnAFreshFile();

		repo.add(List.of(entry("first", 1), entry("second", 2)));

		assertThat(storedRowCount()).isEqualTo(2);
	}

	@Test
	void storesNoEntryOfABatchWhoseLastOneCannotBeWritten() {
		MetaInformationDatabaseRepository repo = repositoryOnAFreshFile();
		List<MetaInformation<Integer>> batch = List.of(entry("first", 1), entry("second", 2), unwritableEntry("third"));

		assertThatThrownBy(() -> repo.add(batch)).isInstanceOf(RuntimeException.class);

		assertThat(storedRowCount()).isZero();
	}

	@Test
	void keepsAnEarlierValueOfAKeyWhoseBatchCannotBeWritten() {
		MetaInformationDatabaseRepository repo = repositoryOnAFreshFile();
		repo.add(List.of(entry("first", 1)));
		List<MetaInformation<Integer>> batch = List.of(entry("first", 99), unwritableEntry("second"));

		assertThatThrownBy(() -> repo.add(batch)).isInstanceOf(RuntimeException.class);

		assertThat(repo.snapshot().get(new IntegerKey("first"))).contains(1);
	}

	@Test
	void snapshotLeavesNothingOpenOnceItReturns() {
		MetaInformationDatabaseRepository repo = repositoryOnAFreshFile();
		repo.add(List.of(entry("first", 1), entry("second", 2)));

		repo.snapshot();
		Throwable lockRefusal = catchThrowable(databaseFile::takeAndReleaseTheExclusiveLockWithoutWaiting);

		assertThat(lockRefusal).isNull();
	}

	@Test
	void keepsTheValueOfAKeyBuiltFromAnAvatarThatContinuesAfterANulCharacterApartFromTheAvatarBeforeIt() {
		MetaInformationDatabaseRepository repo = repositoryOnAFreshFile();
		repo.add(List.of(bankPlacement("Aurora", 1L)));

		repo.add(List.of(bankPlacement("Aurora\0", 2L)));
		MetaInformationSnapshot snapshot = repo.snapshot();

		assertThat(snapshot.get(MetaInformationKey.getBankPlacement("Aurora"))).contains(1L);
		assertThat(snapshot.get(MetaInformationKey.getBankPlacement("Aurora\0"))).contains(2L);
		assertThat(storedRowCount()).isEqualTo(2);
	}

	@Test
	void keepsTheValueOfAKeyBuiltFromAnAvatarWhoseNameHoldsASingleQuoteApartFromTheOthers() {
		MetaInformationDatabaseRepository repo = repositoryOnAFreshFile();
		repo.add(List.of(bankPlacement("Aurora", 1L)));

		repo.add(List.of(bankPlacement("O'Brien", 3L)));
		repo.add(List.of(bankPlacement("O'Brien", 4L)));
		MetaInformationSnapshot snapshot = repo.snapshot();

		assertThat(snapshot.get(MetaInformationKey.getBankPlacement("Aurora"))).contains(1L);
		assertThat(snapshot.get(MetaInformationKey.getBankPlacement("O'Brien"))).contains(4L);
		assertThat(storedRowCount()).isEqualTo(2);
	}

	private static MetaInformation<Long> bankPlacement(String avatar, long value) {
		return new MetaInformation<>(MetaInformationKey.getBankPlacement(avatar), value);
	}

	private static MetaInformation<Integer> entry(String id, int value) {
		return new MetaInformation<>(new IntegerKey(id), value);
	}

	private static MetaInformation<Integer> unwritableEntry(String id) {
		return new MetaInformation<>(new UnwritableKey(id), 0);
	}

	private static long storedRowCount() {
		return silentThrow(() -> {
			try (Connection con = DriverManager.getConnection("jdbc:sqlite:" + FRESH_DB_PATH); Statement statement = con.createStatement()) {
				try (ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + MetaInformationEntry.TABLE)) {
					rows.next();
					return rows.getLong(1);
				}
			}
		});
	}

	private MetaInformationDatabaseRepository repositoryOnAFreshFile() {
		return new MetaInformationDatabaseRepository(database);
	}

	private static Configuration configurationFor(String databasePath) {
		return new Configuration() {
			@Override
			public String getDatabasePath() {
				return databasePath;
			}
		};
	}

	private static class IntegerKey extends MetaInformationKey<Integer> {
		private IntegerKey(String id) {
			super(id);
		}

		@Override
		public String serialize(Integer value) {
			return String.valueOf(value);
		}

		@Override
		public Integer deserialize(String raw) {
			return Integer.valueOf(raw);
		}
	}

	private static class UnwritableKey extends IntegerKey {
		private UnwritableKey(String id) {
			super(id);
		}

		@Override
		public String serialize(Integer value) {
			throw new IllegalStateException("this key cannot be written");
		}
	}
}
