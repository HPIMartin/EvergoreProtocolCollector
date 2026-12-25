package dev.schoenberg.evergore.protocolParser.database.collection;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName = "collection")
public class CollectionEntry {
	@DatabaseField(columnName = "id", generatedId = true)
	public Long id;

	@DatabaseField(columnName = "started_at_epoch_millis", canBeNull = false, throwIfNull = true)
	public long startedAtEpochMillis;

	@DatabaseField(columnName = "kind", canBeNull = false)
	public String kind;

	@DatabaseField(columnName = "protocols")
	public String protocols;

	@DatabaseField(columnName = "protocols_at_epoch_millis")
	public Long protocolsAtEpochMillis;

	@DatabaseField(columnName = "bank_added")
	public Integer bankAdded;

	@DatabaseField(columnName = "storage_added")
	public Integer storageAdded;

	@DatabaseField(columnName = "recompute")
	public String recompute;

	@DatabaseField(columnName = "recompute_at_epoch_millis")
	public Long recomputeAtEpochMillis;

	@DatabaseField(columnName = "stock")
	public String stock;

	@DatabaseField(columnName = "stock_at_epoch_millis")
	public Long stockAtEpochMillis;

	@DatabaseField(columnName = "ended_at_epoch_millis")
	public Long endedAtEpochMillis;

	protected CollectionEntry() {}
}
