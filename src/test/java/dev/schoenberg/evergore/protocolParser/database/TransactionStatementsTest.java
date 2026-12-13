package dev.schoenberg.evergore.protocolParser.database;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.List;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.support.DatabaseConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.database.metaInformation.MetaInformationEntry;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.InstanceOfAssertFactories.THROWABLE;

class TransactionStatementsTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/transactionStatementsTest.sqlite";

	private final SqliteFile databaseFile = new SqliteFile(FRESH_DB_PATH);
	private ObservedConnectionSource pool;
	private SqliteDatabase tested;

	@BeforeEach
	void openAFreshDatabaseOnAnObservedPool() {
		silentThrow(() -> Files.deleteIfExists(Paths.get(FRESH_DB_PATH)));
		SqliteDatabase.open(configurationFor(FRESH_DB_PATH), () -> {}, new LoggerSpy()).close();
		pool = silentThrow(() -> new ObservedConnectionSource("jdbc:sqlite:" + FRESH_DB_PATH));
		tested = new SqliteDatabase(pool);
	}

	@AfterEach
	void closeTheDatabase() {
		tested.close();
	}

	@Test
	void transactionsLeaveNoStatementOpenOnTheirConnection() {
		tested.inTransaction(() -> null);
		catchThrowable(() -> tested.inTransaction(() -> {
			throw new IllegalStateException("work failed");
		}));
		tested.inOneTransaction(() -> {
			tested.inTransaction(() -> null);
			tested.inTransaction(() -> null);
		});
		int open = pool.openStatements();

		assertThat(open).isZero();
	}

	@Test
	void aConnectionWhoseRollbackFailsIsClosedAndLeavesThePool() {
		pool.failTheNext("ROLLBACK", new SQLException("disk I/O error"));

		catchThrowable(() -> tested.inTransaction(() -> {
			throw new IllegalStateException("work failed");
		}));
		int closedConnections = pool.closedConnections();
		int connectionsManaged = pool.getCurrentConnectionsManaged();
		int injected = pool.injectionsFired();

		assertThat(injected).isEqualTo(1);
		assertThat(closedConnections).isEqualTo(1);
		assertThat(connectionsManaged).isZero();
	}

	@Test
	void aConnectionWhoseRollbackFailsLeavesNoWriteLockBehind() {
		pool.failTheNext("ROLLBACK", new SQLException("disk I/O error"));

		catchThrowable(() -> tested.inTransaction(() -> {
			throw new IllegalStateException("work failed");
		}));
		Throwable leftOpen = catchThrowable(databaseFile::takeAndReleaseTheExclusiveLockWithoutWaiting);
		int injected = pool.injectionsFired();

		assertThat(injected).isEqualTo(1);
		assertThat(leftOpen).isNull();
	}

	@Test
	void theTransactionAfterAFailedRollbackSucceeds() {
		pool.failTheNext("ROLLBACK", new SQLException("disk I/O error"));
		catchThrowable(() -> tested.inTransaction(() -> {
			throw new IllegalStateException("work failed");
		}));

		Throwable laterFailure = catchThrowable(() -> tested.inTransaction(() -> "stored"));
		int injected = pool.injectionsFired();

		assertThat(injected).isEqualTo(1);
		assertThat(laterFailure).isNull();
	}

	@Test
	void aRollbackThatThrowsUncheckedKeepsTheWorksFailureAndRetiresTheConnection() {
		pool.failTheNext("ROLLBACK", new IllegalStateException("boom"));

		Throwable failure = catchThrowable(() -> tested.inTransaction(() -> {
			throw new IllegalStateException("work failed");
		}));
		Throwable[] attached = failure.getSuppressed();
		int closedConnections = pool.closedConnections();
		int connectionsManaged = pool.getCurrentConnectionsManaged();
		int injected = pool.injectionsFired();

		assertThat(injected).isEqualTo(1);
		assertThat(failure).hasMessage("work failed");
		assertThat(attached).singleElement(THROWABLE).isInstanceOf(IllegalStateException.class).hasMessage("boom");
		assertThat(closedConnections).isEqualTo(1);
		assertThat(connectionsManaged).isZero();
	}

	@Test
	void aFailedRollbackInAJoinedUnitRetiresItsConnectionAndStoresNothing() {
		Dao<MetaInformationEntry, String> meta = tested.dao(MetaInformationEntry.class);
		pool.failTheNext("ROLLBACK", new SQLException("disk I/O error"));

		catchThrowable(() -> tested.inOneTransaction(() -> {
			tested.inTransaction(() -> meta.create(new MetaInformationEntry("first", "1")));
			throw new IllegalStateException("work failed");
		}));
		int connectionsManaged = pool.getCurrentConnectionsManaged();
		int injected = pool.injectionsFired();
		List<Integer> committed = databaseFile.committedValues(MetaInformationEntry.TABLE, "value");
		Throwable laterFailure = catchThrowable(() -> tested.inTransaction(() -> "stored"));

		assertThat(injected).isEqualTo(1);
		assertThat(connectionsManaged).isZero();
		assertThat(committed).isEmpty();
		assertThat(laterFailure).isNull();
	}

	@Test
	void aFailedCommitFailsTheCallLeavesNoTransactionAndStoresNothing() {
		Dao<MetaInformationEntry, String> meta = tested.dao(MetaInformationEntry.class);
		pool.failTheNext("COMMIT", new SQLException("disk I/O error"));

		Throwable failure = catchThrowable(() -> tested.inTransaction(() -> meta.create(new MetaInformationEntry("first", "1"))));
		Throwable leftOpen = catchThrowable(databaseFile::takeAndReleaseTheExclusiveLockWithoutWaiting);
		List<Integer> committed = databaseFile.committedValues(MetaInformationEntry.TABLE, "value");
		int open = pool.openStatements();
		int injected = pool.injectionsFired();

		assertThat(injected).isEqualTo(1);
		assertThat(failure).hasStackTraceContaining("disk I/O error");
		assertThat(leftOpen).isNull();
		assertThat(committed).isEmpty();
		assertThat(open).isZero();
	}

	@Test
	void theTransactionAfterAFailedCommitSucceeds() {
		pool.failTheNext("COMMIT", new SQLException("disk I/O error"));
		catchThrowable(() -> tested.inTransaction(() -> null));

		Throwable laterFailure = catchThrowable(() -> tested.inTransaction(() -> "stored"));
		int injected = pool.injectionsFired();

		assertThat(injected).isEqualTo(1);
		assertThat(laterFailure).isNull();
	}

	@Test
	void aFailedBeginFailsTheCallBeforeTheWorkAndHandsItsConnectionBack() {
		Dao<MetaInformationEntry, String> meta = tested.dao(MetaInformationEntry.class);
		pool.failTheNext("BEGIN IMMEDIATE", new SQLException("disk I/O error"));

		Throwable failure = catchThrowable(() -> tested.inTransaction(() -> meta.create(new MetaInformationEntry("first", "1"))));
		DatabaseConnection leftOnTheThread = pool.getSpecialConnection(null);
		int connectionsFree = pool.getCurrentConnectionsFree();
		List<Integer> committed = databaseFile.committedValues(MetaInformationEntry.TABLE, "value");
		int open = pool.openStatements();
		int injected = pool.injectionsFired();
		Throwable laterFailure = catchThrowable(() -> tested.inTransaction(() -> "stored"));

		assertThat(injected).isEqualTo(1);
		assertThat(failure).hasStackTraceContaining("disk I/O error");
		assertThat(leftOnTheThread).isNull();
		assertThat(connectionsFree).isEqualTo(1);
		assertThat(committed).isEmpty();
		assertThat(open).isZero();
		assertThat(laterFailure).isNull();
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
