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

@EnabledIfSystemProperty(named = "prodSnapshot.check", matches = "true", disabledReason = "on-demand: run with -DprodSnapshot.check=true and a local production snapshot")
class ProductionSnapshotMigrationCheck {
	private static final Path SNAPSHOT = Paths.get(System.getProperty("prodSnapshot.file", "temp.sqlite"));
	private static final Path WORKING_DB = Paths.get("build/tmp/prodSnapshotMigration/temp.sqlite");
	private static final String SEPARATOR = "~|~";
	private static final String INSTANT_COLUMN = "timeStampEpochMillis";
	private static final String LAST_UPDATED_AT = getLastUpdatedAtKey().id;
	private static final List<String> LEDGERS = List.of("bankEntries", "storageEntries");
	private static final DateTimeFormatter TO_THE_SECOND = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private static final Map<String, String> EVERY_ROW = new LinkedHashMap<>();
	static {
		EVERY_ROW.put("bankEntries", "SELECT id, timeStamp, avatar, amount, type FROM bankEntries ORDER BY id");
		EVERY_ROW.put("storageEntries", "SELECT id, timeStamp, avatar, quantity, name, quality, type FROM storageEntries ORDER BY id");
		EVERY_ROW.put("metaInformation", "SELECT key, value FROM metaInformation WHERE key <> '" + LAST_UPDATED_AT + "' ORDER BY key");
	}

	@Test
	void theMigrationKeepsEveryRowOfTheProductionSnapshotByteForByte() {
		copyTheSnapshot();

		Map<String, Integer> countsBefore = counts();
		Map<String, String> digestsBefore = digests();
		assertThat(countsBefore.values()).as("a snapshot with no rows would make any comparison vacuous").allSatisfy(count -> assertThat(count).isPositive());

		migrate();

		assertThat(counts()).isEqualTo(countsBefore);
		assertThat(digests()).isEqualTo(digestsBefore);
		assertThat(tableNames())
				.containsExactlyInAnyOrder("account", "bankEntries", "flyway_schema_history", "metaInformation", "shown_blueprint_movement", "storageEntries", "usage_record");
		List<String> shownMovements = query("SELECT COUNT(*) FROM shown_blueprint_movement");
		List<String> shownMovementColumns = columnsOf("shown_blueprint_movement").stream().filter(column -> !column.equals("id")).toList();
		assertThat(shownMovements).as("the movements the last read of the protocols showed, none before a read").containsExactly("0");
		assertThat(shownMovementColumns)
				.allSatisfy(column -> assertThat(isNotNull("shown_blueprint_movement", column)).describedAs("shown_blueprint_movement.%s is NOT NULL", column).isTrue());
		EVERY_ROW
				.keySet()
				.forEach(table -> requiredColumnsOf(table).forEach(column -> assertThat(isNotNull(table, column)).describedAs("%s.%s is NOT NULL", table, column).isTrue()));
		LEDGERS.forEach(ledger -> assertThat(instantsThatDifferFromTheirTimestamp(ledger)).describedAs("%s rows whose instant is not their timestamp's", ledger).isEmpty());
		assertThat(metaValueOf(LAST_UPDATED_AT)).contains(lastUpdatedInstantNamedByItsBerlinMinute());

		migrate();

		assertThat(counts()).isEqualTo(countsBefore);
		assertThat(digests()).isEqualTo(digestsBefore);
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
		return query("EXPLAIN QUERY PLAN SELECT * FROM `" + ledger + "` WHERE `avatar` = '" + busiestAvatar + "' ORDER BY `timeStampEpochMillis` DESC LIMIT 20 OFFSET 0")
				.stream()
				.map(row -> row.substring(row.lastIndexOf(SEPARATOR) + SEPARATOR.length()))
				.toList();
	}

	private static void migrate() {
		new DatabaseMigration(configurationFor(WORKING_DB.toString()), new LoggerSpy()).migrate();
	}

	private static Map<String, Integer> counts() {
		Map<String, Integer> out = new LinkedHashMap<>();
		EVERY_ROW.forEach((table, everyRow) -> out.put(table, query(everyRow).size()));
		return out;
	}

	private static Map<String, String> digests() {
		Map<String, String> out = new LinkedHashMap<>();
		EVERY_ROW.forEach((table, everyRow) -> out.put(table, digestOf(everyRow)));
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
		return columnsOf(table).stream().filter(column -> !column.equals(INSTANT_COLUMN)).toList();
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
