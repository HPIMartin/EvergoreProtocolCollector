package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;
import java.util.List;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;

import dev.schoenberg.evergore.protocolParser.application.CollectionState;
import dev.schoenberg.evergore.protocolParser.application.Collections;
import dev.schoenberg.evergore.protocolParser.application.LastCollections;
import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.application.ListedCollection;
import dev.schoenberg.evergore.protocolParser.businessLogic.GermanOrder;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.GuildContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.roundTrip.RoundTripOrder;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.AdminStatus;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.CollectionWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RoundTripAbstentionWire;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.RoundTripWire;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(AdminStatusController.PATH)
public class AdminStatusController {
	public static final String PATH = "/api/v1/admin/status";

	private final AvatarContributions contributions;
	private final LastRunStatus lastRunStatus;
	private final Collections collections;
	private final LastCollections lastCollections;

	public AdminStatusController(AvatarContributions contributions, LastRunStatus lastRunStatus, Collections collections, LastCollections lastCollections) {
		this.contributions = contributions;
		this.lastRunStatus = lastRunStatus;
		this.collections = collections;
		this.lastCollections = lastCollections;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public AdminStatus status() {
		GuildContributions recompute = contributions.ofEveryKnownAvatar();
		LastRunStatus.Snapshot snapshot = lastRunStatus.snapshot();
		CollectionState collectionState = collections.state();

		return new AdminStatus(lastUpdated(recompute), snapshot.lastSuccessfulScrape().orElse(null), snapshot.lastScrapeFailure().orElse(null),
				snapshot.lastSuccessfulRecompute().orElse(null), snapshot.lastRecomputeFailure().orElse(null), snapshot.lastStockReadingFailure().orElse(null),
				snapshot.allUnknownItemNames(), GermanOrder.distinctSorted(snapshot.failedAvatarNames()), roundTripsOf(snapshot), roundTripAbstentionsOf(snapshot),
				collectionState.runningSince().orElse(null), collectionState.nextStartByHandFrom().orElse(null),
				collectionsOf(lastCollections.newest(collectionState.runningSince())));
	}

	private static List<CollectionWire> collectionsOf(List<ListedCollection> listed) {
		return listed
				.stream()
				.map(collection -> new CollectionWire(collection.startedAt(), collection.kind().name(), collection.endedAt().orElse(null), collection.outcome().name(),
						collection.failedSteps().stream().map(Enum::name).toList(), collection.added().map(MovementsAdded::bank).orElse(null),
						collection.added().map(MovementsAdded::storage).orElse(null)))
				.toList();
	}

	private static List<RoundTripWire> roundTripsOf(LastRunStatus.Snapshot snapshot) {
		return snapshot
				.roundTrips()
				.stream()
				.sorted(RoundTripOrder.TRIPS)
				.map(roundTrip -> new RoundTripWire(roundTrip.avatar(), roundTrip.item().ingameName, roundTrip.quantity()))
				.toList();
	}

	private static List<RoundTripAbstentionWire> roundTripAbstentionsOf(LastRunStatus.Snapshot snapshot) {
		return snapshot
				.roundTripAbstentions()
				.stream()
				.sorted(RoundTripOrder.ABSTENTIONS)
				.map(abstention -> new RoundTripAbstentionWire(abstention.avatar(), abstention.item().ingameName))
				.toList();
	}

	private static Instant lastUpdated(GuildContributions recompute) {
		return recompute.lastUpdated().orElse(null);
	}
}
