package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;

import io.cucumber.java.en.Given;

import dev.schoenberg.evergore.protocolParser.acceptance.world.StoredHuntDays;

import static org.assertj.core.api.Assertions.assertThat;

public class HuntDaySteps {
	private final CollectionSteps collection;
	private final StoredHuntDays huntDays;

	public HuntDaySteps(CollectionSteps collection, StoredHuntDays huntDays) {
		this.collection = collection;
		this.huntDays = huntDays;
	}

	@Given("the daily collection ran at {moment}, before the service counted hunt days")
	public void theDailyCollectionRanBeforeTheServiceCountedHuntDays(LocalDateTime moment) {
		collection.theDailyCollectionRanAt(moment);

		int removed = huntDays.remove();

		assertThat(removed).as("the counts of hunt days the collection stored").isPositive();
	}
}
