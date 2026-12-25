package dev.schoenberg.evergore.protocolParser.acceptance.service;

import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Requires;
import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;

import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.application.CollectionHistory;

@Singleton
@Requires(env = AcceptanceEnvironment.NAME)
class UnsavableCollectionList implements BeanCreatedEventListener<CollectionHistory> {
	private final LedgerFaults faults;

	UnsavableCollectionList(LedgerFaults faults) {
		this.faults = faults;
	}

	@Override
	public CollectionHistory onCreated(BeanCreatedEvent<CollectionHistory> event) {
		return faults.guardCollectionHistory(CollectionHistory.class, event.getBean());
	}
}
