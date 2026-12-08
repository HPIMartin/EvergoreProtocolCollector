package dev.schoenberg.evergore.protocolParser.database.stock;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName = "stock_reading")
public class StockReadingEntry {
	@DatabaseField(columnName = "id", generatedId = true)
	public Long id;

	@DatabaseField(columnName = "read_at_epoch_millis", canBeNull = false, throwIfNull = true)
	public long readAtEpochMillis;

	@DatabaseField(columnName = "gildenkasse_gold", canBeNull = false, throwIfNull = true)
	public long gildenkasseGold;

	public StockReadingEntry(long readAtEpochMillis, long gildenkasseGold) {
		this.readAtEpochMillis = readAtEpochMillis;
		this.gildenkasseGold = gildenkasseGold;
	}

	protected StockReadingEntry() {}
}
