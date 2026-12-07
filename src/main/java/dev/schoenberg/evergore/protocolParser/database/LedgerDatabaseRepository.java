package dev.schoenberg.evergore.protocolParser.database;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.GenericRawResults;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.SelectArg;

import dev.schoenberg.evergore.protocolParser.LogText;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.LedgerRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.LedgerSort;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType;
import dev.schoenberg.evergore.protocolParser.exceptions.NoElementFound;

import static dev.schoenberg.evergore.protocolParser.businessLogic.base.SortDirection.ASCENDING;
import static dev.schoenberg.evergore.protocolParser.database.LedgerDatabaseEntry.AVATAR_COLUMN;
import static dev.schoenberg.evergore.protocolParser.database.LedgerDatabaseEntry.ID_COLUMN;
import static dev.schoenberg.evergore.protocolParser.database.LedgerDatabaseEntry.INSTANT_COLUMN;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static java.util.stream.Collectors.toMap;

public abstract class LedgerDatabaseRepository<E, R extends LedgerDatabaseEntry, K> implements LedgerRepository<E, K> {
	private final SqliteDatabase database;
	private final Class<R> rowType;
	private final TransferTypeDatabaseVisitor transferTypeVisitor = new TransferTypeDatabaseVisitor();

	protected LedgerDatabaseRepository(SqliteDatabase database, Class<R> rowType) {
		this.database = database;
		this.rowType = rowType;
	}

	@Override
	public List<E> getAllFor(String avatar, LedgerSort<K> sort, long page, long size) {
		List<R> result = silentThrow(() -> orderedBy(sort, rows().queryBuilder()).limit(size).offset(page * size).where().eq(AVATAR_COLUMN, new SelectArg(avatar)).query());

		if (result.isEmpty()) {
			throw new NoElementFound(avatar);
		}

		return toEntries(result);
	}

	@Override
	public List<E> getAllFor(String avatar) {
		List<R> result = silentThrow(() -> rows().queryBuilder().where().eq(AVATAR_COLUMN, new SelectArg(avatar)).query());

		return toEntries(result);
	}

	@Override
	public long countFor(String avatar) {
		return silentThrow(() -> rows().queryBuilder().where().eq(AVATAR_COLUMN, new SelectArg(avatar)).countOf());
	}

	@Override
	public List<E> getAllSince(Instant timestampInclusive) {
		List<R> result = silentThrow(() -> rows().queryBuilder().where().ge(INSTANT_COLUMN, timestampInclusive.toEpochMilli()).query());

		return toEntries(result);
	}

	@Override
	public void add(List<E> newEntries) {
		Dao<R, String> rows = rows();
		List<R> newRows = newEntries.stream().map(this::toRow).toList();
		if (newRows.isEmpty()) {
			return;
		}
		database.inTransaction(() -> {
			for (R row : newRows) {
				rows.create(row);
			}
			return null;
		});
	}

	@Override
	public List<String> getAllDifferentAvatars() {
		List<R> avatars = silentThrow(() -> rows().queryBuilder().distinct().selectColumns(AVATAR_COLUMN).query());
		return avatars.stream().map(row -> row.avatar).toList();
	}

	@Override
	public Map<String, Instant> latestTimestampPerAvatar() {
		Dao<R, String> rows = rows();
		String newestPerAvatar = "SELECT " + AVATAR_COLUMN + ", MAX(" + INSTANT_COLUMN + ") AS " + INSTANT_COLUMN + " FROM " + rows.getTableName() + " GROUP BY " + AVATAR_COLUMN;

		return silentThrow(() -> {
			GenericRawResults<R> newest = rows.queryRaw(newestPerAvatar, rows.getRawRowMapper());
			try {
				return newest.getResults().stream().collect(toMap(row -> row.avatar, LedgerDatabaseRepository::instantOf));
			} finally {
				newest.close();
			}
		});
	}

	protected abstract SortColumn columnOf(K key);

	protected abstract E toEntry(R row);

	protected abstract R toRow(E entry);

	protected static Instant instantOf(LedgerDatabaseEntry row) {
		if (row.timeStampEpochMillis == null) {
			throw new IllegalStateException("Ledger row " + row.id + " of " + LogText.quoted(row.avatar) + " has no instant beside its text " + row.timeStamp);
		}
		return Instant.ofEpochMilli(row.timeStampEpochMillis);
	}

	protected TransferType transferTypeOf(R row) {
		return transferTypeVisitor.convert(row.type);
	}

	protected String storedFormOf(TransferType type) {
		return transferTypeVisitor.convert(type);
	}

	private QueryBuilder<R, String> orderedBy(LedgerSort<K> sort, QueryBuilder<R, String> query) {
		SortColumn column = columnOf(sort.key());
		boolean ascending = sort.direction() == ASCENDING;
		if (column.inGermanOrder()) {
			query.orderByRaw(column.name() + " COLLATE " + GermanOrderCollation.NAME + (ascending ? " ASC" : " DESC"));
		} else {
			query.orderBy(column.name(), ascending);
		}
		if (!column.name().equals(INSTANT_COLUMN)) {
			query.orderBy(INSTANT_COLUMN, false);
		}
		return query.orderBy(ID_COLUMN, true);
	}

	private Dao<R, String> rows() {
		return database.dao(rowType);
	}

	private List<E> toEntries(List<R> rows) {
		return rows.stream().map(this::toEntry).toList();
	}
}
