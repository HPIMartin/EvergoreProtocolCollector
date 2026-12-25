package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;

public interface CollectionHistory {
	void keep(KeptCollection collection);

	void withdraw(Instant start);

	List<KeptCollection> newest(int count);

	RunDates runDates();
}
