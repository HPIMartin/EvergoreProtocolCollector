package dev.schoenberg.evergore.protocolParser.database.stock;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName = "stock_holding")
public class StockHoldingEntry {
	@DatabaseField(columnName = "id", generatedId = true)
	public Long id;

	@DatabaseField(columnName = "reading_id", canBeNull = false, throwIfNull = true)
	public long readingId;

	@DatabaseField(columnName = "storage", canBeNull = false)
	public String storage;

	@DatabaseField(columnName = "item", canBeNull = false)
	public String item;

	@DatabaseField(columnName = "quality", canBeNull = false, throwIfNull = true)
	public int quality;

	@DatabaseField(columnName = "variant", canBeNull = false)
	public String variant;

	@DatabaseField(columnName = "quantity", canBeNull = false, throwIfNull = true)
	public int quantity;

	@DatabaseField(columnName = "category")
	public String category;

	public StockHoldingEntry(long readingId, String storage, String item, int quality, String variant, int quantity, String category) {
		this.readingId = readingId;
		this.storage = storage;
		this.item = item;
		this.quality = quality;
		this.variant = variant;
		this.quantity = quantity;
		this.category = category;
	}

	protected StockHoldingEntry() {}
}
