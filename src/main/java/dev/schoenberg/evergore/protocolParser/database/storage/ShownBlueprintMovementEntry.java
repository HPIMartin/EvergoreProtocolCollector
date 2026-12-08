package dev.schoenberg.evergore.protocolParser.database.storage;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName = "shown_blueprint_movement")
public class ShownBlueprintMovementEntry {
	@DatabaseField(columnName = "id", generatedId = true)
	public Long id;

	@DatabaseField(columnName = "at_epoch_millis", canBeNull = false, throwIfNull = true)
	public long atEpochMillis;

	@DatabaseField(columnName = "avatar", canBeNull = false)
	public String avatar;

	@DatabaseField(columnName = "quantity", canBeNull = false, throwIfNull = true)
	public int quantity;

	@DatabaseField(columnName = "item", canBeNull = false)
	public String item;

	@DatabaseField(columnName = "quality", canBeNull = false, throwIfNull = true)
	public int quality;

	@DatabaseField(columnName = "type", canBeNull = false)
	public String type;

	public ShownBlueprintMovementEntry(long atEpochMillis, String avatar, int quantity, String item, int quality, String type) {
		this.atEpochMillis = atEpochMillis;
		this.avatar = avatar;
		this.quantity = quantity;
		this.item = item;
		this.quality = quality;
		this.type = type;
	}

	protected ShownBlueprintMovementEntry() {}
}
