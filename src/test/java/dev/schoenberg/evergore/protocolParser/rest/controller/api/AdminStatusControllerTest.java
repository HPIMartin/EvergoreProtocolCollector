package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.CollectionState;
import dev.schoenberg.evergore.protocolParser.application.Collections;
import dev.schoenberg.evergore.protocolParser.application.EvaluationResultFixture;
import dev.schoenberg.evergore.protocolParser.application.FailedStep;
import dev.schoenberg.evergore.protocolParser.application.LastCollections;
import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.application.ListedCollection;
import dev.schoenberg.evergore.protocolParser.application.ListedOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.FakeMetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTrip;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripAbstention;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.AdminStatus;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.CollectionWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RoundTripAbstentionWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RoundTripWire;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getLastUpdatedAtKey;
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
	private final StubbedLastCollections lastCollections = new StubbedLastCollections();
	private final AdminStatusController tested = new AdminStatusController(contributions, lastRunStatus, collections, lastCollections);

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
		AdminStatusController reading = new AdminStatusController(contributions, lastRunStatus, snapshotOnly, lastCollections);

		AdminStatus status = reading.status();

		assertThat(status.collectionRunningSince()).isEqualTo(Instant.parse("2026-01-02T13:00:00Z"));
		assertThat(status.nextCollectionFrom()).isNull();
	}

	@Test
	void listsTheCollectionsAgainstTheRunningStartItAnswersWithNoSecondReading() {
		Collections snapshotOnly = new SnapshotOnlyCollections(new CollectionState(Optional.of(Instant.parse("2026-01-02T13:00:00Z")), Optional.empty()));
		AdminStatusController reading = new AdminStatusController(contributions, lastRunStatus, snapshotOnly, lastCollections);

		reading.status();

		assertThat(lastCollections.askedWith).contains(Instant.parse("2026-01-02T13:00:00Z"));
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
		metaRepo.put(getLastUpdatedAtKey(), Instant.parse("2026-10-25T01:30:00Z"));

		AdminStatus status = tested.status();

		assertThat(status.lastUpdated()).isEqualTo(Instant.parse("2026-10-25T01:30:00Z"));
	}

	@Test
	void listsAFinishedCollectionWithItsInstantsAndCodesAndWhatItAdded() {
		lastCollections.listed = List
				.of(new ListedCollection(Instant.parse("2026-01-02T04:00:00Z"), CollectionKind.DAILY, Optional.of(Instant.parse("2026-01-02T04:05:00Z")), ListedOutcome.FAILED,
						List.of(FailedStep.PROTOCOLS_NOT_READ, FailedStep.STOCK_NOT_READ), Optional.of(new MovementsAdded(0, 0))));

		AdminStatus status = tested.status();

		assertThat(status.collections())
				.containsExactly(new CollectionWire(Instant.parse("2026-01-02T04:00:00Z"), "DAILY", Instant.parse("2026-01-02T04:05:00Z"), "FAILED",
						List.of("PROTOCOLS_NOT_READ", "STOCK_NOT_READ"), 0, 0));
	}

	@Test
	void listsACollectionWithoutAnEndAndWithoutCountsWithNullsForThem() {
		lastCollections.listed = List
				.of(new ListedCollection(Instant.parse("2026-01-02T12:00:00Z"), CollectionKind.BY_HAND, Optional.empty(), ListedOutcome.RUNNING, List.of(), Optional.empty()));

		AdminStatus status = tested.status();

		assertThat(status.collections()).containsExactly(new CollectionWire(Instant.parse("2026-01-02T12:00:00Z"), "BY_HAND", null, "RUNNING", List.of(), null, null));
	}

	@Test
	void listsTheCollectionsInTheOrderTheyAreAnswered() {
		Instant newer = Instant.parse("2026-01-03T04:00:00Z");
		Instant older = Instant.parse("2026-01-02T04:00:00Z");
		lastCollections.listed = List
				.of(new ListedCollection(newer, CollectionKind.DAILY, Optional.empty(), ListedOutcome.CUT_OFF, List.of(), Optional.empty()),
						new ListedCollection(older, CollectionKind.DAILY, Optional.empty(), ListedOutcome.CUT_OFF, List.of(), Optional.empty()));

		AdminStatus status = tested.status();

		assertThat(status.collections()).extracting(CollectionWire::startedAt).containsExactly(newer, older);
	}

	private void record(EvaluationResultFixture fixture) {
		lastRunStatus.recordSuccessfulRecompute(Instant.parse("2026-06-21T12:00:00Z"), fixture.build());
	}

	private static class SnapshotOnlyCollections extends Collections {
		private final CollectionState state;

		SnapshotOnlyCollections(CollectionState state) {
			super(null, null, null, null, null);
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

	private static class StubbedLastCollections extends LastCollections {
		List<ListedCollection> listed = List.of();
		Optional<Instant> askedWith;

		StubbedLastCollections() {
			super(null, null);
		}

		@Override
		public List<ListedCollection> newest(Optional<Instant> runningSince) {
			askedWith = runningSince;
			return listed;
		}
	}

	private static class StubbedCollections extends Collections {
		Optional<Instant> runningSince = Optional.empty();
		Optional<Instant> nextStartFrom = Optional.empty();

		StubbedCollections() {
			super(null, null, null, null, null);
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
