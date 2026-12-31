package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.KnownAvatars;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.contribution.AvatarContributions;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.FakeMetaInformationRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.AvatarSummary;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.AvatarSummaryPage;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.GuildTotals;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankPlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getHuntDays;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageCraftSubsidy;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageDonation;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getSumsRecomputedAt;
import static dev.schoenberg.evergore.protocolParser.domain.ExactGolds.gold;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class AvatarSummariesControllerTest {
	private static final int WHOLE_PAGE = 100;
	private static final Instant THE_RUN_BEFORE = Instant.parse("2026-09-08T01:12:00Z");
	private static final Instant LAST_COLLECTION = Instant.parse("2026-09-09T01:12:00Z");

	private final FakeMetaInformationRepository metaRepo = new FakeMetaInformationRepository();
	private final BankRepositoryStub bankRepo = new BankRepositoryStub();
	private final StorageRepositoryStub storageRepo = new StorageRepositoryStub();
	private final AvatarContributions contributions = new AvatarContributions(new KnownAvatars(bankRepo, storageRepo), metaRepo, bankRepo, storageRepo);
	private final AvatarSummariesController tested = new AvatarSummariesController(contributions, new LoggerSpy());

	@Test
	void listsAnAvatarThatOnlyEverMovedItems() {
		bankRepo.seedAvatars(List.of("Aurora"));
		storageRepo.seedAvatars(List.of("Brynja"));

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(avatarsOf(page)).containsExactly("Aurora", "Brynja");
	}

	@Test
	void countsEveryKnownAvatarWhileAPageShowsOnlyPartOfThem() {
		bankRepo.seedAvatars(List.of("Aurora", "Calix"));
		storageRepo.seedAvatars(List.of("Brynja"));

		AvatarSummaryPage page = tested.summaries(0, 1);

		assertThat(page.totalCount()).isEqualTo(3);
	}

	@Test
	void servesNoSumsForAnAvatarNoRecomputeHasReachedRatherThanZeros() {
		bankRepo.seedAvatars(List.of());
		storageRepo.seedAvatars(List.of("Brynja"));

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.items()).containsExactly(new AvatarSummary("Brynja", null, null, null, null, null, null, null, null, null, null, null, null, true));
	}

	@Test
	void servesNoGuildFiguresWhileOneAvatarIsNotYetComputedRatherThanLeavingHimOut() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputedAt("Aurora", LAST_COLLECTION);
		metaRepo.put(getBankPlacement("Aurora"), 1500L);
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("20"));

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(totals).isEqualTo(new GuildTotals(null, null, null, null, null, null, null, null, null, null, false));
	}

	@Test
	void keepsAnsweringWhetherTheGuildContainsStaleSumsWhileItsFiguresAreAbsent() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas", "Calix"));
		recomputedAt("Aurora", THE_RUN_BEFORE);
		recomputedAt("Boreas", LAST_COLLECTION);

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(totals).isEqualTo(new GuildTotals(null, null, null, null, null, null, null, null, null, null, true));
	}

	@Test
	void keepsServingTheComputedRowsBesideOneNotYetComputed() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputedAt("Aurora", LAST_COLLECTION);
		metaRepo.put(getBankPlacement("Aurora"), 1500L);

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.items()).extracting(AvatarSummary::avatar, AvatarSummary::bankDeposited).containsExactly(tuple("Aurora", 1500L), tuple("Boreas", null));
	}

	@Test
	void roundsAFractionalStorageSumBeforeServingItRatherThanTruncatingTheNet() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getStoragePlacement("Aurora"), gold("0.4"));
		metaRepo.put(getStorageWithdrawal("Aurora"), gold("1"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.net()).isEqualTo(-1L);
	}

	@Test
	void servesBothFlowsOfTheGuildShareBesideTheLedgerSums() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getStoragePlacement("Aurora"), gold("308.4"));
		metaRepo.put(getStorageWithdrawal("Aurora"), gold("300"));
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("20"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.donation()).isEqualTo(140L);
		assertThat(summary.craftSubsidy()).isEqualTo(20L);
	}

	@Test
	void servesTheFigureBeforeTheGuildsShareRoundedFromItsExactValue() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getStoragePlacement("Aurora"), gold("0.5"));
		metaRepo.put(getStorageDonation("Aurora"), gold("0"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("0.2"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.balance()).isEqualTo(0L);
	}

	@Test
	void servesNoFigureBeforeTheGuildsShareWhileNoRecomputeHasProducedTheFlows() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getStoragePlacement("Aurora"), gold("308.4"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.balance()).isNull();
	}

	@Test
	void servesTheGuildsStorageValueAndTheFigureBeforeItsShareRoundedFromTheGuildsExactSums() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		for (String avatar : List.of("Aurora", "Boreas")) {
			recomputed(avatar);
			metaRepo.put(getStoragePlacement(avatar), gold("2.34"));
			metaRepo.put(getStorageDonation(avatar), gold("0.36"));
			metaRepo.put(getStorageCraftSubsidy(avatar), gold("0"));
		}

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(List.of(totals.storageValue(), totals.balance())).containsExactly(5L, 5L);
	}

	@Test
	void servesNoGuildStorageValueNorFigureBeforeItsShareWhileOneAvatarIsMissingHisFlows() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputed("Aurora");
		recomputed("Boreas");
		metaRepo.put(getStoragePlacement("Aurora"), gold("10"));
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("20"));

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(totals.storageValue()).isNull();
		assertThat(totals.balance()).isNull();
	}

	@Test
	void servesNeitherFlowWhileNoRecomputeHasProducedThemYet() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getStoragePlacement("Aurora"), gold("308.4"));
		metaRepo.put(getStorageWithdrawal("Aurora"), gold("300"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.donation()).isNull();
		assertThat(summary.craftSubsidy()).isNull();
	}

	@Test
	void servesNeitherFlowWhileOnlyOneOfTheTwoWasStored() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.donation()).isNull();
	}

	@Test
	void servesNoGuildFlowsWhileOneAvatarIsMissingHisOwn() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputed("Aurora");
		recomputed("Boreas");
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("20"));

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(totals.donation()).isNull();
	}

	@Test
	void keepsTheGuildFlowsAndEveryRowsFlowsFromDisagreeingAboutWhatIsKnown() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputed("Aurora");
		recomputed("Boreas");
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("20"));

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.totals().donation()).isNull();
		assertThat(page.items()).extracting(AvatarSummary::donation).containsExactly(140L, null);
	}

	@Test
	void servesTheGuildFlowsAsTheSumOfEveryAvatarsOwn() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputed("Aurora");
		recomputed("Boreas");
		metaRepo.put(getStorageDonation("Aurora"), gold("140"));
		metaRepo.put(getStorageCraftSubsidy("Aurora"), gold("20"));
		metaRepo.put(getStorageDonation("Boreas"), gold("60"));
		metaRepo.put(getStorageCraftSubsidy("Boreas"), gold("5"));

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(totals.donation()).isEqualTo(200L);
		assertThat(totals.craftSubsidy()).isEqualTo(25L);
	}

	@ParameterizedTest(name = "{0} hunt days")
	@ValueSource(longs = {3, 0})
	void servesTheHuntDaysOfARow(long stored) {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getHuntDays("Aurora"), stored);

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.huntDays()).isEqualTo(stored);
	}

	@Test
	void servesNoHuntDaysBesideTheGoldFiguresOfARowComputedBeforeTheyWereCounted() {
		bankRepo.seedAvatars(List.of("Aurora"));
		recomputed("Aurora");
		metaRepo.put(getBankPlacement("Aurora"), 1500L);

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.huntDays()).isNull();
		assertThat(summary.net()).isEqualTo(1500L);
	}

	@Test
	void servesTheGuildsHuntDaysAsTheSumOfEveryAvatarsOwn() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputed("Aurora");
		recomputed("Boreas");
		metaRepo.put(getHuntDays("Aurora"), 2L);
		metaRepo.put(getHuntDays("Boreas"), 1L);

		GuildTotals totals = tested.summaries(0, 1).totals();

		assertThat(totals.huntDays()).isEqualTo(3L);
	}

	@Test
	void servesNoGuildHuntDaysBesideItsGoldFiguresWhileThoseOfOneComputedAvatarAreNotCounted() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas"));
		recomputed("Aurora");
		recomputed("Boreas");
		metaRepo.put(getBankPlacement("Aurora"), 1500L);
		metaRepo.put(getHuntDays("Aurora"), 2L);

		GuildTotals totals = tested.summaries(0, WHOLE_PAGE).totals();

		assertThat(totals.huntDays()).isNull();
		assertThat(totals.net()).isEqualTo(1500L);
	}

	@Test
	void servesBothStorageSumsAndTheNetAsWholeGoldBesideTheBankSums() {
		bankRepo.seedAvatars(List.of("Aurora"));
		metaRepo.put(getBankPlacement("Aurora"), 1500L);
		metaRepo.put(getBankWithdrawal("Aurora"), 200L);
		metaRepo.put(getStoragePlacement("Aurora"), gold("185.04"));
		metaRepo.put(getStorageWithdrawal("Aurora"), gold("300"));

		AvatarSummary summary = tested.summaries(0, WHOLE_PAGE).items().get(0);

		assertThat(summary.bankDeposited()).isEqualTo(1500);
		assertThat(summary.bankWithdrawn()).isEqualTo(200);
		assertThat(summary.storageDeposited()).isEqualTo(185);
		assertThat(summary.storageWithdrawn()).isEqualTo(300);
		assertThat(summary.net()).isEqualTo(1185);
	}

	@Test
	void totalsEveryKnownAvatarRatherThanOnlyTheAvatarsOfTheServedPage() {
		bankRepo.seedAvatars(List.of("Aurora", "Calix"));
		recomputed("Aurora");
		recomputed("Calix");
		metaRepo.put(getBankPlacement("Aurora"), 1500L);
		metaRepo.put(getBankPlacement("Calix"), 500L);

		AvatarSummaryPage page = tested.summaries(0, 1);

		assertThat(page.items()).hasSize(1);
		assertThat(page.totals().bankDeposited()).isEqualTo(2000);
	}

	@Test
	void totalsTheWholeGoldNetOfEveryKnownAvatarAcrossBothLedgers() {
		bankRepo.seedAvatars(List.of("Aurora"));
		storageRepo.seedAvatars(List.of("Brynja"));
		recomputed("Aurora");
		recomputed("Brynja");
		metaRepo.put(getBankPlacement("Aurora"), 1500L);
		metaRepo.put(getStorageWithdrawal("Aurora"), gold("300"));
		metaRepo.put(getStoragePlacement("Brynja"), gold("370.08"));

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.totals().net()).isEqualTo(1570);
	}

	@Test
	void roundsTheGuildTotalFromTheGuildsExactSumRatherThanAddingTheRoundedRows() {
		bankRepo.seedAvatars(List.of("Aurora", "Boreas", "Calla"));
		recomputed("Aurora");
		recomputed("Boreas");
		recomputed("Calla");
		metaRepo.put(getStoragePlacement("Aurora"), gold("100.4"));
		metaRepo.put(getStoragePlacement("Boreas"), gold("100.4"));
		metaRepo.put(getStoragePlacement("Calla"), gold("100.4"));

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.items()).extracting(AvatarSummary::storageDeposited).containsExactly(100L, 100L, 100L);
		assertThat(page.totals().storageDeposited()).isEqualTo(301);
	}

	@Test
	void servesNoStaleInstantForARowThatTheLastCollectionRefreshed() {
		bankRepo.seedAvatars(List.of("Aurora", "Calix"));
		recomputedAt("Aurora", LAST_COLLECTION);
		recomputedAt("Calix", LAST_COLLECTION);

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.items()).extracting(AvatarSummary::staleSumsFrom).containsOnlyNulls();
		assertThat(page.totals().containsStaleSums()).isFalse();
	}

	@Test
	void servesTheInstantARowsSumsComeFromWhenTheLastCollectionMissedIt() {
		bankRepo.seedAvatars(List.of("Aurora", "Calix"));
		recomputedAt("Aurora", THE_RUN_BEFORE);
		recomputedAt("Calix", LAST_COLLECTION);

		AvatarSummaryPage page = tested.summaries(0, WHOLE_PAGE);

		assertThat(page.items()).extracting(AvatarSummary::avatar, AvatarSummary::staleSumsFrom).containsExactly(tuple("Aurora", THE_RUN_BEFORE), tuple("Calix", null));
	}

	@Test
	void statesThatTheGuildTotalContainsStaleSumsEvenWhenThePageDoesNotShowThatRow() {
		bankRepo.seedAvatars(List.of("Aurora", "Calix"));
		recomputedAt("Aurora", LAST_COLLECTION);
		recomputedAt("Calix", THE_RUN_BEFORE);

		AvatarSummaryPage page = tested.summaries(0, 1);

		assertThat(page.items()).extracting(AvatarSummary::avatar).containsExactly("Aurora");
		assertThat(page.totals().containsStaleSums()).isTrue();
	}

	private void recomputed(String avatar) {
		metaRepo.put(getBankPlacement(avatar), 0L);
		metaRepo.put(getBankWithdrawal(avatar), 0L);
		metaRepo.put(getStoragePlacement(avatar), gold("0"));
		metaRepo.put(getStorageWithdrawal(avatar), gold("0"));
	}

	private void recomputedAt(String avatar, Instant at) {
		recomputed(avatar);
		metaRepo.put(getSumsRecomputedAt(avatar), at);
	}

	private static List<String> avatarsOf(AvatarSummaryPage page) {
		return page.items().stream().map(AvatarSummary::avatar).toList();
	}
}
