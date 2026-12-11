package dev.schoenberg.evergore.protocolParser.database;

import dev.schoenberg.evergore.protocolParser.application.AtomicWrite;

public class SqliteAtomicWrite implements AtomicWrite {
	private final SqliteDatabase database;

	public SqliteAtomicWrite(SqliteDatabase database) {
		this.database = database;
	}

	@Override
	public void run(Runnable writes) {
		database.inOneTransaction(writes);
	}
}
