package dev.schoenberg.evergore.protocolParser.database.storage;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.j256.ormlite.dao.Dao;

import dev.schoenberg.evergore.protocolParser.application.ShownBlueprintMovements;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformation;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;
import dev.schoenberg.evergore.protocolParser.database.SqliteDatabase;
import dev.schoenberg.evergore.protocolParser.database.TransferTypeDatabaseConverter;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLegacyMovementsUntil;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;

public class ShownBlueprintMovementDatabaseRepository implements ShownBlueprintMovements {
	private final SqliteDatabase database;
	private final MetaInformationRepository meta;
	private final TransferTypeDatabaseConverter transferTypes = new TransferTypeDatabaseConverter();

	public ShownBlueprintMovementDatabaseRepository(SqliteDatabase database, MetaInformationRepository meta) {
		this.database = database;
		this.meta = meta;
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

	@Override
	public Optional<Instant> legacyUntil() {
		return meta.snapshot().get(getLegacyMovementsUntil());
	}

	@Override
	public void rememberLegacyUntil(Instant newestStored) {
		if (legacyUntil().isEmpty()) {
			meta.add(List.of(new MetaInformation<>(getLegacyMovementsUntil(), newestStored)));
		}
	}

	private StorageEntry movementOf(ShownBlueprintMovementEntry entry) {
		return new StorageEntry(Instant.ofEpochMilli(entry.atEpochMillis), entry.avatar, entry.quantity, entry.item, entry.quality, transferTypes.convert(entry.type));
	}

	private ShownBlueprintMovementEntry entryOf(StorageEntry movement) {
		return new ShownBlueprintMovementEntry(movement.timeStamp().toEpochMilli(), movement.avatar(), movement.quantity(), movement.name(), movement.quality(),
				transferTypes.convert(movement.type()));
	}
}
