package dev.schoenberg.evergore.protocolParser.database.usage;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.stmt.SelectArg;

import dev.schoenberg.evergore.protocolParser.application.UsageDetailCount;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordReader;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class UsageRecordDatabaseRepository implements UsageRecordRepository, UsageRecordReader {
	private static final String ACCOUNT_COLUMN = "account_key";
	private static final String AT_COLUMN = "at_epoch_millis";
	private static final String WHAT_COLUMN = "what";
	private static final String DETAIL_COLUMN = "detail";
	private static final long ZONE_OFFSET_STEP_MILLIS = 15 * 60 * 1000;

	private final SqliteDatabase database;

	public UsageRecordDatabaseRepository(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public void addAll(List<UsageRecord> batch) {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		database.inTransaction(() -> {
			for (UsageRecord record : batch) {
				records.create(entryOf(record));
			}
			return batch.size();
		});
	}

	@Override
	public Map<String, Map<UsageKind, Integer>> countsSince(Instant from) {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		List<String[]> rows = silentThrow(() -> records
				.queryBuilder()
				.selectRaw(ACCOUNT_COLUMN, WHAT_COLUMN, "count(*)")
				.groupBy(ACCOUNT_COLUMN)
				.groupBy(WHAT_COLUMN)
				.where()
				.ge(AT_COLUMN, from.toEpochMilli())
				.queryRaw()
				.getResults());
		Map<String, Map<UsageKind, Integer>> counts = new HashMap<>();
		for (String[] row : rows) {
			counts.computeIfAbsent(row[0], account -> new EnumMap<>(UsageKind.class)).put(UsageKind.valueOf(row[1]), Integer.parseInt(row[2]));
		}
		return counts;
	}

	@Override
	public Map<String, List<UsageDetailCount>> detailedCountsSince(Instant from) {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		List<String[]> rows = silentThrow(() -> records
				.queryBuilder()
				.selectRaw(ACCOUNT_COLUMN, WHAT_COLUMN, DETAIL_COLUMN, "count(*)")
				.groupBy(ACCOUNT_COLUMN)
				.groupBy(WHAT_COLUMN)
				.groupBy(DETAIL_COLUMN)
				.where()
				.ge(AT_COLUMN, from.toEpochMilli())
				.queryRaw()
				.getResults());
		Map<String, List<UsageDetailCount>> counts = new HashMap<>();
		for (String[] row : rows) {
			counts
					.computeIfAbsent(row[0], account -> new ArrayList<>())
					.add(new UsageDetailCount(UsageKind.valueOf(row[1]), Optional.ofNullable(row[2]), Integer.parseInt(row[3])));
		}
		return counts;
	}

	@Override
	public Map<String, Set<LocalDate>> daysUsedSince(Instant from, ZoneId zone) {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		List<String[]> rows = silentThrow(() -> records
				.queryBuilder()
				.distinct()
				.selectRaw(ACCOUNT_COLUMN, AT_COLUMN + " / " + ZONE_OFFSET_STEP_MILLIS)
				.where()
				.ge(AT_COLUMN, from.toEpochMilli())
				.and()
				.in(WHAT_COLUMN, UsageKind.uses())
				.queryRaw()
				.getResults());
		Map<String, Set<LocalDate>> days = new HashMap<>();
		for (String[] row : rows) {
			LocalDate day = Instant.ofEpochMilli(Long.parseLong(row[1]) * ZONE_OFFSET_STEP_MILLIS).atZone(zone).toLocalDate();
			days.computeIfAbsent(row[0], account -> new HashSet<>()).add(day);
		}
		return days;
	}

	@Override
	public Map<String, Instant> latestUses() {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		List<String[]> rows = silentThrow(() -> records
				.queryBuilder()
				.selectRaw(ACCOUNT_COLUMN, "max(" + AT_COLUMN + ")")
				.groupBy(ACCOUNT_COLUMN)
				.where()
				.in(WHAT_COLUMN, UsageKind.uses())
				.queryRaw()
				.getResults());
		Map<String, Instant> latest = new HashMap<>();
		for (String[] row : rows) {
			latest.put(row[0], Instant.ofEpochMilli(Long.parseLong(row[1])));
		}
		return latest;
	}

	@Override
	public Optional<Instant> firstRecord() {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		String[] row = silentThrow(() -> records.queryBuilder().selectRaw("min(" + AT_COLUMN + ")").queryRawFirst());
		return Optional.ofNullable(row[0]).map(millis -> Instant.ofEpochMilli(Long.parseLong(millis)));
	}

	@Override
	public boolean hasAnsweredTheNotice(String accountKey) {
		Dao<UsageRecordEntry, String> records = database.dao(UsageRecordEntry.class);
		long answers = silentThrow(() -> records.queryBuilder().where().eq(ACCOUNT_COLUMN, new SelectArg(accountKey)).and().eq(WHAT_COLUMN, UsageKind.NOTICE_UNDERSTOOD).countOf());
		return answers > 0;
	}

	private static UsageRecordEntry entryOf(UsageRecord record) {
		return new UsageRecordEntry(record.accountKey(), record.at().toEpochMilli(), record.kind(), record.detail().orElse(null));
	}
}
