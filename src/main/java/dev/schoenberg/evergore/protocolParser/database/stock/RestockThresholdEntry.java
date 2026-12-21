package dev.schoenberg.evergore.protocolParser.database.stock;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName = "restock_threshold")
public class RestockThresholdEntry {
	@DatabaseField(columnName = "id", generatedId = true)
	public Long id;

	@DatabaseField(columnName = "item", canBeNull = false)
	public String item;

	@DatabaseField(columnName = "quality", canBeNull = false, throwIfNull = true)
	public int quality;

	@DatabaseField(columnName = "variant", canBeNull = false)
	public String variant;

	@DatabaseField(columnName = "threshold", canBeNull = false, throwIfNull = true)
	public int threshold;

	public RestockThresholdEntry(String item, int quality, String variant, int threshold) {
		this.item = item;
		this.quality = quality;
		this.variant = variant;
		this.threshold = threshold;
	}

	protected RestockThresholdEntry() {}
}
