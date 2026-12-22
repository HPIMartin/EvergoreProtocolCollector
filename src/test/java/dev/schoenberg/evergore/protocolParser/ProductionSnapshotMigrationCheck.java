package dev.schoenberg.evergore.protocolParser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.DoubleStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import dev.schoenberg.evergore.protocolParser.application.EvergoreDataEvaluator;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContribution;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.Contribution;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.GuildContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.WholeGoldShare;
import dev.schoenberg.evergore.protocolParser.database.DatabaseMigration;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.bank.BankDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.metaInformation.MetaInformationDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.storage.ShownBlueprintMovementDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.database.storage.StorageDatabaseRepository;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@EnabledIfSystemProperty(named = "prodSnapshot.check", matches = "true", disabledReason = "on-demand: run with -DprodSnapshot.check=true and a local production snapshot")
class ProductionSnapshotMigrationCheck {
	private static final Path SNAPSHOT = Paths.get(System.getProperty("prodSnapshot.file", "temp.sqlite"));
	private static final Path WORKING_DB = Paths.get("build/tmp/prodSnapshotMigration/temp.sqlite");
	private static final String SEPARATOR = "~|~";
	private static final String INSTANT_COLUMN = "timeStampEpochMillis";
	private static final String GUILD = "the guild";
	private static final String TEXT_COLUMN = "timeStamp";
	private static final String LAST_UPDATED_AT = getLastUpdatedAtKey().id;
	private static final String LAST_UPDATED_TEXT = "last_updated";
	private static final String IS_A_SUM = Stream
			.of("bank_placement_", "bank_withdrawl_", "bank_withdrawal_", "storage_placement_", "storage_withdrawl_", "storage_withdrawal_", "storage_donation_",
					"storage_craft_subsidy_")
			.map(prefix -> "key GLOB '" + prefix + "*'")
			.collect(joining(" OR "));
	private static final String OLD_BANK_WITHDRAWAL = "bank_withdrawl_";
	private static final String OLD_STORAGE_WITHDRAWAL = "storage_withdrawl_";
	private static final BigDecimal FLOATING_POINT_ERROR_IN_THOUSANDTHS = new BigDecimal("0.1");
	private static final List<String> LEDGERS = List.of("bankEntries", "storageEntries");
	private static final List<String> NEVER_EMPTY = List.of("bankEntries", "storageEntries");
	private static final DateTimeFormatter TO_THE_SECOND = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	private static final DateTimeFormatter BERLIN_MINUTE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	private static final Map<String, List<String>> COLUMNS_THAT_MAY_BE_EMPTY = Map
			.of("account", List.of("last_login_epoch_millis"), "usage_record", List.of("id", "detail"), "shown_blueprint_movement", List.of("id"), "stock_reading", List.of("id"),
					"stock_holding", List.of("id", "category"), "restock_threshold", List.of("id"), "stock_page_choice", List.of("id"));

	private static final Map<String, List<String>> LEDGER_COLUMNS = Map
			.of("bankEntries", List.of("id VARCHAR key", "timeStampEpochMillis INTEGER", "avatar VARCHAR", "amount INTEGER", "type VARCHAR"), "storageEntries",
					List.of("id VARCHAR key", "timeStampEpochMillis INTEGER", "avatar VARCHAR", "quantity INTEGER", "name VARCHAR", "quality INTEGER", "type VARCHAR"));

	private static final Map<String, String> EVERY_ROW = new LinkedHashMap<>();
	static {
		EVERY_ROW.put("bankEntries", "SELECT id, " + INSTANT_COLUMN + ", avatar, amount, type FROM bankEntries ORDER BY rowid");
		EVERY_ROW.put("storageEntries", "SELECT id, " + INSTANT_COLUMN + ", avatar, quantity, name, quality, type FROM storageEntries ORDER BY rowid");
		EVERY_ROW
				.put("metaInformation",
						"SELECT key, value FROM metaInformation WHERE key NOT IN ('" + LAST_UPDATED_TEXT + "', '" + LAST_UPDATED_AT + "') AND NOT (" + IS_A_SUM + ") ORDER BY key");
		EVERY_ROW.put("account", "SELECT id, avatar, name_key, password_hash, password_state, role, last_login_epoch_millis FROM account ORDER BY id");
		EVERY_ROW.put("usage_record", "SELECT id, account_key, at_epoch_millis, what, detail FROM usage_record ORDER BY id");
		EVERY_ROW.put("shown_blueprint_movement", "SELECT id, at_epoch_millis, avatar, quantity, item, quality, type FROM shown_blueprint_movement ORDER BY id");
		EVERY_ROW.put("stock_reading", "SELECT id, read_at_epoch_millis, gildenkasse_gold FROM stock_reading ORDER BY id");
		EVERY_ROW.put("stock_holding", "SELECT id, reading_id, storage, item, quality, variant, quantity FROM stock_holding ORDER BY id");
		EVERY_ROW.put("restock_threshold", "SELECT id, item, quality, variant, threshold FROM restock_threshold ORDER BY id");
		EVERY_ROW.put("stock_page_choice", "SELECT id, item, quality, variant, shown FROM stock_page_choice ORDER BY id");
	}

	@Test
	void theMigrationKeepsEveryRowOfTheProductionSnapshotAndEveryTimeAsItsInstant() {
		copyTheSnapshot();

		List<String> tablesToKeep = tablesHeldNow();
		LEDGERS
				.forEach(ledger -> assertThat(instantsThatDifferFromTheirText(ledger))
						.as("before the migration: %s rows whose stored instant is not the one their text names", ledger)
						.isEmpty());
		Map<String, Integer> countsBefore = counts(tablesToKeep);
		Map<String, String> digestsBefore = digests(tablesToKeep);
		List<String> lastUpdatedAt = lastUpdatedInstantTheMigrationOwes();
		assertThat(countsBefore.entrySet())
				.filteredOn(entry -> NEVER_EMPTY.contains(entry.getKey()))
				.as("a snapshot with no rows would make any comparison vacuous")
				.allSatisfy(entry -> assertThat(entry.getValue()).isPositive());

		migrate();

		assertKept(tablesToKeep, countsBefore, digestsBefore);
		assertThat(tableNames()).containsAll(EVERY_ROW.keySet()).contains("flyway_schema_history").hasSize(EVERY_ROW.size() + 1);
		assertThat(counts(tablesHeldNow()).entrySet())
				.filteredOn(entry -> !tablesToKeep.contains(entry.getKey()))
				.as("a table the migration creates holds no row before the first read")
				.allSatisfy(entry -> assertThat(entry.getValue()).isZero());
		EVERY_ROW
				.keySet()
				.forEach(table -> requiredColumnsOf(table).forEach(column -> assertThat(isNotNull(table, column)).describedAs("%s.%s is NOT NULL", table, column).isTrue()));
		LEDGERS.forEach(ledger -> assertThat(shapeOf(ledger)).as("the columns of %s, their types and the key", ledger).isEqualTo(LEDGER_COLUMNS.get(ledger)));
		LEDGERS.forEach(ledger -> assertThat(avatarsReadOutOfTimeOrder(ledger)).as("avatars whose %s rows are not read in the order of time", ledger).isEmpty());
		assertThat(metaValueOf(LAST_UPDATED_TEXT)).as("the stored last_updated, the Berlin minute of the last update").isEmpty();
		assertThat(metaValueOf(LAST_UPDATED_AT)).as("the stored last_updated_at, the instant of the last update").isEqualTo(lastUpdatedAt);

		migrate();

		assertKept(tablesToKeep, countsBefore, digestsBefore);
	}

	@Test
	void theMigrationKeepsEverySumOfTheProductionSnapshotInItsExactUnitUnderItsNewKey() {
		copyTheSnapshot();
		Map<String, String> stored = storedSums();
		assertThat(stored).as("a snapshot with no sums would make the comparison vacuous").isNotEmpty();

		migrate();

		assertThat(sumsNoFloatingPointErrorExplains(stored)).as("stored storage sums further than a tenth of a thousandth of a gold from a whole thousandth").isEmpty();
		assertThat(differences(sumsTheMigrationOwes(stored), storedSums())).as("sums the migration stored otherwise than owed").isEmpty();
	}

	@Test
	void theMigratedProductionSnapshotServesEveryFigureTheReleaseBeforeTheMigrationServed() {
		copyTheSnapshot();
		Map<String, String> stored = storedSums();
		assumeTrue(standInGold(stored), "the snapshot already holds thousandths, so no figure can change through the conversion");

		migrate();

		Map<String, String> served = servedFigures();
		assertThat(served).as("a snapshot with no avatar would make the comparison vacuous").hasSizeGreaterThan(1);
		assertThat(differences(figuresServedFromDoubles(stored, avatarsInServedOrder()), served)).as("served figures the migration changed").isEmpty();
	}

	@Test
	void aRecomputeOverTheMigratedProductionSnapshotRepeatsEverySumAndEveryServedFigure() {
		copyTheSnapshot();
		migrate();
		Map<String, String> migratedSums = storedSums();
		Map<String, String> migratedFigures = servedFigures();

		List<String> failedAvatars = recompute();

		assertThat(failedAvatars).as("avatars whose recompute failed").isEmpty();
		assertThat(differences(migratedFigures, servedFigures())).as("served figures the recompute in exact gold changed").isEmpty();
		assertThat(differences(migratedSums, storedSums())).as("sums the recompute in exact gold changed").isEmpty();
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
				.containsExactly("account_name_key_idx", "bankEntries_avatar_timeStampEpochMillis_idx", "storageEntries_avatar_timeStampEpochMillis_idx",
						"usage_record_account_key_at_epoch_millis_idx");
		assertThat(planOfTheLedgerPage("bankEntries")).containsExactly("SEARCH bankEntries USING INDEX bankEntries_avatar_timeStampEpochMillis_idx (avatar=?)");
		assertThat(planOfTheLedgerPage("storageEntries")).containsExactly("SEARCH storageEntries USING INDEX storageEntries_avatar_timeStampEpochMillis_idx (avatar=?)");
	}

	private static void assertKept(List<String> tables, Map<String, Integer> countsBefore, Map<String, String> digestsBefore) {
		tables.forEach(table -> assertThat(rowsOf(table).size()).as("the number of rows in %s", table).isEqualTo(countsBefore.get(table)));
		tables
				.forEach(table -> assertThat(digestOf(rowsOf(table)))
						.as("the SHA-256 over every row of %s: a row changed%s", table,
								LEDGERS.contains(table) ? ", its instant is not the one its text named, or the stored order of the rows changed" : "")
						.isEqualTo(digestsBefore.get(table)));
	}

	private static Map<String, String> storedSums() {
		Map<String, String> sums = new LinkedHashMap<>();
		query("SELECT key, value FROM metaInformation WHERE " + IS_A_SUM + " ORDER BY key").forEach(row -> {
			String[] cells = row.split(Pattern.quote(SEPARATOR), 2);
			sums.put(cells[0], cells[1]);
		});
		return sums;
	}

	private static boolean standInGold(Map<String, String> sums) {
		return sums.keySet().stream().anyMatch(key -> key.startsWith(OLD_BANK_WITHDRAWAL) || key.startsWith(OLD_STORAGE_WITHDRAWAL));
	}

	private static Map<String, String> sumsTheMigrationOwes(Map<String, String> stored) {
		if (!standInGold(stored)) {
			return stored;
		}
		Map<String, String> owed = new LinkedHashMap<>();
		stored.forEach((key, value) -> owed.put(newKeyOf(key), key.startsWith("storage_") ? nearestThousandthOf(value).toPlainString() : value));
		return owed;
	}

	private static String newKeyOf(String key) {
		if (key.startsWith(OLD_BANK_WITHDRAWAL)) {
			return "bank_withdrawal_" + key.substring(OLD_BANK_WITHDRAWAL.length());
		}
		return key.startsWith(OLD_STORAGE_WITHDRAWAL) ? "storage_withdrawal_" + key.substring(OLD_STORAGE_WITHDRAWAL.length()) : key;
	}

	private static BigDecimal nearestThousandthOf(String gold) {
		return new BigDecimal(gold).movePointRight(3).setScale(0, RoundingMode.HALF_UP);
	}

	private static List<String> sumsNoFloatingPointErrorExplains(Map<String, String> stored) {
		if (!standInGold(stored)) {
			return List.of();
		}
		return stored
				.entrySet()
				.stream()
				.filter(sum -> sum.getKey().startsWith("storage_"))
				.filter(sum -> new BigDecimal(sum.getValue())
						.movePointRight(3)
						.subtract(nearestThousandthOf(sum.getValue()))
						.abs()
						.compareTo(FLOATING_POINT_ERROR_IN_THOUSANDTHS) > 0)
				.map(sum -> sum.getKey() + ": " + sum.getValue())
				.toList();
	}

	private static List<String> differences(Map<String, String> before, Map<String, String> after) {
		SortedSet<String> keys = new TreeSet<>(before.keySet());
		keys.addAll(after.keySet());
		return keys.stream().filter(key -> !Objects.equals(before.get(key), after.get(key))).map(key -> key + ": before " + before.get(key) + ", after " + after.get(key)).toList();
	}

	private static Map<String, String> figuresServedFromDoubles(Map<String, String> stored, List<String> avatars) {
		Map<String, String> figures = new LinkedHashMap<>();
		double[] guild = new double[6];
		avatars.forEach(avatar -> {
			double[] sums = Stream
					.of("bank_placement_", OLD_BANK_WITHDRAWAL, "storage_placement_", OLD_STORAGE_WITHDRAWAL, "storage_donation_", "storage_craft_subsidy_")
					.mapToDouble(prefix -> Double.parseDouble(stored.get(prefix + avatar)))
					.toArray();
			for (int sum = 0; sum < sums.length; sum++) {
				guild[sum] += sums[sum];
			}
			figures.put(avatar, roundedFrom(sums));
		});
		figures.put(GUILD, roundedFrom(guild));
		return figures;
	}

	private static String roundedFrom(double[] sums) {
		double net = sums[0] - sums[1] + sums[2] - sums[3];
		return DoubleStream
				.of(sums[0], sums[1], sums[2], sums[3], net, sums[4], sums[5], sums[2] + sums[4] - sums[5] - sums[3], net + sums[4] - sums[5])
				.mapToLong(exact -> exact < 0 ? -Math.round(-exact) : Math.round(exact))
				.boxed()
				.toList()
				.toString();
	}

	private static List<String> avatarsInServedOrder() {
		return overTheWorkingCopy(database -> contributionsOf(database).avatars().stream().map(AvatarContribution::avatar).toList());
	}

	private static Map<String, String> servedFigures() {
		return overTheWorkingCopy(database -> {
			GuildContributions guild = contributionsOf(database);
			Map<String, String> figures = new LinkedHashMap<>();
			guild.avatars().forEach(avatar -> figures.put(avatar.avatar(), figuresOf(avatar.contribution())));
			figures.put(GUILD, figuresOf(guild.total()));
			return figures;
		});
	}

	private static String figuresOf(Optional<Contribution> contribution) {
		return contribution.map(Contribution::inWholeGold).map(shown -> {
			WholeGoldShare share = shown.guildShare().orElseThrow();
			return List
					.of(shown.bankDeposited(), shown.bankWithdrawn(), shown.storageDeposited(), shown.storageWithdrawn(), shown.net(), share.donation(), share.craftSubsidy(),
							share.storageValue(), share.balance())
					.toString();
		}).orElse("not computed yet");
	}

	private static GuildContributions contributionsOf(SqliteDatabase database) {
		BankDatabaseRepository bank = new BankDatabaseRepository(database);
		StorageDatabaseRepository storage = new StorageDatabaseRepository(database);
		return new AvatarContributions(new KnownAvatars(bank, storage), new MetaInformationDatabaseRepository(database), bank, storage).ofEveryKnownAvatar();
	}

	private static List<String> recompute() {
		return overTheWorkingCopy(database -> {
			MetaInformationDatabaseRepository meta = new MetaInformationDatabaseRepository(database);
			BankDatabaseRepository bank = new BankDatabaseRepository(database);
			StorageDatabaseRepository storage = new StorageDatabaseRepository(database);
			ShownBlueprintMovementDatabaseRepository shown = new ShownBlueprintMovementDatabaseRepository(database, meta);
			return new EvergoreDataEvaluator(meta, storage, bank, new KnownAvatars(bank, storage), shown, Clock.systemUTC(), new LoggerSpy()).evaluateData().failedAvatarNames();
		});
	}

	private static <T> T overTheWorkingCopy(Function<SqliteDatabase, T> reading) {
		try (SqliteDatabase database = SqliteDatabase.open(configurationFor(WORKING_DB.toString()), () -> {}, new LoggerSpy())) {
			return reading.apply(database);
		}
	}

	private static List<String> avatarsReadOutOfTimeOrder(String ledger) {
		return query("SELECT DISTINCT avatar FROM " + ledger).stream().filter(avatar -> {
			String rowsOfTheAvatar = "SELECT * FROM `" + ledger + "` WHERE `avatar` = '" + avatar.replace("'", "''") + "'";
			return !query(rowsOfTheAvatar).equals(query(rowsOfTheAvatar + " ORDER BY `" + INSTANT_COLUMN + "`, rowid"));
		}).toList();
	}

	private static List<String> shapeOf(String table) {
		return query("SELECT name || ' ' || type || CASE WHEN pk THEN ' key' ELSE '' END FROM pragma_table_info('" + table + "') ORDER BY cid");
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
		tables.forEach(table -> out.put(table, rowsOf(table).size()));
		return out;
	}

	private static Map<String, String> digests(List<String> tables) {
		Map<String, String> out = new LinkedHashMap<>();
		tables.forEach(table -> out.put(table, digestOf(rowsOf(table))));
		return out;
	}

	private static String digestOf(List<String> rows) {
		return silentThrow(() -> {
			MessageDigest sha = MessageDigest.getInstance("SHA-256");
			for (String row : rows) {
				sha.update((row + "\n").getBytes("UTF-8"));
			}
			StringBuilder hex = new StringBuilder();
			for (byte digested : sha.digest()) {
				hex.append(String.format("%02x", digested));
			}
			return hex.toString();
		});
	}

	private static List<String> rowsOf(String table) {
		String everyRow = EVERY_ROW.get(table);
		if (!holdsTheText(table)) {
			return query(everyRow);
		}
		return query(everyRow.replace(INSTANT_COLUMN, TEXT_COLUMN)).stream().map(ProductionSnapshotMigrationCheck::withTheInstantOfItsText).toList();
	}

	private static String withTheInstantOfItsText(String row) {
		String[] cells = row.split(Pattern.quote(SEPARATOR), 3);
		return String.join(SEPARATOR, cells[0], String.valueOf(instantOf(cells[1])), cells[2]);
	}

	private static List<String> instantsThatDifferFromTheirText(String ledger) {
		if (!holdsTheText(ledger) || !columnsOf(ledger).contains(INSTANT_COLUMN)) {
			return List.of();
		}
		return query("SELECT id, " + TEXT_COLUMN + ", " + INSTANT_COLUMN + " FROM " + ledger + " WHERE " + INSTANT_COLUMN + " IS NOT NULL").stream().filter(row -> {
			String[] cells = row.split(Pattern.quote(SEPARATOR));
			return !String.valueOf(instantOf(cells[1])).equals(cells[2]);
		}).toList();
	}

	private static boolean holdsTheText(String table) {
		return LEDGERS.contains(table) && columnsOf(table).contains(TEXT_COLUMN);
	}

	private static List<String> metaValueOf(String key) {
		return query("SELECT value FROM metaInformation WHERE key = '" + key + "'");
	}

	private static List<String> lastUpdatedInstantTheMigrationOwes() {
		List<String> stored = metaValueOf(LAST_UPDATED_AT);
		List<String> texts = metaValueOf(LAST_UPDATED_TEXT);
		if (texts.isEmpty()) {
			return stored;
		}
		LocalDateTime berlinMinute = LocalDateTime.parse(texts.get(0), BERLIN_MINUTE);
		boolean namesItsText = stored.stream().allMatch(instant -> LocalDateTime.ofInstant(getLastUpdatedAtKey().deserialize(instant), APP_ZONE).equals(berlinMinute));
		return namesItsText && !stored.isEmpty() ? stored : List.of(getLastUpdatedAtKey().serialize(berlinMinute.atZone(APP_ZONE).toInstant()));
	}

	private static long instantOf(String storedTimestamp) {
		long seconds = LocalDateTime.parse(storedTimestamp.substring(0, 19), TO_THE_SECOND).toEpochSecond(ZoneOffset.UTC);
		return seconds * 1000 + (storedTimestamp.length() > 20 ? Long.parseLong(storedTimestamp.substring(20)) : 0);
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
