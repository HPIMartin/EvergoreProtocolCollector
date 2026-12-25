package dev.schoenberg.evergore.protocolParser.database;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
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
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class DatabaseMigrationTest {
	private static final Path DB = Paths.get("build/tmp/test/migrationTest.sqlite");
	private static final String BEFORE_THE_TEXTS_WENT = "12";
	private static final String BEFORE_THE_SUMS_WERE_EXACT = "15";

	private static final String LAX_BANK = "CREATE TABLE `bankEntries` (`id` VARCHAR , `timeStamp` VARCHAR , `avatar` VARCHAR , `amount` INTEGER , `type` VARCHAR , PRIMARY KEY (`id`) )";
	private static final String LAX_STORAGE = "CREATE TABLE `storageEntries` (`id` VARCHAR , `timeStamp` VARCHAR , `avatar` VARCHAR , `quantity` INTEGER , `name` VARCHAR , `quality` INTEGER , `type` VARCHAR , PRIMARY KEY (`id`) )";
	private static final String LAX_META = "CREATE TABLE `metaInformation` (`key` VARCHAR , `value` VARCHAR , PRIMARY KEY (`key`) )";

	private static final String STOCK_HOLDING_COLUMNS = "reading_id, storage, item, quality, variant, quantity";
	private static final List<String> STOCK_HOLDING_VALUES = List.of("1", "'STADTLAGER'", "'Zwirn'", "100", "''", "1084");

	private static final String RESTOCK_THRESHOLD_COLUMNS = "item, quality, variant, threshold";
	private static final List<String> RESTOCK_THRESHOLD_VALUES = List.of("'Zwirn'", "100", "''", "550");

	private static final String STOCK_PAGE_CHOICE_COLUMNS = "item, quality, variant, shown";
	private static final List<String> STOCK_PAGE_CHOICE_VALUES = List.of("'Zwirn'", "100", "''", "1");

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

		assertThat(columns)
				.containsExactly("id|INTEGER|", "reading_id|INTEGER|", "storage|VARCHAR|", "item|VARCHAR|", "quality|INTEGER|", "variant|VARCHAR|", "quantity|INTEGER|",
						"category|VARCHAR|");
	}

	@Test
	void anExistingDatabaseKeepsEveryStockHoldingWithNoCategoryAfterTheMigration() {
		migrateTo("13");
		execute(stockReadingAt("1"));
		execute("INSERT INTO stock_holding (reading_id, storage, item, quality, variant, quantity) VALUES (1, 'STADTLAGER', 'Zwirn', -1, '', 50)");
		execute("INSERT INTO stock_holding (reading_id, storage, item, quality, variant, quantity) VALUES (1, 'GILDENLAGER', 'Kurzschwert', 100, '+1', 2)");
		String rows = "SELECT id, reading_id, storage, item, quality, variant, quantity FROM stock_holding ORDER BY id";
		List<String> before = dump(rows, 7);

		migrate();

		List<String> after = dump(rows, 7);
		List<String> categories = dump("SELECT category FROM stock_holding ORDER BY id", 1);
		assertThat(after).containsExactlyElementsOf(before);
		assertThat(after).hasSize(2);
		assertThat(categories).containsExactly("null|", "null|");
	}

	@Test
	void anExistingDatabaseTakesAStockHoldingWithACategoryAfterTheMigration() {
		migrateTo("13");
		execute(stockReadingAt("1"));
		migrate();

		Throwable taking = catchThrowable(() -> execute(
				"INSERT INTO stock_holding (reading_id, storage, item, quality, variant, quantity, category) VALUES (1, 'STADTLAGER', 'Eisenbarren', -1, '', 12, 'Rohstoffe')"));

		List<String> kept = dump("SELECT item, category FROM stock_holding", 2);
		assertThat(taking).isNull();
		assertThat(kept).containsExactly("Eisenbarren|Rohstoffe|");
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
	void createsTheStockPageChoiceTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('stock_page_choice') ORDER BY cid", 2);

		assertThat(columns).containsExactly("id|INTEGER|", "item|VARCHAR|", "quality|INTEGER|", "variant|VARCHAR|", "shown|INTEGER|");
	}

	@Test
	void anEmptyDatabaseRefusesAStockPageChoiceWithoutAnyOfItsColumns() {
		migrate();

		assertRejectsNullInEveryColumn("stock_page_choice", STOCK_PAGE_CHOICE_COLUMNS, STOCK_PAGE_CHOICE_VALUES);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = {"variant|'+2'", "quality|-2", "shown|2", "shown|-1"})
	void anEmptyDatabaseRefusesAStockPageChoiceThatBreaksOneOfItsChecks(String column, String value) {
		migrate();
		String insert = stockPageChoiceInsertWith(column, value);

		Throwable thrown = catchThrowable(() -> execute(insert));

		assertThat(thrown).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anEmptyDatabaseTakesAStockPageChoiceToShowAndOneNotToShowEachVariantAndNoQualityApartFromQualityZero() {
		migrate();

		List<String> count = new ArrayList<>();
		Throwable taking = catchThrowable(() -> {
			execute(stockPageChoiceInsertWith("shown", "1"));
			execute("INSERT INTO stock_page_choice (item, quality, variant, shown) VALUES ('Salz', 100, '', 0)");
			execute(stockPageChoiceInsertWith("variant", "'+1'"));
			execute(stockPageChoiceInsertWith("quality", "0"));
			execute(stockPageChoiceInsertWith("quality", "-1"));
			count.addAll(dump("SELECT COUNT(*) FROM stock_page_choice", 1));
		});

		assertThat(taking).isNull();
		assertThat(count).containsExactly("5|");
	}

	@Test
	void anEmptyDatabaseRefusesASecondStockPageChoiceForOneItemQualityAndVariant() {
		migrate();

		Throwable thrown = catchThrowable(() -> {
			execute(stockPageChoiceInsertWith("shown", "1"));
			execute(stockPageChoiceInsertWith("shown", "0"));
		});

		assertThat(thrown).hasMessageContaining("UNIQUE constraint failed");
	}

	@Test
	void anExistingDatabaseKeepsEveryThresholdAndHoldingAndGetsTheStockPageChoiceTableThroughTheMigration() {
		migrateTo("14");
		execute(stockReadingAt("1"));
		execute("INSERT INTO stock_holding (reading_id, storage, item, quality, variant, quantity, category) VALUES (1, 'STADTLAGER', 'Zwirn', -1, '', 50, 'Handwerksmaterial')");
		execute("INSERT INTO restock_threshold (item, quality, variant, threshold) VALUES ('Zwirn', -1, '', 100)");
		String rows = "SELECT item, quality, variant, quantity, category FROM stock_holding UNION ALL SELECT item, quality, variant, threshold, NULL FROM restock_threshold";
		List<String> before = dump(rows, 5);

		migrate();

		List<String> after = dump(rows, 5);
		List<String> tables = tableNames();
		assertThat(after).containsExactlyElementsOf(before);
		assertThat(after).hasSize(2);
		assertThat(tables).contains("stock_page_choice");
	}

	@Test
	void createsTheCollectionTableWithItsColumns() {
		migrate();

		List<String> columns = dump("SELECT name, type FROM pragma_table_info('collection') ORDER BY cid", 2);

		assertThat(columns)
				.containsExactly("id|INTEGER|", "started_at_epoch_millis|INTEGER|", "kind|VARCHAR|", "protocols|VARCHAR|", "protocols_at_epoch_millis|INTEGER|",
						"bank_added|INTEGER|", "storage_added|INTEGER|", "recompute|VARCHAR|", "recompute_at_epoch_millis|INTEGER|", "stock|VARCHAR|",
						"stock_at_epoch_millis|INTEGER|", "ended_at_epoch_millis|INTEGER|");
	}

	@Test
	void anEmptyDatabaseRefusesACollectionWithoutItsStartOrItsKind() {
		migrate();

		assertRejectsNullInEveryColumn("collection", "started_at_epoch_millis, kind", List.of("1", "'DAILY'"));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = {"started_at_epoch_millis, kind|1, 'WEEKLY'",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis|1, 'DAILY', 'LOST', 2",
			"started_at_epoch_millis, kind, recompute, recompute_at_epoch_millis|1, 'DAILY', 'MAYBE', 2",
			"started_at_epoch_millis, kind, stock, stock_at_epoch_millis|1, 'DAILY', 'PARTLY', 2",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis, bank_added, storage_added|1, 'DAILY', 'STORED', 2, -1, 0",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis, bank_added, storage_added|1, 'DAILY', 'STORED', 2, 0, -1",
			"started_at_epoch_millis, kind, protocols|1, 'DAILY', 'NOT_READ'", "started_at_epoch_millis, kind, protocols_at_epoch_millis|1, 'DAILY', 2",
			"started_at_epoch_millis, kind, recompute|1, 'DAILY', 'SUCCEEDED'", "started_at_epoch_millis, kind, recompute_at_epoch_millis|1, 'DAILY', 2",
			"started_at_epoch_millis, kind, stock|1, 'DAILY', 'READ'", "started_at_epoch_millis, kind, stock_at_epoch_millis|1, 'DAILY', 2",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis|1, 'DAILY', 'STORED', 2",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis, bank_added|1, 'DAILY', 'STORED', 2, 1",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis, bank_added, storage_added|1, 'DAILY', 'NOT_READ', 2, 0, 0",
			"started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis, bank_added, storage_added|1, 'DAILY', 'NOT_STORED', 2, 1, 0",
			"started_at_epoch_millis, kind, bank_added, storage_added|1, 'DAILY', 0, 0"})
	void anEmptyDatabaseRefusesACollectionThatBreaksOneOfItsChecks(String columns, String values) {
		migrate();
		String insert = "INSERT INTO collection (" + columns + ") VALUES (" + values + ")";

		Throwable thrown = catchThrowable(() -> execute(insert));

		assertThat(thrown).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void anEmptyDatabaseTakesACollectionOfEachKindOneThatJustStartedAndOneOfEveryOutcome() {
		migrate();
		String columns = "started_at_epoch_millis, kind, protocols, protocols_at_epoch_millis, bank_added, storage_added, recompute, recompute_at_epoch_millis, stock, stock_at_epoch_millis, ended_at_epoch_millis";

		List<String> count = new ArrayList<>();
		Throwable taking = catchThrowable(() -> {
			execute("INSERT INTO collection (started_at_epoch_millis, kind) VALUES (1, 'DAILY')");
			execute("INSERT INTO collection (started_at_epoch_millis, kind) VALUES (2, 'BY_HAND')");
			execute("INSERT INTO collection (" + columns + ") VALUES (3, 'DAILY', 'STORED', 4, 0, 0, 'SUCCEEDED', 4, 'READ', 5, 5)");
			execute("INSERT INTO collection (" + columns + ") VALUES (6, 'DAILY', 'NOT_READ', 7, NULL, NULL, 'FAILED', 7, 'NOT_READ', 8, 8)");
			execute("INSERT INTO collection (" + columns + ") VALUES (9, 'BY_HAND', 'NOT_STORED', 10, NULL, NULL, 'SUCCEEDED', 10, 'READ', 11, NULL)");
			count.addAll(dump("SELECT COUNT(*) FROM collection", 1));
		});

		assertThat(taking).isNull();
		assertThat(count).containsExactly("5|");
	}

	@Test
	void anEmptyDatabaseRefusesASecondCollectionOfOneStart() {
		migrate();
		execute("INSERT INTO collection (started_at_epoch_millis, kind) VALUES (1, 'DAILY')");

		Throwable thrown = catchThrowable(() -> execute("INSERT INTO collection (started_at_epoch_millis, kind) VALUES (1, 'BY_HAND')"));

		assertThat(thrown).hasMessageContaining("UNIQUE constraint failed");
	}

	@Test
	void anExistingDatabaseKeepsEveryTableIndexAndRowAsItWasAndGetsOnlyTheCollectionTableThroughTheMigration() {
		migrateTo("16");
		execute("INSERT INTO bankEntries (id, timeStampEpochMillis, avatar, amount, type) VALUES ('a', 1792888200000, 'Aurora', 1000, 'Einlagerung')");
		execute("INSERT INTO storageEntries (id, timeStampEpochMillis, avatar, quantity, name, quality, type) VALUES ('s', 1792888200000, 'Boreas', 3, 'Federn', 100, 'Entnahme')");
		store("bank_placement_Aurora", "1000");
		execute("INSERT INTO account (id, avatar, name_key, password_hash, password_state, role, last_login_epoch_millis) VALUES ('id-1', 'Aurora', 'aurora', 'hash-1', 'CHOSEN', 'ADMIN', 1700000000000)");
		execute("INSERT INTO usage_record (id, account_key, at_epoch_millis, what, detail) VALUES (7, 'aurora', 1700000000000, 'VIEW_BANK', 'Aurora')");
		execute(stockReadingAt("1"));
		execute("INSERT INTO stock_holding (reading_id, storage, item, quality, variant, quantity, category) VALUES (1, 'STADTLAGER', 'Zwirn', -1, '', 50, 'Handwerksmaterial')");
		execute("INSERT INTO restock_threshold (item, quality, variant, threshold) VALUES ('Zwirn', -1, '', 100)");
		execute("INSERT INTO stock_page_choice (item, quality, variant, shown) VALUES ('Zwirn', -1, '', 1)");
		execute(shownBlueprintMovementOfType("Entnahme"));
		List<String> before = everyTableAsItStands();

		migrate();

		List<String> after = everyTableAsItStands();
		List<String> tables = tableNames();
		List<String> collected = dump("SELECT COUNT(*) FROM collection", 1);
		assertThat(after).containsExactlyElementsOf(before);
		assertThat(before).hasSizeGreaterThan(20);
		assertThat(tables).contains("collection");
		assertThat(collected).containsExactly("0|");
	}

	@Test
	void anEmptyDatabaseRefusesANullInEveryLedgerColumn() {
		migrate();

		assertRejectsNullInEveryColumn("bankEntries", "id, timeStampEpochMillis, avatar, amount, type", List.of("'x'", "1717249020000", "'Aurora'", "1", "'EINLAGERUNG'"));
		assertRejectsNullInEveryColumn("storageEntries", "id, timeStampEpochMillis, avatar, quantity, name, quality, type",
				List.of("'x'", "1717249020000", "'Aurora'", "1", "'Drachenhaut'", "80", "'EINLAGERUNG'"));
		assertRejectsNullInEveryColumn("metaInformation", "key, value", List.of("'k'", "'v'"));
	}

	@Test
	void anExistingDatabaseKeepsEveryRowThroughTheMigration() {
		createLaxSchema();
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");
		execute("INSERT INTO storageEntries VALUES ('s', '2024-06-02 08:00:00.000000', 'Boreas', 3, 'Drachenhaut', 80, 'AUSLAGERUNG')");
		execute("INSERT INTO metaInformation VALUES ('bank_placement_Aurora', '1000')");

		migrate();

		assertThat(allRows()).containsExactly("a|1717249020000|Aurora|1000|EINLAGERUNG|", "s|1717315200000|Boreas|3|Drachenhaut|80|AUSLAGERUNG|", "bank_placement_Aurora|1000|");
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

		assertThatThrownBy(() -> execute("INSERT INTO bankEntries (id, timeStampEpochMillis, avatar, amount, type) VALUES ('b', NULL, 'Boreas', 1, 'EINLAGERUNG')"))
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
		assertThatThrownBy(() -> execute("INSERT INTO bankEntries (id, timeStampEpochMillis, avatar, amount, type) VALUES ('b', NULL, 'Boreas', 1, 'EINLAGERUNG')"))
				.hasMessageContaining("NOT NULL constraint failed");
	}

	@Test
	void aDatabaseMissingOneOfTheTablesGetsItCreatedAndStillMigrates() {
		execute(LAX_BANK);
		execute(LAX_STORAGE);
		execute("INSERT INTO bankEntries VALUES ('a', '2024-06-01 13:37:00.000000', 'Aurora', 1000, 'EINLAGERUNG')");

		migrate();

		assertThat(tableNames()).contains("bankEntries", "storageEntries", "metaInformation");
		assertThat(allRows()).containsExactly("a|1717249020000|Aurora|1000|EINLAGERUNG|");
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
		assertThat(bankRowsWithTheirText()).containsExactly("a|null|Aurora|1000|EINLAGERUNG|");

		execute("UPDATE bankEntries SET timeStamp = '2024-06-01 13:37:00.000000' WHERE id = 'a'");
		migrate();

		assertThat(allRows()).containsExactly("a|1717249020000|Aurora|1000|EINLAGERUNG|");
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
						"bankEntries|bankEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|",
						"storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|0|avatar|",
						"storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|",
						"usage_record|usage_record_account_key_at_epoch_millis_idx|0|account_key|", "usage_record|usage_record_account_key_at_epoch_millis_idx|1|at_epoch_millis|");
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
						"bankEntries|bankEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|",
						"storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|0|avatar|",
						"storageEntries|storageEntries_avatar_timeStampEpochMillis_idx|1|timeStampEpochMillis|",
						"usage_record|usage_record_account_key_at_epoch_millis_idx|0|account_key|", "usage_record|usage_record_account_key_at_epoch_millis_idx|1|at_epoch_millis|");
	}

	@Test
	void anExistingDatabaseLosesTheTimestampTextOfBothLedgers() {
		migrateTo(BEFORE_THE_TEXTS_WENT);

		migrate();

		assertThat(columnsOf("bankEntries")).containsExactly("id|", "timeStampEpochMillis|", "avatar|", "amount|", "type|");
		assertThat(columnsOf("storageEntries")).containsExactly("id|", "timeStampEpochMillis|", "avatar|", "quantity|", "name|", "quality|", "type|");
	}

	@Test
	void anExistingDatabaseKeepsEveryLedgerRowWithItsInstantInTheOrderItWasStored() {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute(bankRow("c", "'2026-10-25 01:30:00.000123'", "1792891800123"));
		execute(bankRow("a", "'2026-10-25 00:30:00.000000'", "1792888200000"));
		execute(bankRow("b", "'2026-10-25 01:30:00.000123'", "1792891800123"));
		execute(storageRow("z", "'2026-07-15 12:00:00.000000'", "1784116800000"));
		execute(storageRow("x", "'2026-01-15 12:00:00.000000'", "1768478400000"));
		execute(storageRow("y", "'2026-07-15 12:00:00.000000'", "1784116800000"));

		migrate();

		assertThat(dump("SELECT * FROM bankEntries ORDER BY rowid", 5))
				.containsExactly("c|1792891800123|Aurora|1|Einlagerung|", "a|1792888200000|Aurora|1|Einlagerung|", "b|1792891800123|Aurora|1|Einlagerung|");
		assertThat(dump("SELECT * FROM storageEntries ORDER BY rowid", 7))
				.containsExactly("z|1784116800000|Boreas|3|Federn|100|Einlagerung|", "x|1768478400000|Boreas|3|Federn|100|Einlagerung|",
						"y|1784116800000|Boreas|3|Federn|100|Einlagerung|");
	}

	@Test
	void anExistingDatabaseStillRefusesASecondLedgerRowOfOneId() {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute(bankRow("a", "'2026-10-25 00:30:00.000000'", "1792888200000"));
		execute(storageRow("s", "'2026-10-25 00:30:00.000000'", "1792888200000"));

		migrate();

		assertThatThrownBy(() -> execute("INSERT INTO bankEntries (id, timeStampEpochMillis, avatar, amount, type) VALUES ('a', 1, 'Boreas', 2, 'Entnahme')"))
				.hasMessageContaining("UNIQUE constraint failed: bankEntries.id");
		assertThatThrownBy(
				() -> execute("INSERT INTO storageEntries (id, timeStampEpochMillis, avatar, quantity, name, quality, type) VALUES ('s', 1, 'Aurora', 1, 'Zwirn', 90, 'Entnahme')"))
				.hasMessageContaining("UNIQUE constraint failed: storageEntries.id");
	}

	@Test
	void aLedgerRowWithoutItsInstantGetsTheInstantItsTextNamesAtTheNextMigration() {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute(bankRow("a", "'2026-10-25 01:30:00.000123'", "NULL"));
		execute(storageRow("s", "'2026-10-25 01:30:00.000123'", "NULL"));

		migrate();
		List<String> instants = instantsOfBothLedgers();

		assertThat(instants).containsExactly("a|1792891800123|", "s|1792891800123|");
	}

	@Test
	void aLedgerRowThatCarriesItsInstantKeepsItAtTheNextMigration() {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute(bankRow("a", "'2026-10-25 01:30:00.000000'", "1792888200000"));
		execute(storageRow("s", "'2026-10-25 01:30:00.000000'", "1792888200000"));

		migrate();
		List<String> instants = instantsOfBothLedgers();

		assertThat(instants).containsExactly("a|1792888200000|", "s|1792888200000|");
	}

	@Test
	void aLedgerTextThatNamesNoInstantAbortsTheMigrationAndLeavesTheDatabaseRetryable() {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute(bankRow("a", "'2026-10-25 01:30:00.000000'", "NULL"));
		execute(storageRow("s", "'yesterday'", "NULL"));

		assertThatThrownBy(this::migrate).hasMessageContaining("NOT NULL constraint failed");

		assertThat(dump("SELECT id, timeStamp FROM bankEntries UNION ALL SELECT id, timeStamp FROM storageEntries", 2))
				.containsExactly("a|2026-10-25 01:30:00.000000|", "s|yesterday|");

		execute("UPDATE storageEntries SET timeStamp = '2026-10-25 01:30:00.000000' WHERE id = 's'");
		migrate();

		assertThat(instantsOfBothLedgers()).containsExactly("a|1792891800000|", "s|1792891800000|");
	}

	@Test
	void anExistingDatabaseLosesTheBerlinMinuteOfItsLastUpdateAndKeepsEveryOtherStoredValue() {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '15.07.2026 14:00')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', '1784116800000')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('bank_placement_last_updated', '17')");

		migrate();

		assertThat(storedValues()).containsExactly("bank_placement_last_updated|17|", "last_updated_at|1784116800000|");
	}

	@ParameterizedTest
	@CsvSource({"15.07.2026 14:00, 2026-07-15T12:00:00Z", "15.01.2026 14:00, 2026-01-15T13:00:00Z", "01.01.2027 00:30, 2026-12-31T23:30:00Z",
			"29.03.2026 01:59, 2026-03-29T00:59:00Z", "29.03.2026 03:00, 2026-03-29T01:00:00Z", "31.03.2030 01:59, 2030-03-31T00:59:00Z", "31.03.2030 03:00, 2030-03-31T01:00:00Z",
			"25.10.2026 01:59, 2026-10-24T23:59:00Z", "25.10.2026 02:00, 2026-10-25T00:00:00Z", "25.10.2026 02:59, 2026-10-25T00:59:00Z", "25.10.2026 03:00, 2026-10-25T02:00:00Z",
			"31.10.2027 02:59, 2027-10-31T00:59:00Z", "31.10.2027 03:00, 2027-10-31T02:00:00Z"})
	void aLastUpdateWithoutItsInstantGetsTheInstantItsBerlinMinuteNames(String berlinMinute, Instant instant) {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '" + berlinMinute + "')");

		migrate();

		assertThat(storedValues()).containsExactly("last_updated_at|" + instant.toEpochMilli() + "|");
	}

	@ParameterizedTest
	@CsvSource({"15.07.2026 14:00, 1771156800000, 1784116800000", "15.07.2026 14:00, 1784120400000, 1784116800000", "15.07.2026 14:00, unreadable, 1784116800000",
			"15.07.2026 14:00, 1784116800000x, 1784116800000", "25.10.2026 01:59, 1792889940000, 1792886340000", "25.10.2026 03:00, 1792897200000, 1792893600000"})
	void aLastUpdateWhoseInstantNamesAnotherMinuteGetsTheInstantItsBerlinMinuteNames(String berlinMinute, String stored, String instant) {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '" + berlinMinute + "')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', '" + stored + "')");

		migrate();

		assertThat(storedValues()).containsExactly("last_updated_at|" + instant + "|");
	}

	@ParameterizedTest
	@CsvSource({"25.10.2026 02:00, 1792890000000", "25.10.2026 02:30, 1792891800000", "25.10.2026 02:59, 1792893540000", "25.10.2026 02:30, 1792891859999",
			"15.07.2026 14:00, 1784116859999"})
	void aLastUpdateWhoseInstantNamesItsBerlinMinuteKeepsThatInstant(String berlinMinute, String instant) {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '" + berlinMinute + "')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', '" + instant + "')");

		migrate();

		assertThat(storedValues()).containsExactly("last_updated_at|" + instant + "|");
	}

	@ParameterizedTest
	@ValueSource(strings = {"2026-07-15T14:00", "15.13.2026 14:00", "15.07.2026 25:00", "15.07.2026 24:00", "31.02.2026 14:00", "15/07/2026 14:00", "15.07.2026 14:00:00", ""})
	void aLastUpdateThatNamesNoBerlinMinuteGoesAndLeavesItsInstantAlone(String unreadable) {
		migrateTo(BEFORE_THE_TEXTS_WENT);
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated', '" + unreadable + "')");
		execute("INSERT INTO metaInformation (key, value) VALUES ('last_updated_at', '1771156800000')");

		migrate();

		assertThat(storedValues()).containsExactly("last_updated_at|1771156800000|");
	}

	@Test
	void anExistingDatabaseHoldsItsStorageSumsInThousandthsAndEveryWithdrawalUnderItsNewKey() {
		migrateTo(BEFORE_THE_SUMS_WERE_EXACT);
		store("bank_placement_Älf Beispiel", "10485363");
		store("bank_withdrawl_Älf Beispiel", "9007199254740993");
		store("storage_placement_Älf Beispiel", "2733625.2");
		store("storage_withdrawl_Älf Beispiel", "9889929.600000001");
		store("storage_donation_Älf Beispiel", "6898416.0");
		store("storage_craft_subsidy_Älf Beispiel", "0.0");
		store("storage_goods_value_Älf Beispiel", "12.5");
		store("sums_recomputed_at_Älf Beispiel", "1784116800000");
		store("last_updated_at", "1784116800000");

		migrate();

		assertThat(storedValues())
				.containsExactlyInAnyOrder("bank_placement_Älf Beispiel|10485363|", "bank_withdrawal_Älf Beispiel|9007199254740993|", "storage_placement_Älf Beispiel|2733625200|",
						"storage_withdrawal_Älf Beispiel|9889929600|", "storage_donation_Älf Beispiel|6898416000|", "storage_craft_subsidy_Älf Beispiel|0|",
						"storage_goods_value_Älf Beispiel|12.5|", "sums_recomputed_at_Älf Beispiel|1784116800000|", "last_updated_at|1784116800000|");
	}

	@ParameterizedTest
	@CsvSource({"155.39999999999998, 155400", "163.79999999999995, 163800", "2.79223554E7, 27922355400", "1.0E-4, 0", "7, 7000", "0.0005, 1", "8999999999999, 8999999999999000"})
	void aStoredStorageSumBecomesTheNearestThousandthOfAGold(String gold, String thousandths) {
		migrateTo(BEFORE_THE_SUMS_WERE_EXACT);
		store("storage_withdrawl_Aurora", gold);

		migrate();

		assertThat(storedValues()).containsExactly("storage_withdrawal_Aurora|" + thousandths + "|");
	}

	@Test
	void anAvatarWhoseNameHoldsTheOldSpellingKeepsItThroughTheRenameOfItsKeys() {
		migrateTo(BEFORE_THE_SUMS_WERE_EXACT);
		store("bank_withdrawl_storage_withdrawl_x", "3");
		store("storage_placement_bank_withdrawl_x", "4.2");

		migrate();

		assertThat(storedValues()).containsExactly("bank_withdrawal_storage_withdrawl_x|3|", "storage_placement_bank_withdrawl_x|4200|");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {"storage_placement_Aurora|NaN", "storage_withdrawl_Aurora|Infinity", "storage_donation_Aurora|-Infinity",
			"storage_craft_subsidy_Aurora|not a number", "storage_placement_Aurora|''", "storage_withdrawl_Aurora|4.2x", "storage_donation_Aurora|1.0E300",
			"storage_donation_Aurora|9000000000000", "storage_donation_Aurora|-9000000000000", "bank_placement_Aurora|NaN", "bank_withdrawl_Aurora|4.5"})
	void aStoredSumThatDoesNotConvertToItsExactUnitAbortsTheMigrationAndLeavesTheDatabaseRetryable(String key, String unreadable) {
		migrateTo(BEFORE_THE_SUMS_WERE_EXACT);
		store("storage_withdrawl_Boreas", "4.2");
		store(key, unreadable);
		List<String> before = storedValues();

		Throwable refusal = catchThrowable(this::migrate);
		List<String> after = storedValues();
		execute("UPDATE metaInformation SET value = '3' WHERE key = '" + key + "'");
		migrate();

		assertThat(refusal).hasMessageContaining("CHECK constraint failed: every_stored_sum_converts_to_its_exact_unit");
		assertThat(after).isEqualTo(before);
		assertThat(storedValues()).contains("storage_withdrawal_Boreas|4200|").hasSize(2);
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
				.containsExactlyInAnyOrder("account", "bankEntries", "collection", "flyway_schema_history", "metaInformation", "restock_threshold", "shown_blueprint_movement",
						"stock_holding", "stock_page_choice", "stock_reading", "storageEntries", "usage_record");
		assertRejectsNullInEveryColumn("metaInformation", "key, value", List.of("'k'", "'v'"));
	}

	private static String restockThresholdInsertWith(String column, String value) {
		List<String> columns = List.of(RESTOCK_THRESHOLD_COLUMNS.split(",\\s*"));
		List<String> values = new ArrayList<>(RESTOCK_THRESHOLD_VALUES);
		values.set(columns.indexOf(column), value);
		return "INSERT INTO restock_threshold (" + RESTOCK_THRESHOLD_COLUMNS + ") VALUES (" + String.join(", ", values) + ")";
	}

	private static String stockPageChoiceInsertWith(String column, String value) {
		List<String> columns = List.of(STOCK_PAGE_CHOICE_COLUMNS.split(",\\s*"));
		List<String> values = new ArrayList<>(STOCK_PAGE_CHOICE_VALUES);
		values.set(columns.indexOf(column), value);
		return "INSERT INTO stock_page_choice (" + STOCK_PAGE_CHOICE_COLUMNS + ") VALUES (" + String.join(", ", values) + ")";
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

	private static void store(String key, String value) {
		execute("INSERT INTO metaInformation (key, value) VALUES ('" + key + "', '" + value + "')");
	}

	private static String bankRow(String id, String text, String instant) {
		return "INSERT INTO bankEntries (id, timeStamp, timeStampEpochMillis, avatar, amount, type) VALUES ('" + id + "', " + text + ", " + instant
				+ ", 'Aurora', 1, 'Einlagerung')";
	}

	private static String storageRow(String id, String text, String instant) {
		return "INSERT INTO storageEntries (id, timeStamp, timeStampEpochMillis, avatar, quantity, name, quality, type) VALUES ('" + id + "', " + text + ", " + instant
				+ ", 'Boreas', 3, 'Federn', 100, 'Einlagerung')";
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
		rows.addAll(dump("SELECT id, timeStampEpochMillis, avatar, amount, type FROM bankEntries ORDER BY id", 5));
		rows.addAll(dump("SELECT id, timeStampEpochMillis, avatar, quantity, name, quality, type FROM storageEntries ORDER BY id", 7));
		rows.addAll(storedValues());
		return rows;
	}

	private static List<String> bankRowsWithTheirText() {
		return dump("SELECT id, timeStamp, avatar, amount, type FROM bankEntries ORDER BY id", 5);
	}

	private static List<String> storedValues() {
		return dump("SELECT key, value FROM metaInformation ORDER BY key", 2);
	}

	private static List<String> columnsOf(String table) {
		return dump("SELECT name FROM pragma_table_info('" + table + "') ORDER BY cid", 1);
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

	private static List<String> everyTableAsItStands() {
		List<String> everything = new ArrayList<>(
				dump("SELECT type, name, tbl_name, sql FROM sqlite_master WHERE tbl_name NOT IN ('collection', 'flyway_schema_history') ORDER BY name", 4));
		for (String table : tableNames()) {
			if (!table.equals("collection") && !table.equals("flyway_schema_history")) {
				everything.addAll(everyRowOf(table));
			}
		}
		return everything;
	}

	private static List<String> everyRowOf(String table) {
		return silentThrow(() -> {
			List<String> rows = new ArrayList<>();
			try (Connection c = connection(); Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT * FROM `" + table + "` ORDER BY rowid")) {
				int columns = r.getMetaData().getColumnCount();
				while (r.next()) {
					StringBuilder row = new StringBuilder(table).append(":");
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
				"SELECT m.tbl_name, m.name, i.seqno, i.name || CASE WHEN i.\"desc\" THEN ' DESC' ELSE '' END FROM sqlite_master m, pragma_index_xinfo(m.name) i WHERE i.key = 1 AND m.type = 'index' AND m.sql IS NOT NULL AND m.tbl_name <> 'flyway_schema_history' ORDER BY m.name, i.seqno",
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
