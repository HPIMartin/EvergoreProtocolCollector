package dev.schoenberg.evergore.protocolParser.database.stock;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName = "stock_page_choice")
public class StockPageChoiceEntry {
	@DatabaseField(columnName = "id", generatedId = true)
	public Long id;

	@DatabaseField(columnName = "item", canBeNull = false)
	public String item;

	@DatabaseField(columnName = "quality", canBeNull = false, throwIfNull = true)
	public int quality;

	@DatabaseField(columnName = "variant", canBeNull = false)
	public String variant;

	@DatabaseField(columnName = "shown", canBeNull = false, throwIfNull = true)
	public boolean shown;

	public StockPageChoiceEntry(String item, int quality, String variant, boolean shown) {
		this.item = item;
		this.quality = quality;
		this.variant = variant;
		this.shown = shown;
	}

	protected StockPageChoiceEntry() {}
}
