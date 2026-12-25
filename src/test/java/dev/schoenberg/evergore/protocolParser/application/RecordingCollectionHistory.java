package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.collection.KeptCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.RunDates;

class RecordingCollectionHistory implements CollectionHistory {
	final List<KeptCollection> kept = new ArrayList<>();
	final List<Instant> withdrawn = new ArrayList<>();
	Runnable onCall = () -> {};
	private RuntimeException failure;
	private boolean failingEveryCall;
	private int failingCall;
	private int calls;

	void failOnEveryCall(RuntimeException reason) {
		failure = reason;
		failingEveryCall = true;
	}

	void failOnTheFirstCallOnly(RuntimeException reason) {
		failOnTheCallOnly(1, reason);
	}

	void failOnTheCallOnly(int call, RuntimeException reason) {
		failure = reason;
		failingEveryCall = false;
		failingCall = call;
	}

	@Override
	public void keep(KeptCollection collection) {
		enter();
		kept.add(collection);
	}

	@Override
	public void withdraw(Instant start) {
		enter();
		withdrawn.add(start);
	}

	@Override
	public RunDates runDates() {
		throw new UnsupportedOperationException("The recording asks for no dates of the runs");
	}

	@Override
	public List<KeptCollection> newest(int count) {
		return kept.reversed().stream().limit(count).toList();
	}

	private void enter() {
		calls++;
		onCall.run();
		if (failure != null && (failingEveryCall || calls == failingCall)) {
			throw failure;
		}
	}
}
