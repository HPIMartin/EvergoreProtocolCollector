package dev.schoenberg.evergore.protocolParser.database.stock;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.stmt.SelectArg;

import dev.schoenberg.evergore.protocolParser.application.RestockThresholds;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class RestockThresholdDatabaseRepository implements RestockThresholds {
	private static final String ID_COLUMN = "id";
	private static final String ITEM_COLUMN = "item";
	private static final String QUALITY_COLUMN = "quality";
	private static final String VARIANT_COLUMN = "variant";

	private final SqliteDatabase database;

	public RestockThresholdDatabaseRepository(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public List<RestockThreshold> all() {
		Dao<RestockThresholdEntry, String> thresholds = database.dao(RestockThresholdEntry.class);
		return silentThrow(() -> thresholds.queryBuilder().orderBy(ID_COLUMN, true).query()).stream().map(RestockThresholdDatabaseRepository::thresholdOf).toList();
	}

	@Override
	public void set(RestockThreshold threshold) {
		Dao<RestockThresholdEntry, String> thresholds = database.dao(RestockThresholdEntry.class);
		database.inTransaction(() -> {
			Optional<RestockThresholdEntry> held = heldFor(thresholds, threshold.item());
			if (held.isPresent()) {
				held.get().threshold = threshold.threshold();
				return thresholds.update(held.get());
			}
			return thresholds.create(entryOf(threshold));
		});
	}

	@Override
	public void remove(StockItem item) {
		Dao<RestockThresholdEntry, String> thresholds = database.dao(RestockThresholdEntry.class);
		database.inTransaction(() -> {
			Optional<RestockThresholdEntry> held = heldFor(thresholds, item);
			return held.isPresent() ? thresholds.delete(held.get()) : 0;
		});
	}

	private static Optional<RestockThresholdEntry> heldFor(Dao<RestockThresholdEntry, String> thresholds, StockItem item) throws SQLException {
		return thresholds
				.queryBuilder()
				.where()
				.eq(ITEM_COLUMN, new SelectArg(item.item()))
				.and()
				.eq(QUALITY_COLUMN, new SelectArg(ItemKeyColumns.qualityColumn(item.quality())))
				.and()
				.eq(VARIANT_COLUMN, new SelectArg(ItemKeyColumns.variantColumn(item.variant())))
				.query()
				.stream()
				.findFirst();
	}

	private static RestockThresholdEntry entryOf(RestockThreshold threshold) {
		StockItem item = threshold.item();
		return new RestockThresholdEntry(item.item(), ItemKeyColumns.qualityColumn(item.quality()), ItemKeyColumns.variantColumn(item.variant()), threshold.threshold());
	}

	private static RestockThreshold thresholdOf(RestockThresholdEntry entry) {
		return new RestockThreshold(new StockItem(entry.item, ItemKeyColumns.qualityOf(entry.quality), ItemKeyColumns.variantOf(entry.variant)), entry.threshold);
	}
}
