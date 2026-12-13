package dev.schoenberg.evergore.protocolParser.database;

import java.nio.file.Files;
import java.nio.file.Paths;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class TransactionStatementsTest {
	private static final String FRESH_DB_PATH = "build/tmp/test/transactionStatementsTest.sqlite";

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

	private static Configuration configurationFor(String databasePath) {
		return new Configuration() {
			@Override
			public String getDatabasePath() {
				return databasePath;
			}
		};
	}
}
