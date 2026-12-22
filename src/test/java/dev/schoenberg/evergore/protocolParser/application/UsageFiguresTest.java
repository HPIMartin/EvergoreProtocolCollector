package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordState;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;

import static org.assertj.core.api.Assertions.assertThat;

class UsageFiguresTest {
	private static final Instant NOW = Instant.parse("2026-04-05T10:00:00Z");
	private static final Instant SAME_BERLIN_TIME_THIRTY_DAYS_BACK = Instant.parse("2026-03-06T11:00:00Z");
	private static final Instant ALL_THE_TIME = Instant.EPOCH;
	private static final long LOST_SINCE_THE_START = 3;
	private static final UsageViews NO_VIEWS = new UsageViews(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
	private static final UsageCounts NOTHING = new UsageCounts(0, 0, 0, 0, Optional.empty(), NO_VIEWS);

	private final InMemoryAccounts accounts = new InMemoryAccounts(new ArrayList<>());
	private final CannedUsageReader records = new CannedUsageReader();
	private final UsageFigures tested = new UsageFigures(accounts, records, () -> LOST_SINCE_THE_START, Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void listsEveryAccountInGermanOrderWithNothingCountedWhileItHasNoRecords() {
		accounts.hold(account("Zephyr"));
		accounts.hold(account("Aurora"));
		accounts.hold(account("Ärger"));

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().accounts())
				.containsExactly(new AccountUsage("Ärger", NOTHING), new AccountUsage("Aurora", NOTHING), new AccountUsage("Zephyr", NOTHING));
		assertThat(report.allTheTime().accounts()).isEqualTo(report.lastThirtyDays().accounts());
	}

	@Test
	void countsTheLoginsPageLoadsAndLogoutsOfEachAccountFromTheSameBerlinTimeThirtyDaysBackAndOverAllTheTime() {
		accounts.hold(account("Aurora"));
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LOGIN, 2);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.PAGE_LOAD, 5);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LOGOUT, 1);
		records.counts(ALL_THE_TIME, "aurora", UsageKind.LOGIN, 3);
		records.counts(ALL_THE_TIME, "aurora", UsageKind.PAGE_LOAD, 7);
		records.counts(ALL_THE_TIME, "aurora", UsageKind.LOGOUT, 2);

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().accounts()).containsExactly(new AccountUsage("Aurora", new UsageCounts(2, 5, 1, 0, Optional.empty(), NO_VIEWS)));
		assertThat(report.allTheTime().accounts()).containsExactly(new AccountUsage("Aurora", new UsageCounts(3, 7, 2, 0, Optional.empty(), NO_VIEWS)));
	}

	@Test
	void countsTheBerlinDaysOfEachAccountInEachWindowAndGivesItsLatestUseOverAllTheTimeInBoth() {
		accounts.hold(account("Aurora"));
		records.days(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-03"));
		records.days(ALL_THE_TIME, "aurora", LocalDate.parse("2026-02-01"), LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-03"));
		Instant latest = Instant.parse("2026-04-03T19:15:00Z");
		records.latest("aurora", latest);

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().accounts()).containsExactly(new AccountUsage("Aurora", new UsageCounts(0, 0, 0, 2, Optional.of(latest), NO_VIEWS)));
		assertThat(report.allTheTime().accounts()).containsExactly(new AccountUsage("Aurora", new UsageCounts(0, 0, 0, 3, Optional.of(latest), NO_VIEWS)));
	}

	@Test
	void addsUpTheAccountsInTheGuildRowCountingTheDaysAnyMemberUsedTheAppAndLeavingTheAdminKeyOut() {
		accounts.hold(account("Aurora"));
		accounts.hold(account("Boreas"));
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LOGIN, 2);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.PAGE_LOAD, 3);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LOGOUT, 1);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.LOGIN, 1);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.PAGE_LOAD, 4);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.LOGIN, 5);
		records.days(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-03"));
		records.days(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", LocalDate.parse("2026-04-03"), LocalDate.parse("2026-04-04"));
		records.days(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, LocalDate.parse("2026-04-02"));
		Instant latestOfAMember = Instant.parse("2026-04-04T08:00:00Z");
		records.latest("aurora", Instant.parse("2026-04-03T19:15:00Z"));
		records.latest("boreas", latestOfAMember);
		records.latest(AdminKey.NAME, Instant.parse("2026-04-05T09:00:00Z"));

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().guild()).isEqualTo(new UsageCounts(3, 7, 1, 3, Optional.of(latestOfAMember), NO_VIEWS));
		assertThat(report.allTheTime().guild()).isEqualTo(new UsageCounts(0, 0, 0, 0, Optional.of(latestOfAMember), NO_VIEWS));
	}

	@Test
	void givesTheAdminKeyARowOfItsOwnInEachWindow() {
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.LOGIN, 1);
		records.counts(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.PAGE_LOAD, 2);
		records.counts(ALL_THE_TIME, AdminKey.NAME, UsageKind.LOGIN, 4);
		records.days(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, LocalDate.parse("2026-04-02"));
		Instant latest = Instant.parse("2026-04-02T07:02:00Z");
		records.latest(AdminKey.NAME, latest);

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().adminKey()).isEqualTo(new UsageCounts(1, 2, 0, 1, Optional.of(latest), NO_VIEWS));
		assertThat(report.allTheTime().adminKey()).isEqualTo(new UsageCounts(4, 0, 0, 0, Optional.of(latest), NO_VIEWS));
	}

	@Test
	void countsEachViewAndOptionOfAnAccountInEachWindow() {
		accounts.hold(account("Aurora"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_OVERVIEW, null, 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_EXPLANATION, null, 3);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_ADMIN, null, 4);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_PASSWORD_CHANGE, null, 5);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_NONE, null, 6);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.OVERVIEW_SORT, "avatar ascending", 8);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.OVERVIEW_SORT, "figure descending", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LEDGER_SORT, "bank amount ascending", 9);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LEDGER_SORT, "storage name descending", 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LEDGER_PAGE, "next", 10);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LEDGER_PAGE, "previous", 3);
		records.details(ALL_THE_TIME, "aurora", UsageKind.VIEW_OVERVIEW, null, 20);

		UsageReport report = tested.report();

		UsageViews recent = viewsOf(report.lastThirtyDays(), "Aurora");
		assertThat(List
				.of(recent.overview(), recent.explanation(), recent.admin(), recent.passwordChange(), recent.noView(), recent.overviewSorted(), recent.ledgerSorted(),
						recent.ledgerPaged()))
				.containsExactly(2, 3, 4, 5, 6, 9, 11, 13);
		assertThat(viewsOf(report.allTheTime(), "Aurora").overview()).isEqualTo(20);
	}

	@Test
	void countsTheViewsOfTheStockPageOfAnAccountApartFromTheOverview() {
		accounts.hold(account("Aurora"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_OVERVIEW, null, 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_STOCK, null, 7);

		UsageReport report = tested.report();

		UsageViews recent = viewsOf(report.lastThirtyDays(), "Aurora");
		assertThat(List.of(recent.overview(), recent.stock())).containsExactly(2, 7);
	}

	@Test
	void countsTheViewsOfThePageThresholdsOfAnAccountApartFromTheStockPage() {
		accounts.hold(account("Boreas"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.VIEW_STOCK, null, 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.VIEW_THRESHOLDS, null, 5);

		UsageReport report = tested.report();

		UsageViews recent = viewsOf(report.lastThirtyDays(), "Boreas");
		assertThat(List.of(recent.stock(), recent.thresholds())).containsExactly(2, 5);
	}

	@Test
	void addsUpTheViewsOfThePageThresholdsInTheGuildRowAndCountsTheAdminKeyApart() {
		accounts.hold(account("Aurora"));
		accounts.hold(account("Boreas"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_THRESHOLDS, null, 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.VIEW_THRESHOLDS, null, 3);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.VIEW_THRESHOLDS, null, 10);

		UsageReport report = tested.report();

		assertThat(List.of(report.lastThirtyDays().guild().views().thresholds(), report.lastThirtyDays().adminKey().views().thresholds())).containsExactly(5, 10);
	}

	@Test
	void countsOnlyTheSwitchesToBeforeDeductionsAsThatOption() {
		accounts.hold(account("Aurora"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LAST_COLUMN_SWITCH, "balance", 7);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.LAST_COLUMN_SWITCH, "contribution", 11);

		UsageReport report = tested.report();

		assertThat(viewsOf(report.lastThirtyDays(), "Aurora").beforeDeductions()).isEqualTo(7);
	}

	@Test
	void countsALedgerAsTheMembersOwnWhenItsNameFoldsToTheAccountsAndAsAnotherMembersOtherwiseOrWithoutAName() {
		accounts.hold(account("Ärger"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_BANK, "Ärger", 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_BANK, "Aurora", 3);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_BANK, null, 4);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_STORAGE, " ÄRGER", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_STORAGE, "Boreas", 5);

		UsageReport report = tested.report();

		UsageViews views = viewsOf(report.lastThirtyDays(), "Ärger");
		assertThat(List.of(views.bankOwn(), views.bankOthers(), views.storageOwn(), views.storageOthers())).containsExactly(2, 7, 1, 5);
	}

	@Test
	void addsUpTheViewsOfTheMembersInTheGuildRowAndLeavesTheAdminKeyOut() {
		accounts.hold(account("Aurora"));
		accounts.hold(account("Boreas"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_OVERVIEW, null, 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.VIEW_OVERVIEW, null, 3);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.VIEW_OVERVIEW, null, 10);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_BANK, "Aurora", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.VIEW_BANK, "Aurora", 2);

		UsageReport report = tested.report();

		UsageViews guild = report.lastThirtyDays().guild().views();
		assertThat(List.of(guild.overview(), guild.bankOwn(), guild.bankOthers())).containsExactly(5, 1, 2);
	}

	@Test
	void countsTheViewsOfTheAdminKeyInItsOwnRowAndAlwaysAsOthersLedgers() {
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.VIEW_OVERVIEW, null, 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.VIEW_BANK, "Aurora", 2);

		UsageReport report = tested.report();

		UsageViews adminKey = report.lastThirtyDays().adminKey().views();
		assertThat(List.of(adminKey.overview(), adminKey.bankOwn(), adminKey.bankOthers())).containsExactly(1, 0, 2);
	}

	@Test
	void namesForEachMemberTheLedgersOfOthersOpenedInGermanOrderWithTheBankBeforeTheStorageOfAnAvatar() {
		accounts.hold(account("Aurora"));
		accounts.hold(account("Boreas"));
		accounts.hold(account("Ärger"));
		accounts.hold(account("Zephyr"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_STORAGE, "Boreas", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_BANK, "Boreas", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_STORAGE, "Ärger", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "boreas", UsageKind.VIEW_BANK, "Ärger", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_BANK, "Aurora", 1);

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().ledgersOfOthers())
				.containsExactly(new MemberLedgers("Ärger", List.of(new OpenedLedger(UsageLedger.BANK, "Aurora", 1))),
						new MemberLedgers("Aurora",
								List
										.of(new OpenedLedger(UsageLedger.STORAGE, "Ärger", 1), new OpenedLedger(UsageLedger.BANK, "Boreas", 1),
												new OpenedLedger(UsageLedger.STORAGE, "Boreas", 1))),
						new MemberLedgers("Boreas", List.of(new OpenedLedger(UsageLedger.BANK, "Ärger", 1))));
	}

	@Test
	void addsUpTheRecordsOfOneLedgerOfAnotherMember() {
		accounts.hold(account("Aurora"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_STORAGE, "Boreas", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "aurora", UsageKind.VIEW_STORAGE, "Boreas", 2);

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().ledgersOfOthers()).containsExactly(new MemberLedgers("Aurora", List.of(new OpenedLedger(UsageLedger.STORAGE, "Boreas", 3))));
	}

	@Test
	void namesNoOwnLedgerNoViewWithoutANameAndNoLedgerTheAdminKeyOpened() {
		accounts.hold(account("Ärger"));
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_BANK, "Ärger", 2);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_STORAGE, " ÄRGER", 1);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_BANK, null, 4);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, "ärger", UsageKind.VIEW_OVERVIEW, null, 3);
		records.details(SAME_BERLIN_TIME_THIRTY_DAYS_BACK, AdminKey.NAME, UsageKind.VIEW_BANK, "Ärger", 5);

		UsageReport report = tested.report();

		assertThat(report.lastThirtyDays().ledgersOfOthers()).isEmpty();
	}

	@Test
	void namesTheLedgersOfOthersOfEachWindowFromItsOwnRecords() {
		accounts.hold(account("Aurora"));
		records.details(ALL_THE_TIME, "aurora", UsageKind.VIEW_BANK, "Boreas", 2);

		UsageReport report = tested.report();

		assertThat(List.of(report.lastThirtyDays().ledgersOfOthers(), report.allTheTime().ledgersOfOthers()))
				.containsExactly(List.of(), List.of(new MemberLedgers("Aurora", List.of(new OpenedLedger(UsageLedger.BANK, "Boreas", 2)))));
	}

	@Test
	void givesTheBerlinDayOfTheFirstRecordAndHowManyRecordsWereLostSinceTheStart() {
		records.first(Instant.parse("2026-03-31T22:30:00Z"));

		UsageReport report = tested.report();

		assertThat(report.recordedSince()).contains(LocalDate.parse("2026-04-01"));
		assertThat(report.lostSinceStart()).isEqualTo(LOST_SINCE_THE_START);
	}

	private static UsageViews viewsOf(UsageWindow window, String name) {
		return window.accounts().stream().filter(account -> account.name().equals(name)).findFirst().orElseThrow().counts().views();
	}

	private static Account account(String avatar) {
		return new Account(avatar, "hashed:" + avatar, PasswordState.CHOSEN, Role.MEMBER, Optional.empty());
	}
}
