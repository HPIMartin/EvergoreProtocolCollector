package dev.schoenberg.evergore.protocolParser.database;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class DatabaseMigrationTest {
	private static final String RIGHT_TO_LEFT_OVERRIDE = String.valueOf((char) 0x202e);
	private static final Path DB = Paths.get("build/tmp/test/migrationTest.sqlite");

	private static final String LAX_BANK = "CREATE TABLE `bankEntries` (`id` VARCHAR , `timeStamp` VARCHAR , `avatar` VARCHAR , `amount` INTEGER , `type` VARCHAR , PRIMARY KEY (`id`) )";
	private static final String LAX_STORAGE = "CREATE TABLE `storageEntries` (`id` VARCHAR , `timeStamp` VARCHAR , `avatar` VARCHAR , `quantity` INTEGER , `name` VARCHAR , `quality` INTEGER , `type` VARCHAR , PRIMARY KEY (`id`) )";
	private static final String LAX_META = "CREATE TABLE `metaInformation` (`key` VARCHAR , `value` VARCHAR , PRIMARY KEY (`key`) )";

	private static final String STOCK_HOLDING_COLUMNS = "reading_id, storage, item, quality, variant, quantity";
	private static final List<String> STOCK_HOLDING_VALUES = List.of("1", "'STADTLAGER'", "'Zwirn'", "100", "''", "1084");

	private static final String RESTOCK_THRESHOLD_COLUMNS = "item, quality, variant, threshold";
	private static final List<String> RESTOCK_THRESHOLD_VALUES = List.of("'Zwirn'", "100", "''", "550");

	private final LoggerSpy logger = new LoggerSpy();

	@BeforeEach
	void deleteStaleDatabase() {
		silentThrow(() -> {
			Files.createDirectories(DB.getParent());
			Files.deleteIfExists(DB);
		});
	}

	@Test
	void createsEveryTableOnAnEmptyDatabase() {
		migrate();

		assertThat(tableNames()).contains("account", "bankEntries", "storageEntries", "metaInformation");
	}

	@Test
	void createsTheUsageRecordTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('usage_record') ORDER BY cid", 2);

		assertThat(columns).containsExactly("id|INTEGER|", "account_key|VARCHAR|", "at_epoch_millis|INTEGER|", "what|VARCHAR|", "detail|VARCHAR|");
	}

	@Test
	void anEmptyDatabaseRefusesAUsageRecordWithoutItsAccountItsTimeOrWhatItRecords() {
		migrate();

		assertRejectsNullInEveryColumn("usage_record", "account_key, at_epoch_millis, what", List.of("'aurora'", "1", "'LOGIN'"));
	}

	@Test
	void anEmptyDatabaseTakesAUsageRecordOfEveryListedKindAndRefusesAnyOther() {
		migrate();
		List<String> kinds = List
				.of("LOGIN", "PAGE_LOAD", "LOGOUT", "VIEW_OVERVIEW", "VIEW_BANK", "VIEW_STORAGE", "VIEW_EXPLANATION", "VIEW_ADMIN", "VIEW_PASSWORD_CHANGE", "VIEW_NONE",
						"VIEW_STOCK", "VIEW_THRESHOLDS", "LAST_COLUMN_SWITCH", "OVERVIEW_SORT", "LEDGER_SORT", "LEDGER_PAGE", "NOTICE_UNDERSTOOD");
		kinds.forEach(kind -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('aurora', 1, '" + kind + "')"));

		assertThatThrownBy(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('aurora', 1, 'VIEW_CASTLE')"))
				.hasMessageContaining("CHECK constraint failed");
		assertThat(dump("SELECT COUNT(*) FROM usage_record", 1)).containsExactly(kinds.size() + "|");
	}

	@Test
	void anEmptyDatabaseTakesAUsageRecordOfEveryKindTheServiceKnows() {
		migrate();
		List<UsageKind> kinds = List.of(UsageKind.values());

		List<Throwable> refusals = kinds
				.stream()
				.map(kind -> catchThrowable(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('aurora', 1, '" + kind.name() + "')")))
				.filter(Objects::nonNull)
				.toList();

		List<String> count = dump("SELECT COUNT(*) FROM usage_record", 1);
		assertThat(refusals).isEmpty();
		assertThat(count).containsExactly(kinds.size() + "|");
	}

	@Test
	void createsTheShownBlueprintMovementTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('shown_blueprint_movement') ORDER BY cid", 2);

		assertThat(columns)
				.containsExactly("id|INTEGER|", "at_epoch_millis|INTEGER|", "avatar|VARCHAR|", "quantity|INTEGER|", "item|VARCHAR|", "quality|INTEGER|", "type|VARCHAR|");
	}

	@Test
	void anEmptyDatabaseRefusesAShownBlueprintMovementWithoutAnyOfItsColumns() {
		migrate();

		assertRejectsNullInEveryColumn("shown_blueprint_movement", "at_epoch_millis, avatar, quantity, item, quality, type",
				List.of("1", "'Aurora'", "1", "'Kristall-Schwert (Plan)'", "100", "'Entnahme'"));
	}

	@Test
	void anEmptyDatabaseTakesAShownBlueprintMovementOfEveryStoredTransferTypeAndRefusesAnyOther() {
		migrate();
		List<String> types = List.of("Einlagerung", "Entnahme");
		types.forEach(type -> execute(shownBlueprintMovementOfType(type)));

		Throwable refusal = catchThrowable(() -> execute(shownBlueprintMovementOfType("AUSLAGERUNG")));
		List<String> count = dump("SELECT COUNT(*) FROM shown_blueprint_movement", 1);

		assertThat(refusal).hasMessageContaining("CHECK constraint failed");
		assertThat(count).containsExactly(types.size() + "|");
	}

	@Test
	void createsTheStockReadingTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('stock_reading') ORDER BY cid", 2);

		assertThat(columns).containsExactly("id|INTEGER|", "read_at_epoch_millis|INTEGER|", "gildenkasse_gold|INTEGER|");
	}

	@Test
	void createsTheStockHoldingTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('stock_holding') ORDER BY cid", 2);

		assertThat(columns).containsExactly("id|INTEGER|", "reading_id|INTEGER|", "storage|VARCHAR|", "item|VARCHAR|", "quality|INTEGER|", "variant|VARCHAR|", "quantity|INTEGER|");
	}

	@Test
	void anEmptyDatabaseRefusesAStockReadingWithoutItsInstantOrItsGold() {
		migrate();

		assertRejectsNullInEveryColumn("stock_reading", "read_at_epoch_millis, gildenkasse_gold", List.of("1", "124009471"));
	}

	@Test
	void anEmptyDatabaseRefusesAStockHoldingWithoutAnyOfItsColumns() {
		migrate();
		execute(stockReadingAt("1"));

		assertRejectsNullInEveryColumn("stock_holding", STOCK_HOLDING_COLUMNS, STOCK_HOLDING_VALUES);
	}

	@Test
	void anEmptyDatabaseTakesAnEmptyGildenkasse() {
		migrate();
		execute("INSERT INTO stock_reading (read_at_epoch_millis, gildenkasse_gold) VALUES (1, 0)");

		List<String> count = dump("SELECT COUNT(*) FROM stock_reading", 1);

		assertThat(count).containsExactly("1|");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = {"storage|'KELLER'", "variant|'+2'", "quality|-2", "quantity|0", "quantity|-3"})
	void anEmptyDatabaseRefusesAStockHoldingThatBreaksOneOfItsChecks(String column, String value) {
		migrate();
		execute(stockReadingAt("1"));
		String insert = stockHoldingInsertWith(column, value);

		Throwable thrown = catchThrowable(() -> execute(insert));

		assertThat(thrown).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anEmptyDatabaseRefusesAGildenkasseBelowNothing() {
		migrate();

		Throwable thrown = catchThrowable(() -> execute("INSERT INTO stock_reading (read_at_epoch_millis, gildenkasse_gold) VALUES (1, -1)"));

		assertThat(thrown).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anEmptyDatabaseTakesAStockHoldingOfEachStorageEachVariantAndNoQualityApartFromQualityZero() {
		migrate();
		execute(stockReadingAt("1"));
		execute(stockHoldingInsertWith("item", "'Zwirn'"));
		execute(stockHoldingInsertWith("storage", "'GILDENLAGER'"));
		execute(stockHoldingInsertWith("variant", "'+1'"));
		execute(stockHoldingInsertWith("quality", "0"));
		execute(stockHoldingInsertWith("quality", "-1"));

		List<String> count = dump("SELECT COUNT(*) FROM stock_holding", 1);

		assertThat(count).containsExactly("5|");
	}

	@Test
	void anEmptyDatabaseRefusesASecondStockReadingAtOneInstant() {
		migrate();
		execute(stockReadingAt("1"));

		Throwable thrown = catchThrowable(() -> execute(stockReadingAt("1")));

		assertThat(thrown).hasMessageContaining("UNIQUE constraint failed");
	}

	@Test
	void anEmptyDatabaseRefusesAHoldingTwiceInOneReadingButTakesItInAnother() {
		migrate();
		execute(stockReadingAt("1"));
		execute(stockReadingAt("2"));
		execute(stockHoldingInsertWith("reading_id", "1"));

		Throwable thrown = catchThrowable(() -> execute(stockHoldingInsertWith("reading_id", "1")));
		execute(stockHoldingInsertWith("reading_id", "2"));

		assertThat(thrown).hasMessageContaining("UNIQUE constraint failed");
		assertThat(dump("SELECT reading_id FROM stock_holding ORDER BY reading_id", 1)).containsExactly("1|", "2|");
	}

	@Test
	void createsTheRestockThresholdTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('restock_threshold') ORDER BY cid", 2);

		assertThat(columns).containsExactly("id|INTEGER|", "item|VARCHAR|", "quality|INTEGER|", "variant|VARCHAR|", "threshold|INTEGER|");
	}

	@Test
	void anEmptyDatabaseRefusesARestockThresholdWithoutAnyOfItsColumns() {
		migrate();

		assertRejectsNullInEveryColumn("restock_threshold", RESTOCK_THRESHOLD_COLUMNS, RESTOCK_THRESHOLD_VALUES);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = {"variant|'+2'", "quality|-2", "threshold|0", "threshold|-3", "threshold|1000001"})
	void anEmptyDatabaseRefusesARestockThresholdThatBreaksOneOfItsChecks(String column, String value) {
		migrate();
		String insert = restockThresholdInsertWith(column, value);

		Throwable thrown = catchThrowable(() -> execute(insert));

		assertThat(thrown).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anEmptyDatabaseTakesARestockThresholdOfOneAndOfAMillion() {
		migrate();
		execute("INSERT INTO restock_threshold (item, quality, variant, threshold) VALUES ('Zwirn', 100, '', 1)");
		execute("INSERT INTO restock_threshold (item, quality, variant, threshold) VALUES ('Eisen', 100, '', 1000000)");

		List<String> thresholds = dump("SELECT threshold FROM restock_threshold ORDER BY threshold", 1);

		assertThat(thresholds).containsExactly("1|", "1000000|");
	}

	@Test
	void anEmptyDatabaseTakesARestockThresholdOfEachVariantAndNoQualityApartFromQualityZero() {
		migrate();
		execute(restockThresholdInsertWith("item", "'Zwirn'"));
		execute(restockThresholdInsertWith("variant", "'+1'"));
		execute(restockThresholdInsertWith("quality", "0"));
		execute(restockThresholdInsertWith("quality", "-1"));

		List<String> count = dump("SELECT COUNT(*) FROM restock_threshold", 1);

		assertThat(count).containsExactly("4|");
	}

	@Test
	void anEmptyDatabaseRefusesASecondRestockThresholdForOneItemQualityAndVariant() {
		migrate();
		execute(restockThresholdInsertWith("threshold", "5"));

		Throwable thrown = catchThrowable(() -> execute(restockThresholdInsertWith("threshold", "6")));

		assertThat(thrown).hasMessageContaining("UNIQUE constraint failed");
	}

	@Test
	void anEmptyDatabaseRefusesANullInEveryLedgerColumn() {
		migrate();

		assertRejectsNullInEveryColumn("bankEntries", "id, timeStamp, avatar, amount, type", List.of("'x'", "'2024-06-01 13:37:00.000000'", "'Aurora'", "1", "'EINLAGERUNG'"));
		assertRejectsNullInEveryColumn("storageEntries", "id, timeStamp, avatar, quantity, name, quality, type",
				List.of("'x'", "'2024-06-01 13:37:00.000000'", "'Aurora'", "1", "'Drachenhaut'", "80", "'EINLAGERUNG'"));
		assertRejectsNullInEveryColumn("metaInformation", "key, value", List.of("'k'", "'v'"));
	}

	@Test
	void anExistingDatabaseKeepsEveryRowThroughTheMigration() {
		createLaxSchema();
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");
		execute("INSERT INTO storageEntries VALUES ('s', '2024-06-02 08:00:00.000000', 'Boreas', 3, 'Drachenhaut', 80, 'AUSLAGERUNG')");
		execute("INSERT INTO metaInformation VALUES ('lastUpdated', '2024-06-02 09:00:00')");
		List<String> before = allRows();

		migrate();

		assertThat(allRows()).isEqualTo(before);
	}

	@Test
	void anExistingDatabaseKeepsEveryAccountWithItsRoleThroughTheMigration() {
		migrateTo("8");
		execute("INSERT INTO account (id, avatar, name_key, password_hash, password_state, role, last_login_epoch_millis) VALUES ('id-1', 'Aurora', 'aurora', 'hash-1', 'CHOSEN', 'ADMIN', 1700000000000)");
		execute("INSERT INTO account (id, avatar, name_key, password_hash, password_state, role, last_login_epoch_millis) VALUES ('id-2', 'Boreas', 'boreas', 'hash-2', 'ISSUED', 'MEMBER', NULL)");
		List<String> before = accountRows();

		migrate();

		List<String> after = accountRows();
		assertThat(after).isEqualTo(before);
	}

	@Test
	void anExistingDatabaseTakesTheTraderRoleAfterTheMigration() {
		migrateTo("8");
		migrate();

		Throwable taking = catchThrowable(
				() -> execute("INSERT INTO account (id, avatar, name_key, password_hash, password_state, role) VALUES ('id-1', 'Aurora', 'aurora', 'hash-1', 'CHOSEN', 'TRADER')"));

		List<String> storedRoles = dump("SELECT role FROM account", 1);
		assertThat(taking).isNull();
		assertThat(storedRoles).containsExactly("TRADER|");
	}

	@Test
	void anExistingDatabaseStillRefusesAnyOtherRoleAfterTheMigration() {
		migrateTo("8");
		migrate();

		Throwable refusal = catchThrowable(
				() -> execute("INSERT INTO account (id, avatar, name_key, password_hash, password_state, role) VALUES ('id-2', 'Boreas', 'boreas', 'hash-2', 'CHOSEN', 'OWNER')"));

		List<String> storedRoles = dump("SELECT role FROM account", 1);
		assertThat(refusal).hasMessageContaining("CHECK constraint failed");
		assertThat(storedRoles).isEmpty();
	}

	@Test
	void anExistingDatabaseKeepsEveryUsageRecordAfterTheMigration() {
		migrateTo("9");
		execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what, detail) VALUES (7, 'aurora', 1700000000000, 'VIEW_BANK', 'Aurora')");
		execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what, detail) VALUES (9, 'boreas', 1700000001000, 'LOGIN', NULL)");
		String rows = "SELECT id, account_key, at_epoch_millis, what, detail FROM usage_record ORDER BY id";
		List<String> before = dump(rows, 5);

		migrate();

		List<String> after = dump(rows, 5);
		assertThat(after).containsExactlyElementsOf(before);
		assertThat(after).hasSize(2);
	}

	@Test
	void anExistingDatabaseTakesAUsageRecordOfTheStockViewAfterTheMigration() {
		migrateTo("9");
		migrate();

		Throwable taking = catchThrowable(() -> execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what) VALUES (10, 'aurora', 1700000002000, 'VIEW_STOCK')"));

		List<String> kept = dump("SELECT id, account_key, at_epoch_millis, what, detail FROM usage_record ORDER BY id", 5);
		assertThat(taking).isNull();
		assertThat(kept).containsExactly("10|aurora|1700000002000|VIEW_STOCK|null|");
	}

	@Test
	void anExistingDatabaseKeepsEveryUsageRecordAfterTheRebuildForTheThresholdsPage() {
		migrateTo("11");
		execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what, detail) VALUES (7, 'aurora', 1700000000000, 'VIEW_STOCK', NULL)");
		execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what, detail) VALUES (9, 'boreas', 1700000001000, 'VIEW_BANK', 'Aurora')");
		String rows = "SELECT id, account_key, at_epoch_millis, what, detail FROM usage_record ORDER BY id";
		List<String> before = dump(rows, 5);

		migrate();

		List<String> after = dump(rows, 5);
		assertThat(after).containsExactlyElementsOf(before);
		assertThat(after).hasSize(2);
	}

	@Test
	void anExistingDatabaseTakesAUsageRecordOfThePageThresholdsAfterTheMigration() {
		migrateTo("11");
		migrate();

		Throwable taking = catchThrowable(
				() -> execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what) VALUES (11, 'boreas', 1700000003000, 'VIEW_THRESHOLDS')"));

		List<String> kept = dump("SELECT id, account_key, at_epoch_millis, what, detail FROM usage_record ORDER BY id", 5);
		assertThat(taking).isNull();
		assertThat(kept).containsExactly("11|boreas|1700000003000|VIEW_THRESHOLDS|null|");
	}

	@Test
	void anExistingDatabaseKeepsTheUsageRecordKindsOfEarlierMigrationsAfterTheRebuildForTheThresholdsPage() {
		migrateTo("11");
		migrate();

		List<Throwable> refusals = List
				.of("LOGIN", "PAGE_LOAD", "LOGOUT", "VIEW_OVERVIEW", "VIEW_BANK", "VIEW_STORAGE", "VIEW_EXPLANATION", "VIEW_ADMIN", "VIEW_PASSWORD_CHANGE", "VIEW_NONE",
						"VIEW_STOCK", "LAST_COLUMN_SWITCH", "OVERVIEW_SORT", "LEDGER_SORT", "LEDGER_PAGE", "NOTICE_UNDERSTOOD")
				.stream()
				.map(kind -> catchThrowable(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('aurora', 1, '" + kind + "')")))
				.filter(Objects::nonNull)
				.toList();

		assertThat(refusals).isEmpty();
	}

	@Test
	void anExistingDatabaseStillRefusesAnyOtherUsageKindAfterTheRebuildForTheThresholdsPage() {
		migrateTo("11");
		migrate();

		Throwable refusal = catchThrowable(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('aurora', 1, 'VIEW_CASTLE')"));

		assertThat(refusal).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anExistingDatabaseKeepsTheUsageRecordIndexAfterTheRebuildForTheThresholdsPage() {
		migrateTo("11");
		migrate();

		List<String> indexes = dump("SELECT name FROM pragma_index_list('usage_record')", 1);
		List<String> indexedColumns = dump("SELECT seqno, name FROM pragma_index_info('usage_record_account_key_at_epoch_millis_idx') ORDER BY seqno", 2);

		assertThat(indexes).containsExactly("usage_record_account_key_at_epoch_millis_idx|");
		assertThat(indexedColumns).containsExactly("0|account_key|", "1|at_epoch_millis|");
	}

	@Test
	void anExistingDatabaseStillRefusesAnyOtherUsageKindAfterTheMigration() {
		migrateTo("9");
		migrate();

		Throwable refusal = catchThrowable(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('aurora', 1, 'VIEW_CASTLE')"));

		assertThat(refusal).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anExistingDatabaseKeepsTheUsageRecordIndexAfterTheMigration() {
		migrateTo("9");
		migrate();

		List<String> indexes = dump("SELECT name FROM pragma_index_list('usage_record')", 1);
		List<String> indexedColumns = dump("SELECT seqno, name FROM pragma_index_info('usage_record_account_key_at_epoch_millis_idx') ORDER BY seqno", 2);

		assertThat(indexes).containsExactly("usage_record_account_key_at_epoch_millis_idx|");
		assertThat(indexedColumns).containsExactly("0|account_key|", "1|at_epoch_millis|");
	}

	@Test
	void anExistingDatabaseRefusesANullAfterTheMigration() {
		createLaxSchema();
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");

		migrate();

		assertThatThrownBy(() -> execute("INSERT INTO bankEntries (id, timeStamp, avatar, amount, type) VALUES ('b', NULL, 'Boreas', 1, 'EINLAGERUNG')"))
				.hasMessageContaining("NOT NULL constraint failed");
	}

	@Test
	void migratingTwiceLeavesTheSchemaAndTheRowsAlone() {
		createLaxSchema();
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");
		migrate();
		List<String> afterFirst = allRows();

		migrate();

		assertThat(allRows()).isEqualTo(afterFirst);
		assertThatThrownBy(() -> execute("INSERT INTO bankEntries (id, timeStamp, avatar, amount, type) VALUES ('b', NULL, 'Boreas', 1, 'EINLAGERUNG')"))
				.hasMessageContaining("NOT NULL constraint failed");
	}

	@Test
	void aDatabaseMissingOneOfTheTablesGetsItCreatedAndStillMigrates() {
		execute(LAX_BANK);
		execute(LAX_STORAGE);
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");

		migrate();

		assertThat(tableNames()).contains("bankEntries", "storageEntries", "metaInformation");
		assertThat(allRows()).containsExactly("a|2024-06-01 13:37:00.000000|Aurora|1000|EINLAGERUNG|");
		assertRejectsNullInEveryColumn("metaInformation", "key, value", List.of("'k'", "'v'"));
	}

	@Test
	void aTableMissingAColumnAbortsTheMigrationInsteadOfDroppingIt() {
		execute("CREATE TABLE `bankEntries` (`id` VARCHAR , `timeStamp` VARCHAR , `avatar` VARCHAR , `amount` INTEGER , PRIMARY KEY (`id`) )");
		execute(LAX_STORAGE);
		execute(LAX_META);
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000)");

		assertThatThrownBy(this::migrate).hasMessageContaining("no such column");

		assertThat(tableNames()).contains("bankEntries", "storageEntries", "metaInformation");
		assertThat(dump("SELECT id, timeStamp, avatar, amount FROM bankEntries", 4)).containsExactly("a|2024-06-01 13:37:00.000000|Aurora|1000|");
	}

	@Test
	void aPreExistingNullRowAbortsTheMigrationAndLeavesTheDatabaseRetryable() {
		createLaxSchema();
		execute("INSERT INTO bankEntries VALUES ('a', NULL, 'Aurora', 1000, 'EINLAGERUNG')");

		assertThatThrownBy(this::migrate).hasMessageContaining("NOT NULL constraint failed");

		assertThat(tableNames()).containsExactlyInAnyOrder("bankEntries", "flyway_schema_history", "metaInformation", "storageEntries");
		assertThat(allRows()).containsExactly("a|null|Aurora|1000|EINLAGERUNG|");

		execute("UPDATE bankEntries SET timeStamp = '2024-06-01 13:37:00.000000' WHERE id = 'a'");
		migrate();

		assertThat(allRows()).containsExactly("a|2024-06-01 13:37:00.000000|Aurora|1000|EINLAGERUNG|");
	}

	@ParameterizedTest
	@CsvSource({"bankEntries, SEARCH bankEntries USING INDEX bankEntries_avatar_timeStampEpochMillis_idx (avatar=?)",
			"storageEntries, SEARCH storageEntries USING INDEX storageEntries_avatar_timeStampEpochMillis_idx (avatar=?)"})
	void anEmptyDatabaseReadsAnAvatarsLedgerPageInTimeOrderFromAnIndex(String ledger, String plan) {
		migrate();

		assertThat(planOf(ledgerPageOf(ledger))).containsExactly(plan);
	}

	@ParameterizedTest
	@CsvSource({"bankEntries, SEARCH bankEntries USING COVERING INDEX bankEntries_avatar_timeStampEpochMillis_idx (avatar=?)",
			"storageEntries, SEARCH storageEntries USING COVERING INDEX storageEntries_avatar_timeStampEpochMillis_idx (avatar=?)"})
	void anEmptyDatabaseCountsAnAvatarsLedgerFromTheIndexAlone(String ledger, String plan) {
		migrate();

		assertThat(planOf(ledgerCountOf(ledger))).containsExactly(plan);
	}

	@ParameterizedTest
	@CsvSource({"bankEntries, SCAN bankEntries USING COVERING INDEX bankEntries_avatar_timeStampEpochMillis_idx",
			"storageEntries, SCAN storageEntries USING COVERING INDEX storageEntries_avatar_timeStampEpochMillis_idx"})
	void anEmptyDatabaseFindsEveryAvatarsLatestMovementFromTheIndexAlone(String ledger, String plan) {
		migrate();

		assertThat(planOf(latestPerAvatarOf(ledger))).containsExactly(plan);
	}

	@Test
	void anExistingDatabaseGetsBothLedgerIndexesThroughTheMigration() {
		createLaxSchema();
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");
		execute("INSERT INTO storageEntries VALUES ('s', '2024-06-02 08:00:00.000000', 'Boreas', 3, 'Drachenhaut', 80, 'AUSLAGERUNG')");

		migrate();

		assertThat(indexColumns())
				.containsExactly("account|account_name_key_idx|0|name_key|", "bankEntries|bankEntries_avatar_timeStampEpochMillis_idx|0|avatar|",
						"bankEntries|bankEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|", "bankEntries|bankEntries_avatar_timeStamp_idx|0|avatar|",
						"bankEntries|bankEntries_avatar_timeStamp_idx|1|timeStamp|", "storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|0|avatar|",
						"storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|", "storageEntries|storageEntries_avatar_timeStamp_idx|0|avatar|",
						"storageEntries|storageEntries_avatar_timeStamp_idx|1|timeStamp|", "usage_record|usage_record_account_key_at_epoch_millis_idx|0|account_key|",
						"usage_record|usage_record_account_key_at_epoch_millis_idx|1|at_epoch_millis|");
	}

	@Test
	void aDatabaseAlreadyCarryingAnIndexOfTheMigrationsNameAbortsWithoutHalfTheIndexesAndStaysRetryable() {
		createLaxSchema();
		migrateTo("2");
		execute("CREATE INDEX `storageEntries_avatar_timeStamp_idx` ON `storageEntries` (`avatar`)");

		assertThatThrownBy(this::migrate).hasMessageContaining("index storageEntries_avatar_timeStamp_idx already exists");

		assertThat(indexColumns()).containsExactly("storageEntries|storageEntries_avatar_timeStamp_idx|0|avatar|");

		execute("DROP INDEX `storageEntries_avatar_timeStamp_idx`");
		migrate();

		assertThat(indexColumns())
				.containsExactly("account|account_name_key_idx|0|name_key|", "bankEntries|bankEntries_avatar_timeStampEpochMillis_idx|0|avatar|",
						"bankEntries|bankEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|", "bankEntries|bankEntries_avatar_timeStamp_idx|0|avatar|",
						"bankEntries|bankEntries_avatar_timeStamp_idx|1|timeStamp|", "storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|0|avatar|",
						"storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|", "storageEntries|storageEntries_avatar_timeStamp_idx|0|avatar|",
						"storageEntries|storageEntries_avatar_timeStamp_idx|1|timeStamp|", "usage_record|usage_record_account_key_at_epoch_millis_idx|0|account_key|",
						"usage_record|usage_record_account_key_at_epoch_millis_idx|1|at_epoch_millis|");
	}

	@Test
	void aLedgerRowWithoutItsInstantGetsTheInstantItsTextNamesAtTheNextMigration() {
		migrate();
		execute("INSERT INTO bankEntries (id, timeStamp, avatar, amount, type) VALUES ('a', '2026-10-25 01:30:00.000123', 'Aurora', 1, 'Einlagerung')");
		execute("INSERT INTO storageEntries (id, timeStamp, avatar, quantity, name, quality, type) VALUES ('s', '2026-10-25 01:30:00.000123', 'Boreas', 3, 'Federn', 100, 'Einlagerung')");

		migrate();
		List<String> instants = instantsOfBothLedgers();

		assertThat(instants).containsExactly("a|1792891800123|", "s|1792891800123|");
	}

	@Test
	void aLedgerRowThatCarriesItsInstantKeepsItAtTheNextMigration() {
		migrate();
		execute("INSERT INTO bankEntries (id, timeStamp, timeStampEpochMillis, avatar, amount, type) VALUES ('a', '2026-10-25 01:30:00.000000', 1792888200000, 'Aurora', 1, 'Einlagerung')");
		execute("INSERT INTO storageEntries (id, timeStamp, timeStampEpochMillis, avatar, quantity, name, quality, type) VALUES ('s', '2026-10-25 01:30:00.000000', 1792888200000, 'Boreas', 3, 'Federn', 100, 'Einlagerung')");

		migrate();
		List<String> instants = instantsOfBothLedgers();

		assertThat(instants).containsExactly("a|1792888200000|", "s|1792888200000|");
	}

	@Test
	void aStoredLastUpdatedWithoutItsInstantGetsTheInstantItsBerlinMinuteNamesAtTheNextMigration() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '15.07.2026 14:00')");

		migrate();
		List<String> instant = dump("SELECT value FROM metaInformation WHERE key = 'last_updated_at'", 1);

		assertThat(instant).containsExactly("1784116800000|");
	}

	@Test
	void aLastUpdatedInstantThatNoLongerMatchesItsBerlinMinuteIsReplacedAtTheNextMigration() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '15.07.2026 14:00')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', '1771156800000')");

		migrate();
		List<String> instant = dump("SELECT value FROM metaInformation WHERE key = 'last_updated_at'", 1);

		assertThat(instant).containsExactly("1784116800000|");
	}

	@Test
	void aLastUpdatedInstantInTheSecondPassOfTheHourTheClocksGoBackKeepsIt() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '25.10.2026 02:30')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', '1792891800000')");

		migrate();
		List<String> instant = dump("SELECT value FROM metaInformation WHERE key = 'last_updated_at'", 1);

		assertThat(instant).containsExactly("1792891800000|");
	}

	@Test
	void aLastUpdatedInTheHourTheClocksGoBackWithoutItsInstantGetsTheFirstPass() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '25.10.2026 02:30')");

		migrate();
		List<String> instant = dump("SELECT value FROM metaInformation WHERE key = 'last_updated_at'", 1);

		assertThat(instant).containsExactly("1792888200000|");
	}

	@Test
	void aLastUpdatedInstantThatCannotBeReadIsReplacedAtTheNextMigration() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '15.07.2026 14:00')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', 'unreadable')");

		migrate();
		List<String> instant = dump("SELECT value FROM metaInformation WHERE key = 'last_updated_at'", 1);

		assertThat(instant).containsExactly("1784116800000|");
	}

	@Test
	void aLastUpdatedThatCannotBeReadIsLoggedAndLeftAloneAtTheNextMigration() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '2026-07-15T14:00')");

		migrate();
		List<String> instant = dump("SELECT value FROM metaInformation WHERE key = 'last_updated_at'", 1);

		assertThat(instant).isEmpty();
		assertThat(logger.warnMessages()).contains("The stored last_updated \"2026-07-15T14:00\" names no Berlin minute, so last_updated_at is left as it is");
	}

	@Test
	void aLastUpdatedWithATurnedAroundTextIsLoggedQuotedAndEscaped() {
		migrate();
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '2026-07-15T14:00" + RIGHT_TO_LEFT_OVERRIDE + "')");

		migrate();

		assertThat(logger.warnMessages()).contains("The stored last_updated \"2026-07-15T14:00\\u202e\" names no Berlin minute, so last_updated_at is left as it is");
	}

	@Test
	void migratingFromSeveralThreadsAtOnceMigratesTheDatabaseExactlyOnce() {
		int threads = 8;
		CountDownLatch startTogether = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(threads);

		silentThrow(() -> {
			List<Callable<Void>> racers = new ArrayList<>();
			for (int racer = 0; racer < threads; racer++) {
				racers.add(() -> {
					startTogether.await();
					migrate();
					return null;
				});
			}
			List<Future<Void>> started = new ArrayList<>();
			for (Callable<Void> racer : racers) {
				started.add(pool.submit(racer));
			}
			startTogether.countDown();
			for (Future<Void> outcome : started) {
				outcome.get();
			}
			pool.shutdown();
			return null;
		});

		assertThat(tableNames())
				.containsExactlyInAnyOrder("account", "bankEntries", "flyway_schema_history", "metaInformation", "restock_threshold", "shown_blueprint_movement", "stock_holding",
						"stock_reading", "storageEntries", "usage_record");
		assertRejectsNullInEveryColumn("metaInformation", "key, value", List.of("'k'", "'v'"));
	}

	private static String restockThresholdInsertWith(String column, String value) {
		List<String> columns = List.of(RESTOCK_THRESHOLD_COLUMNS.split(",\\s*"));
		List<String> values = new ArrayList<>(RESTOCK_THRESHOLD_VALUES);
		values.set(columns.indexOf(column), value);
		return "INSERT INTO restock_threshold (" + RESTOCK_THRESHOLD_COLUMNS + ") VALUES (" + String.join(", ", values) + ")";
	}

	private static String stockReadingAt(String instant) {
		return "INSERT INTO stock_reading (id, read_at_epoch_millis, gildenkasse_gold) VALUES (" + instant + ", " + instant + ", 124009471)";
	}

	private static String stockHoldingInsertWith(String column, String value) {
		List<String> columns = List.of(STOCK_HOLDING_COLUMNS.split(",\\s*"));
		List<String> values = new ArrayList<>(STOCK_HOLDING_VALUES);
		values.set(columns.indexOf(column), value);
		return "INSERT INTO stock_holding (" + STOCK_HOLDING_COLUMNS + ") VALUES (" + String.join(", ", values) + ")";
	}

	private static String shownBlueprintMovementOfType(String type) {
		String insert = "INSERT INTO shown_blueprint_movement (at_epoch_millis, avatar, quantity, item, quality, type)";
		return insert + " VALUES (1, 'Aurora', 1, 'Kristall-Schwert (Plan)', 100, '" + type + "')";
	}

	private void assertRejectsNullInEveryColumn(String table, String columns, List<String> values) {
		List<String> columnNames = List.of(columns.split(",\\s*"));
		for (int nulled = 0; nulled < columnNames.size(); nulled++) {
			List<String> row = new ArrayList<>(values);
			row.set(nulled, "NULL");
			String insert = "INSERT INTO " + table + " (" + columns + ") VALUES (" + String.join(", ", row) + ")";

			assertThatThrownBy(() -> execute(insert))
					.describedAs("a NULL in %s.%s must be refused", table, columnNames.get(nulled))
					.hasMessageContaining("NOT NULL constraint failed");
		}
	}

	private void migrate() {
		new DatabaseMigration(configurationFor(DB.toString()), logger).migrate();
	}

	private static void migrateTo(String version) {
		Flyway
				.configure()
				.dataSource("jdbc:sqlite:" + DB, null, null)
				.locations("classpath:db/migration")
				.baselineOnMigrate(true)
				.baselineVersion("0")
				.target(version)
				.skipDefaultCallbacks(true)
				.load()
				.migrate();
	}

	private void createLaxSchema() {
		execute(LAX_BANK);
		execute(LAX_STORAGE);
		execute(LAX_META);
	}

	private static List<String> allRows() {
		List<String> rows = new ArrayList<>();
		rows.addAll(dump("SELECT id, timeStamp, avatar, amount, type FROM bankEntries ORDER BY id", 5));
		rows.addAll(dump("SELECT id, timeStamp, avatar, quantity, name, quality, type FROM storageEntries ORDER BY id", 7));
		rows.addAll(dump("SELECT key, value FROM metaInformation ORDER BY key", 2));
		return rows;
	}

	private static List<String> accountRows() {
		return dump("SELECT id, avatar, name_key, password_hash, password_state, role, last_login_epoch_millis FROM account ORDER BY id", 7);
	}

	private static List<String> dump(String query, int columns) {
		return silentThrow(() -> {
			List<String> rows = new ArrayList<>();
			try (Connection c = connection(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(query)) {
				while (r.next()) {
					StringBuilder row = new StringBuilder();
					for (int column = 1; column <= columns; column++) {
						row.append(r.getString(column)).append("|");
					}
					rows.add(row.toString());
				}
			}
			return rows;
		});
	}

	private static List<String> instantsOfBothLedgers() {
		List<String> rows = new ArrayList<>();
		rows.addAll(dump("SELECT id, timeStampEpochMillis FROM bankEntries ORDER BY id", 2));
		rows.addAll(dump("SELECT id, timeStampEpochMillis FROM storageEntries ORDER BY id", 2));
		return rows;
	}

	private static List<String> tableNames() {
		return dump("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name", 1).stream().map(name -> name.replace("|", "")).toList();
	}

	private static String ledgerPageOf(String ledger) {
		return "SELECT * FROM `" + ledger + "` WHERE `avatar` = 'Aurora' ORDER BY `timeStampEpochMillis` DESC LIMIT 20 OFFSET 0";
	}

	private static String ledgerCountOf(String ledger) {
		return "SELECT COUNT(*) FROM `" + ledger + "` WHERE `avatar` = 'Aurora'";
	}

	private static String latestPerAvatarOf(String ledger) {
		return "SELECT avatar, MAX(timeStampEpochMillis) AS timeStampEpochMillis FROM " + ledger + " GROUP BY avatar";
	}

	private static List<String> planOf(String query) {
		return dump("EXPLAIN QUERY PLAN " + query, 4).stream().map(row -> row.split("\\|")[3]).toList();
	}

	private static List<String> indexColumns() {
		return dump(
				"SELECT m.tbl_name, m.name, i.seqno, i.name FROM sqlite_master m, pragma_index_info(m.name) i WHERE m.type = 'index' AND m.sql IS NOT NULL AND m.tbl_name <> 'flyway_schema_history' ORDER BY m.name, i.seqno",
				4);
	}

	private static void execute(String sql) {
		silentThrow(() -> {
			try (Connection c = connection(); Statement s = c.createStatement()) {
				s.executeUpdate(sql);
			}
			return null;
		});
	}

	private static Connection connection() throws SQLException {
		return DriverManager.getConnection("jdbc:sqlite:" + DB);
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
