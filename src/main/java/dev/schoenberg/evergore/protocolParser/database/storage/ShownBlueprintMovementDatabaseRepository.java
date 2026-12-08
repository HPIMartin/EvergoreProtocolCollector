package dev.schoenberg.evergore.protocolParser.database.storage;

import java.time.Instant;
import java.util.List;

import com.j256.ormlite.dao.Dao;

import dev.schoenberg.evergore.protocolParser.application.ShownBlueprintMovements;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.TransferTypeDatabaseVisitor;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class ShownBlueprintMovementDatabaseRepository implements ShownBlueprintMovements {
	private final SqliteDatabase database;
	private final TransferTypeDatabaseVisitor transferTypes = new TransferTypeDatabaseVisitor();

	public ShownBlueprintMovementDatabaseRepository(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public List<StorageEntry> all() {
		Dao<ShownBlueprintMovementEntry, String> movements = database.dao(ShownBlueprintMovementEntry.class);
		return silentThrow(() -> movements.queryForAll()).stream().map(this::movementOf).toList();
	}

	@Override
	public void replaceWith(List<StorageEntry> movements) {
		Dao<ShownBlueprintMovementEntry, String> stored = database.dao(ShownBlueprintMovementEntry.class);
		database.inTransaction(() -> {
			stored.deleteBuilder().delete();
			for (StorageEntry movement : movements) {
				stored.create(entryOf(movement));
			}
			return movements.size();
		});
	}

	private StorageEntry movementOf(ShownBlueprintMovementEntry entry) {
		return new StorageEntry(Instant.ofEpochMilli(entry.atEpochMillis), entry.avatar, entry.quantity, entry.item, entry.quality, transferTypes.convert(entry.type));
	}

	private ShownBlueprintMovementEntry entryOf(StorageEntry movement) {
		return new ShownBlueprintMovementEntry(movement.timeStamp().toEpochMilli(), movement.avatar(), movement.quantity(), movement.name(), movement.quality(),
				transferTypes.convert(movement.type()));
	}
}
