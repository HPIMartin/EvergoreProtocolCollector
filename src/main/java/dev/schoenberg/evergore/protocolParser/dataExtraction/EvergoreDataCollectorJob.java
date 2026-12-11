package dev.schoenberg.evergore.protocolParser.dataExtraction;

import jakarta.inject.Singleton;

import io.micronaut.scheduling.annotation.Scheduled;

import dev.schoenberg.evergore.protocolParser.application.Collections;

@Singleton
public class EvergoreDataCollectorJob {
	private final Collections collections;

	public EvergoreDataCollectorJob(Collections collections) {
		this.collections = collections;
	}

	@Scheduled(initialDelay = "${evergore.collector.initial-delay}", fixedDelay = "24h")
	void scheduleEvery24Hours() {
		collections.runDaily();
	}
}
