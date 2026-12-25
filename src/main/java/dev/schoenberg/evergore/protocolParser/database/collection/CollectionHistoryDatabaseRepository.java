package dev.schoenberg.evergore.protocolParser.database.collection;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.SelectArg;

import dev.schoenberg.evergore.protocolParser.application.CollectionHistory;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.ProtocolsStep;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RecomputeOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class CollectionHistoryDatabaseRepository implements CollectionHistory {
	private static final String STARTED_AT_COLUMN = "started_at_epoch_millis";
	private static final String PROTOCOLS_COLUMN = "protocols";
	private static final String PROTOCOLS_AT_COLUMN = "protocols_at_epoch_millis";
	private static final String RECOMPUTE_COLUMN = "recompute";
	private static final String RECOMPUTE_AT_COLUMN = "recompute_at_epoch_millis";
	private static final String STOCK_COLUMN = "stock";
	private static final String STOCK_AT_COLUMN = "stock_at_epoch_millis";

	private final SqliteDatabase database;

	public CollectionHistoryDatabaseRepository(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public void keep(KeptCollection collection) {
		Dao<CollectionEntry, String> collections = database.dao(CollectionEntry.class);
		database.inTransaction(() -> {
			CollectionEntry entry = entryOf(collection);
			Optional<CollectionEntry> held = collections.queryBuilder().where().eq(STARTED_AT_COLUMN, new SelectArg(entry.startedAtEpochMillis)).query().stream().findFirst();
			if (held.isPresent()) {
				entry.id = held.get().id;
				return collections.update(entry);
			}
			return collections.create(entry);
		});
	}

	@Override
	public void withdraw(Instant start) {
		Dao<CollectionEntry, String> collections = database.dao(CollectionEntry.class);
		database.inTransaction(() -> {
			var withdrawn = collections.deleteBuilder();
			withdrawn.where().eq(STARTED_AT_COLUMN, new SelectArg(start.toEpochMilli()));
			return withdrawn.delete();
		});
	}

	@Override
	public List<KeptCollection> newest(int count) {
		Dao<CollectionEntry, String> collections = database.dao(CollectionEntry.class);
		return silentThrow(() -> collections.queryBuilder().orderBy(STARTED_AT_COLUMN, false).limit((long) count).query())
				.stream()
				.map(CollectionHistoryDatabaseRepository::collectionOf)
				.toList();
	}

	@Override
	public RunDates runDates() {
		Dao<CollectionEntry, String> collections = database.dao(CollectionEntry.class);
		return new RunDates(latestMoment(collections, PROTOCOLS_COLUMN, PROTOCOLS_AT_COLUMN, entry -> entry.protocolsAtEpochMillis, ProtocolsOutcome.STORED.name()),
				latestMoment(collections, PROTOCOLS_COLUMN, PROTOCOLS_AT_COLUMN, entry -> entry.protocolsAtEpochMillis, ProtocolsOutcome.NOT_READ.name(),
						ProtocolsOutcome.NOT_STORED.name()),
				latestMoment(collections, RECOMPUTE_COLUMN, RECOMPUTE_AT_COLUMN, entry -> entry.recomputeAtEpochMillis, RecomputeOutcome.SUCCEEDED.name()),
				latestMoment(collections, RECOMPUTE_COLUMN, RECOMPUTE_AT_COLUMN, entry -> entry.recomputeAtEpochMillis, RecomputeOutcome.FAILED.name()),
				latestMoment(collections, STOCK_COLUMN, STOCK_AT_COLUMN, entry -> entry.stockAtEpochMillis, StockOutcome.NOT_READ.name()));
	}

	private static Optional<Instant> latestMoment(Dao<CollectionEntry, String> collections, String outcomeColumn, String momentColumn, Function<CollectionEntry, Long> momentOf,
			String... outcomes) {
		return silentThrow(() -> {
			QueryBuilder<CollectionEntry, String> latest = collections.queryBuilder();
			latest.orderBy(momentColumn, false);
			latest.where().in(outcomeColumn, (Object[]) outcomes);
			return Optional.ofNullable(latest.queryForFirst()).map(momentOf).map(Instant::ofEpochMilli);
		});
	}

	private static CollectionEntry entryOf(KeptCollection collection) {
		CollectionEntry entry = new CollectionEntry();
		entry.startedAtEpochMillis = collection.startedAt().toEpochMilli();
		entry.kind = collection.kind().name();
		collection.protocols().ifPresent(step -> {
			entry.protocols = step.outcome().name();
			entry.protocolsAtEpochMillis = step.at().toEpochMilli();
			step.added().ifPresent(added -> {
				entry.bankAdded = added.bank();
				entry.storageAdded = added.storage();
			});
		});
		collection.recompute().ifPresent(step -> {
			entry.recompute = step.outcome().name();
			entry.recomputeAtEpochMillis = step.at().toEpochMilli();
		});
		collection.stock().ifPresent(step -> {
			entry.stock = step.outcome().name();
			entry.stockAtEpochMillis = step.at().toEpochMilli();
		});
		collection.endedAt().ifPresent(end -> entry.endedAtEpochMillis = end.toEpochMilli());
		return entry;
	}

	private static KeptCollection collectionOf(CollectionEntry entry) {
		Optional<ProtocolsStep> protocols = Optional
				.ofNullable(entry.protocols)
				.map(outcome -> new ProtocolsStep(ProtocolsOutcome.valueOf(outcome), Instant.ofEpochMilli(entry.protocolsAtEpochMillis),
						Optional.ofNullable(entry.bankAdded).map(bank -> new MovementsAdded(bank, entry.storageAdded))));
		Optional<Step<RecomputeOutcome>> recompute = Optional
				.ofNullable(entry.recompute)
				.map(outcome -> new Step<>(RecomputeOutcome.valueOf(outcome), Instant.ofEpochMilli(entry.recomputeAtEpochMillis)));
		Optional<Step<StockOutcome>> stock = Optional
				.ofNullable(entry.stock)
				.map(outcome -> new Step<>(StockOutcome.valueOf(outcome), Instant.ofEpochMilli(entry.stockAtEpochMillis)));
		return new KeptCollection(Instant.ofEpochMilli(entry.startedAtEpochMillis), CollectionKind.valueOf(entry.kind), protocols, recompute, stock,
				Optional.ofNullable(entry.endedAtEpochMillis).map(Instant::ofEpochMilli));
	}
}
