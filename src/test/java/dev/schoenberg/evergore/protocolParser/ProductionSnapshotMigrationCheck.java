package dev.schoenberg.evergore.protocolParser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import dev.schoenberg.evergore.protocolParser.database.DatabaseMigration;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedKey;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

@EnabledIfSystemProperty(named = "prodSnapshot.check", matches = "true", disabledReason = "on-demand: run with -DprodSnapshot.check=true and a local production snapshot")
class ProductionSnapshotMigrationCheck {
	private static final Path SNAPSHOT = Paths.get(System.getProperty("prodSnapshot.file", "temp.sqlite"));
	private static final Path WORKING_DB = Paths.get("build/tmp/prodSnapshotMigration/temp.sqlite");
	private static final String SEPARATOR = "~|~";
	private static final String INSTANT_COLUMN = "timeStampEpochMillis";
	private static final String LAST_UPDATED_AT = getLastUpdatedAtKey().id;
	private static final List<String> LEDGERS = List.of("bankEntries", "storageEntries");
	private static final List<String> NEVER_EMPTY = List.of("bankEntries", "storageEntries", "metaInformation", "usage_record");
	private static final DateTimeFormatter TO_THE_SECOND = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private static final Map<String, List<String>> COLUMNS_THAT_MAY_BE_EMPTY = Map
			.of("bankEntries", List.of(INSTANT_COLUMN), "storageEntries", List.of(INSTANT_COLUMN), "account", List.of("last_login_epoch_millis"), "usage_record",
					List.of("id", "detail"), "shown_blueprint_movement", List.of("id"), "stock_reading", List.of("id"), "stock_holding", List.of("id"), "restock_threshold",
					List.of("id"));

	private static final Map<String, String> EVERY_ROW = new LinkedHashMap<>();
	static {
		EVERY_ROW.put("bankEntries", "SELECT id, timeStamp, avatar, amount, type FROM bankEntries ORDER BY id");
		EVERY_ROW.put("storageEntries", "SELECT id, timeStamp, avatar, quantity, name, quality, type FROM storageEntries ORDER BY id");
		EVERY_ROW.put("metaInformation", "SELECT key, value FROM metaInformation WHERE key <> '" + LAST_UPDATED_AT + "' ORDER BY key");
		EVERY_ROW.put("account", "SELECT id, avatar, name_key, password_hash, password_state, role, last_login_epoch_millis FROM account ORDER BY id");
		EVERY_ROW.put("usage_record", "SELECT id, account_key, at_epoch_millis, what, detail FROM usage_record ORDER BY id");
		EVERY_ROW.put("shown_blueprint_movement", "SELECT id, at_epoch_millis, avatar, quantity, item, quality, type FROM shown_blueprint_movement ORDER BY id");
		EVERY_ROW.put("stock_reading", "SELECT id, read_at_epoch_millis, gildenkasse_gold FROM stock_reading ORDER BY id");
		EVERY_ROW.put("stock_holding", "SELECT id, reading_id, storage, item, quality, variant, quantity FROM stock_holding ORDER BY id");
		EVERY_ROW.put("restock_threshold", "SELECT id, item, quality, variant, threshold FROM restock_threshold ORDER BY id");
	}

	@Test
	void theMigrationKeepsEveryRowOfTheProductionSnapshotByteForByte() {
		copyTheSnapshot();

		List<String> tablesToKeep = tablesHeldNow();
		Map<String, Integer> countsBefore = counts(tablesToKeep);
		Map<String, String> digestsBefore = digests(tablesToKeep);
		assertThat(countsBefore.entrySet())
				.filteredOn(entry -> NEVER_EMPTY.contains(entry.getKey()))
				.as("a snapshot with no rows would make any comparison vacuous")
				.allSatisfy(entry -> assertThat(entry.getValue()).isPositive());

		migrate();

		assertThat(counts(tablesToKeep)).isEqualTo(countsBefore);
		assertThat(digests(tablesToKeep)).isEqualTo(digestsBefore);
		assertThat(tableNames()).containsAll(EVERY_ROW.keySet()).contains("flyway_schema_history").hasSize(EVERY_ROW.size() + 1);
		assertThat(counts(tablesHeldNow()).entrySet())
				.filteredOn(entry -> !tablesToKeep.contains(entry.getKey()))
				.as("a table the migration creates holds no row before the first read")
				.allSatisfy(entry -> assertThat(entry.getValue()).isZero());
		EVERY_ROW
				.keySet()
				.forEach(table -> requiredColumnsOf(table).forEach(column -> assertThat(isNotNull(table, column)).describedAs("%s.%s is NOT NULL", table, column).isTrue()));
		LEDGERS.forEach(ledger -> assertThat(instantsThatDifferFromTheirTimestamp(ledger)).describedAs("%s rows whose instant is not their timestamp's", ledger).isEmpty());
		assertThat(metaValueOf(LAST_UPDATED_AT)).contains(lastUpdatedInstantNamedByItsBerlinMinute());

		migrate();

		assertThat(counts(tablesToKeep)).isEqualTo(countsBefore);
		assertThat(digests(tablesToKeep)).isEqualTo(digestsBefore);
	}

	@Test
	void theMigratedProductionSnapshotsAccountTableTakesTheTraderRoleAndStillRefusesAnyOtherValue() {
		copyTheSnapshot();

		migrate();

		execute("INSERT INTO account (id, avatar, name_key, password_hash, password_state, role) VALUES ('trader-check', 'Trader Check', 'trader-check', 'hash', 'CHOSEN', 'TRADER')");
		List<String> storedRoles = query("SELECT role FROM account WHERE id = 'trader-check'");
		Throwable refusal = catchThrowable(() -> execute(
				"INSERT INTO account (id, avatar, name_key, password_hash, password_state, role) VALUES ('owner-check', 'Owner Check', 'owner-check', 'hash', 'CHOSEN', 'OWNER')"));
		assertThat(storedRoles).containsExactly("TRADER");
		assertThat(refusal).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void theMigratedProductionSnapshotsUsageRecordsTakeTheStockViewAndStillRefuseAnyOtherKind() {
		copyTheSnapshot();

		migrate();

		Throwable taking = catchThrowable(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('stock-check', 1, 'VIEW_STOCK')"));
		Throwable refusal = catchThrowable(() -> execute("INSERT INTO usage_record (account_key, at_epoch_millis, what) VALUES ('stock-check', 1, 'VIEW_CASTLE')"));
		List<String> storedKinds = query("SELECT what FROM usage_record WHERE account_key = 'stock-check'");
		assertThat(taking).isNull();
		assertThat(storedKinds).containsExactly("VIEW_STOCK");
		assertThat(refusal).hasMessageContaining("CHECK constraint failed");
	}

	@Test
	void theMigratedProductionSnapshotReadsAnAvatarsLedgerPageThroughTheIndex() {
		copyTheSnapshot();

		migrate();

		assertThat(query("SELECT name FROM sqlite_master WHERE type = 'index' AND sql IS NOT NULL AND tbl_name <> 'flyway_schema_history' ORDER BY name"))
				.containsExactly("account_name_key_idx", "bankEntries_avatar_timeStampEpochMillis_idx", "bankEntries_avatar_timeStamp_idx",
						"storageEntries_avatar_timeStampEpochMillis_idx", "storageEntries_avatar_timeStamp_idx", "usage_record_account_key_at_epoch_millis_idx");
		assertThat(planOfTheLedgerPage("bankEntries")).containsExactly("SEARCH bankEntries USING INDEX bankEntries_avatar_timeStampEpochMillis_idx (avatar=?)");
		assertThat(planOfTheLedgerPage("storageEntries")).containsExactly("SEARCH storageEntries USING INDEX storageEntries_avatar_timeStampEpochMillis_idx (avatar=?)");
	}

	private static void copyTheSnapshot() {
		silentThrow(() -> {
			assertThat(SNAPSHOT).as("the opt-in was given but no snapshot is there to migrate").exists();
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			Files.copy(SNAPSHOT, WORKING_DB);
			return null;
		});
	}

	private static List<String> planOfTheLedgerPage(String ledger) {
		String busiestAvatar = query("SELECT avatar FROM " + ledger + " GROUP BY avatar ORDER BY count(*) DESC LIMIT 1").get(0);
		return query("EXPLAIN QUERY PLAN SELECT * FROM `" + ledger + "` WHERE `avatar` = '" + busiestAvatar.replace("'", "''")
				+ "' ORDER BY `timeStampEpochMillis` DESC LIMIT 20 OFFSET 0").stream().map(row -> row.substring(row.lastIndexOf(SEPARATOR) + SEPARATOR.length())).toList();
	}

	private static void migrate() {
		new DatabaseMigration(configurationFor(WORKING_DB.toString()), new LoggerSpy()).migrate();
	}

	private static List<String> tablesHeldNow() {
		List<String> held = tableNames();
		return EVERY_ROW.keySet().stream().filter(held::contains).toList();
	}

	private static Map<String, Integer> counts(List<String> tables) {
		Map<String, Integer> out = new LinkedHashMap<>();
		tables.forEach(table -> out.put(table, query(EVERY_ROW.get(table)).size()));
		return out;
	}

	private static Map<String, String> digests(List<String> tables) {
		Map<String, String> out = new LinkedHashMap<>();
		tables.forEach(table -> out.put(table, digestOf(EVERY_ROW.get(table))));
		return out;
	}

	private static String digestOf(String everyRow) {
		return silentThrow(() -> {
			MessageDigest sha = MessageDigest.getInstance("SHA-256");
			for (String row : query(everyRow)) {
				sha.update((row + "\n").getBytes("UTF-8"));
			}
			StringBuilder hex = new StringBuilder();
			for (byte digested : sha.digest()) {
				hex.append(String.format("%02x", digested));
			}
			return hex.toString();
		});
	}

	private static List<String> instantsThatDifferFromTheirTimestamp(String ledger) {
		return query("SELECT id, timeStamp, " + INSTANT_COLUMN + " FROM " + ledger + " ORDER BY id").stream().filter(row -> {
			String[] cells = row.split(Pattern.quote(SEPARATOR));
			return !String.valueOf(instantOf(cells[1])).equals(cells[2]);
		}).toList();
	}

	private static List<String> metaValueOf(String key) {
		return query("SELECT value FROM metaInformation WHERE key = '" + key + "'");
	}

	private static String lastUpdatedInstantNamedByItsBerlinMinute() {
		LocalDateTime berlinMinute = getLastUpdatedKey().deserialize(metaValueOf(getLastUpdatedKey().id).get(0));
		return getLastUpdatedAtKey().serialize(berlinMinute.atZone(APP_ZONE).toInstant());
	}

	private static long instantOf(String storedTimestamp) {
		long seconds = LocalDateTime.parse(storedTimestamp.substring(0, 19), TO_THE_SECOND).toEpochSecond(ZoneOffset.UTC);
		return seconds * 1000 + Long.parseLong(storedTimestamp.substring(20));
	}

	private static List<String> tableNames() {
		return query("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name");
	}

	private static List<String> columnsOf(String table) {
		return query("SELECT name FROM pragma_table_info('" + table + "')");
	}

	private static List<String> requiredColumnsOf(String table) {
		List<String> mayBeEmpty = COLUMNS_THAT_MAY_BE_EMPTY.getOrDefault(table, List.of());
		return columnsOf(table).stream().filter(column -> !mayBeEmpty.contains(column)).toList();
	}

	private static void execute(String sql) {
		silentThrow(() -> {
			try (Connection c = connection(); Statement s = c.createStatement()) {
				s.executeUpdate(sql);
			}
			return null;
		});
	}

	private static boolean isNotNull(String table, String column) {
		return "1".equals(query("SELECT \"notnull\" FROM pragma_table_info('" + table + "') WHERE name = '" + column + "'").get(0));
	}

	private static List<String> query(String sql) {
		return silentThrow(() -> {
			List<String> rows = new ArrayList<>();
			try (Connection c = connection(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
				ResultSetMetaData meta = r.getMetaData();
				while (r.next()) {
					StringBuilder row = new StringBuilder();
					for (int column = 1; column <= meta.getColumnCount(); column++) {
						if (column > 1) {
							row.append(SEPARATOR);
						}
						row.append(r.getString(column));
					}
					rows.add(row.toString());
				}
			}
			return rows;
		});
	}

	private static Connection connection() throws Exception {
		return DriverManager.getConnection("jdbc:sqlite:" + WORKING_DB);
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
