package dev.schoenberg.evergore.protocolParser.database;

import java.time.Instant;
import java.util.UUID;

import com.j256.ormlite.field.DatabaseField;

public abstract class LedgerDatabaseEntry {
	public static final String ID_COLUMN = "id";
	public static final String INSTANT_COLUMN = "timeStampEpochMillis";
	public static final String AVATAR_COLUMN = "avatar";
	public static final String TYPE_COLUMN = "type";

	@DatabaseField(columnName = ID_COLUMN, generatedId = true, allowGeneratedIdInsert = true, canBeNull = false)
	public UUID id;

	@DatabaseField(columnName = INSTANT_COLUMN, canBeNull = false, throwIfNull = true)
	public long timeStampEpochMillis;

	@DatabaseField(columnName = AVATAR_COLUMN, canBeNull = false)
	public String avatar;

	@DatabaseField(columnName = TYPE_COLUMN, canBeNull = false)
	public String type;

	protected LedgerDatabaseEntry(Instant timeStamp, String avatar, String type) {
		this.timeStampEpochMillis = timeStamp.toEpochMilli();
		this.avatar = avatar;
		this.type = type;
	}

	protected LedgerDatabaseEntry() {}
}
