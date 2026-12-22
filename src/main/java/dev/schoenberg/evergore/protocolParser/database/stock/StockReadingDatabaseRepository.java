package dev.schoenberg.evergore.protocolParser.database.stock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.stmt.SelectArg;

import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class StockReadingDatabaseRepository implements StockReadings {
	private static final String ID_COLUMN = "id";
	private static final String READ_AT_COLUMN = "read_at_epoch_millis";
	private static final String READING_COLUMN = "reading_id";

	private final SqliteDatabase database;

	public StockReadingDatabaseRepository(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public void keep(StockReading reading) {
		Dao<StockReadingEntry, String> readings = database.dao(StockReadingEntry.class);
		Dao<StockHoldingEntry, String> holdings = database.dao(StockHoldingEntry.class);
		database.inTransaction(() -> {
			StockReadingEntry entry = new StockReadingEntry(reading.readAt().toEpochMilli(), reading.gildenkasse());
			readings.create(entry);
			for (StockHolding holding : reading.holdings()) {
				holdings.create(entryOf(entry.id, holding));
			}
			return reading.holdings().size();
		});
	}

	@Override
	public Optional<StockReading> newest() {
		Dao<StockReadingEntry, String> readings = database.dao(StockReadingEntry.class);
		return silentThrow(() -> readings.queryBuilder().orderBy(READ_AT_COLUMN, false).limit(1L).query()).stream().findFirst().map(this::readingOf);
	}

	@Override
	public Optional<StockReading> at(Instant readAt) {
		Dao<StockReadingEntry, String> readings = database.dao(StockReadingEntry.class);
		return silentThrow(() -> readings.queryBuilder().where().eq(READ_AT_COLUMN, new SelectArg(readAt.toEpochMilli())).query()).stream().findFirst().map(this::readingOf);
	}

	@Override
	public List<Instant> moments() {
		Dao<StockReadingEntry, String> readings = database.dao(StockReadingEntry.class);
		return silentThrow(() -> readings.queryBuilder().orderBy(READ_AT_COLUMN, false).query()).stream().map(entry -> Instant.ofEpochMilli(entry.readAtEpochMillis)).toList();
	}

	private StockReading readingOf(StockReadingEntry entry) {
		Dao<StockHoldingEntry, String> holdings = database.dao(StockHoldingEntry.class);
		List<StockHolding> read = silentThrow(() -> holdings.queryBuilder().orderBy(ID_COLUMN, true).where().eq(READING_COLUMN, new SelectArg(entry.id)).query())
				.stream()
				.map(this::holdingOf)
				.toList();
		return new StockReading(Instant.ofEpochMilli(entry.readAtEpochMillis), entry.gildenkasseGold, read);
	}

	private StockHoldingEntry entryOf(long readingId, StockHolding holding) {
		return new StockHoldingEntry(readingId, holding.storage().name(), holding.item(), ItemKeyColumns.qualityColumn(holding.quality()),
				ItemKeyColumns.variantColumn(holding.variant()), holding.quantity(), holding.category().orElse(null));
	}

	private StockHolding holdingOf(StockHoldingEntry entry) {
		return new StockHolding(Storage.valueOf(entry.storage), entry.item, ItemKeyColumns.qualityOf(entry.quality), ItemKeyColumns.variantOf(entry.variant), entry.quantity,
				Optional.ofNullable(entry.category));
	}
}
