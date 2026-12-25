package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;

class ReadableCollectionHistory implements CollectionHistory {
	final List<Integer> requestedCounts = new ArrayList<>();
	List<KeptCollection> rows = List.of();
	Runnable whileRead = () -> {};
	RunDates dates = RunDates.none();
	RuntimeException datesFailure;

	@Override
	public void keep(KeptCollection collection) {
		throw new UnsupportedOperationException("The reading keeps nothing");
	}

	@Override
	public void withdraw(Instant start) {
		throw new UnsupportedOperationException("The reading withdraws nothing");
	}

	@Override
	public RunDates runDates() {
		if (datesFailure != null) {
			throw datesFailure;
		}
		return dates;
	}

	@Override
	public List<KeptCollection> newest(int count) {
		requestedCounts.add(count);
		whileRead.run();
		return rows;
	}
}
