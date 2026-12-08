package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.CollectionState;
import dev.schoenberg.evergore.protocolParser.application.Collections;
import dev.schoenberg.evergore.protocolParser.application.EvaluationResultFixture;
import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.FakeMetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTrip;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripAbstention;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.AdminStatus;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RoundTripAbstentionWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RoundTripWire;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedKey;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.ACHAT_ARMBRUST;
import static dev.schoenberg.evergore.protocolParser.domain.EvergoreItem.FEDERN;
import static org.assertj.core.api.Assertions.assertThat;

class AdminStatusControllerTest {
	private final BankRepositoryStub bankRepo = new BankRepositoryStub();
	private final StorageRepositoryStub storageRepo = new StorageRepositoryStub();
	private final LastRunStatus lastRunStatus = new LastRunStatus();
	private final FakeMetaInformationRepository metaRepo = new FakeMetaInformationRepository();
	private final StubbedCollections collections = new StubbedCollections();
	private final AvatarContributions contributions = new AvatarContributions(new KnownAvatars(bankRepo, storageRepo), metaRepo, bankRepo, storageRepo);
	private final AdminStatusController tested = new AdminStatusController(contributions, lastRunStatus, collections);

	@Test
	void reportsSinceWhenTheRunningCollectionStartedAndNoMomentForTheNextStart() {
		collections.runningSince = Optional.of(Instant.parse("2026-01-02T13:00:00Z"));

		AdminStatus status = tested.status();

		assertThat(status.collectionRunningSince()).isEqualTo(Instant.parse("2026-01-02T13:00:00Z"));
		assertThat(status.nextCollectionFrom()).isNull();
	}

	@Test
	void reportsFromWhenTheNextStartByHandIsPossibleAndNoRunningCollection() {
		collections.nextStartFrom = Optional.of(Instant.parse("2026-01-02T14:00:00Z"));

		AdminStatus status = tested.status();

		assertThat(status.nextCollectionFrom()).isEqualTo(Instant.parse("2026-01-02T14:00:00Z"));
		assertThat(status.collectionRunningSince()).isNull();
	}

	@Test
	void readsTheRunningCollectionAndTheNextStartFromOneStateOfTheCollections() {
		Collections snapshotOnly = new SnapshotOnlyCollections(new CollectionState(Optional.of(Instant.parse("2026-01-02T13:00:00Z")), Optional.empty()));
		AdminStatusController reading = new AdminStatusController(contributions, lastRunStatus, snapshotOnly);

		AdminStatus status = reading.status();

		assertThat(status.collectionRunningSince()).isEqualTo(Instant.parse("2026-01-02T13:00:00Z"));
		assertThat(status.nextCollectionFrom()).isNull();
	}

	@Test
	void listsUnknownItemsAndUnrefreshedMembersInGermanOrderEachNameOnce() {
		record(new EvaluationResultFixture().unknownItemNames(List.of("Zunder", "Äxtchen", "Zunder")).failedAvatarNames(List.of("Zeder", "Ähre", "Zeder")));

		AdminStatus status = tested.status();

		assertThat(status.unknownItemNames()).containsExactly("Äxtchen", "Zunder");
		assertThat(status.failedAvatarNames()).containsExactly("Ähre", "Zeder");
	}

	@Test
	void listsTheUnknownItemsOfTheStockWithThoseOfTheProtocolsInOneListInGermanOrderEachNameOnce() {
		record(new EvaluationResultFixture().unknownItemNames(List.of("Zunder", "Bernstaub")));
		lastRunStatus.recordStockNames(List.of("Marmorstein", "Zunder"));

		AdminStatus status = tested.status();

		assertThat(status.unknownItemNames()).containsExactly("Bernstaub", "Marmorstein", "Zunder");
	}

	@Test
	void listsRoundTripsAndAbstentionsByAvatarInGermanOrderThenByItem() {
		record(new EvaluationResultFixture()
				.roundTrips(List.of(new RoundTrip("Zorn", FEDERN, 1), new RoundTrip("Ärger", FEDERN, 1), new RoundTrip("Ärger", ACHAT_ARMBRUST, 2)))
				.roundTripAbstentions(
						List.of(new RoundTripAbstention("Zorn", FEDERN), new RoundTripAbstention("Ärger", FEDERN), new RoundTripAbstention("Ärger", ACHAT_ARMBRUST))));

		AdminStatus status = tested.status();

		assertThat(status.roundTrips())
				.containsExactly(new RoundTripWire("Ärger", "Achat-Armbrust", 2), new RoundTripWire("Ärger", "Federn", 1), new RoundTripWire("Zorn", "Federn", 1));
		assertThat(status.roundTripAbstentions())
				.containsExactly(new RoundTripAbstentionWire("Ärger", "Achat-Armbrust"), new RoundTripAbstentionWire("Ärger", "Federn"),
						new RoundTripAbstentionWire("Zorn", "Federn"));
	}

	@Test
	void servesTheStoredInstantAsLastUpdatedAlsoInTheSecondPassOfTheHourTheClocksGoBack() {
		metaRepo.put(getLastUpdatedKey(), LocalDateTime.of(2026, 10, 25, 2, 30));
		metaRepo.put(getLastUpdatedAtKey(), Instant.parse("2026-10-25T01:30:00Z"));

		AdminStatus status = tested.status();

		assertThat(status.lastUpdated()).isEqualTo(Instant.parse("2026-10-25T01:30:00Z"));
	}

	private void record(EvaluationResultFixture fixture) {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), fixture.build());
	}

	private static class SnapshotOnlyCollections extends Collections {
		private final CollectionState state;

		SnapshotOnlyCollections(CollectionState state) {
			super(null, null, null, null);
			this.state = state;
		}

		@Override
		public CollectionState state() {
			return state;
		}

		@Override
		public Optional<Instant> runningSince() {
			throw new AssertionError("The status must read the collection state in one reading");
		}

		@Override
		public Optional<Instant> nextStartByHandFrom() {
			throw new AssertionError("The status must read the collection state in one reading");
		}
	}

	private static class StubbedCollections extends Collections {
		Optional<Instant> runningSince = Optional.empty();
		Optional<Instant> nextStartFrom = Optional.empty();

		StubbedCollections() {
			super(null, null, null, null);
		}

		@Override
		public Optional<Instant> runningSince() {
			return runningSince;
		}

		@Override
		public Optional<Instant> nextStartByHandFrom() {
			return nextStartFrom;
		}
	}
}
