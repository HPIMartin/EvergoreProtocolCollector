package dev.schoenberg.evergore.protocolParser.acceptance.service;

import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Requires;
import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;

import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;

@Singleton
@Requires(env = AcceptanceEnvironment.NAME)
class UnloadableStockCourse implements BeanCreatedEventListener<StockReadings> {
	private final LedgerFaults faults;

	UnloadableStockCourse(LedgerFaults faults) {
		this.faults = faults;
	}

	@Override
	public StockReadings onCreated(BeanCreatedEvent<StockReadings> event) {
		return faults.guardStockReadings(StockReadings.class, event.getBean());
	}
}
