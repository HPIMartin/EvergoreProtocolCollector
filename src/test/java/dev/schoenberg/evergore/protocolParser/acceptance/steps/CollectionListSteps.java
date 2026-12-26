package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.AdminPage;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.ShownCollections;
import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall.At;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;
import static org.assertj.core.api.Assertions.assertThat;

public class CollectionListSteps {
	private static final String READ_ADMIN = "read-admin.js";
	private static final String LOADED_AND_NOT_ASKING = "document.querySelector('[data-testid=last-updated]') !== null"
			+ " && !(document.querySelector('[data-testid=start-collection]')?.disabled ?? false)";

	private final AdminsBrowser admins;
	private final CollectionSteps collection;
	private final LedgerFaults faults;
	private final RunningService service;
	private final CollectionStall stall;
	private final ScenarioTime time;
	private final ServiceLog log;
	private final CollectionRuns runs;

	public CollectionListSteps(AdminsBrowser admins, CollectionSteps collection, LedgerFaults faults, RunningService service, CollectionStall stall, ScenarioTime time,
			ServiceLog log, CollectionRuns runs) {
		this.admins = admins;
		this.collection = collection;
		this.faults = faults;
		this.service = service;
		this.stall = stall;
		this.time = time;
		this.log = log;
		this.runs = runs;
	}

	@Then("the admin page lists exactly these collections, in this order:")
	public void theAdminPageListsExactlyTheseCollections(DataTable expected) {
		ShownCollections shown = shownCollections();
		List<List<String>> table = new ArrayList<>();
		table.add(shown.columns());
		table.addAll(shown.rows());

		List<List<String>> listed = expected.asLists().stream().map(row -> row.stream().map(cell -> cell == null ? "" : cell).toList()).toList();

		assertThat(table).isEqualTo(listed);
	}

	@Then("the admin page lists exactly {int} collections, one a day, from {moment} down to {moment}")
	public void theAdminPageListsExactlyCollectionsOneADay(int count, LocalDateTime newest, LocalDateTime oldest) {
		List<String> expectedStarts = Stream.iterate(newest, start -> !start.isBefore(oldest), start -> start.minusDays(1)).map(MINUTE::format).toList();
		assertThat(expectedStarts).as("the days from %s down to %s", newest, oldest).hasSize(count);

		List<String> shownStarts = shownCollections().rows().stream().map(row -> row.getFirst()).toList();

		assertThat(shownStarts).isEqualTo(expectedStarts);
	}

	@Given("the guild's figures were recomputed at {moment}, before the service kept its collections")
	public void theGuildsFiguresWereRecomputedBeforeTheServiceKeptItsCollections(LocalDateTime moment) {
		faults.refuseToSaveTheCollectionList();
		collection.theDailyCollectionRanAt(moment);
	}

	@When("the daily collection falls due at {moment} and the admin opens the admin page while it is reading the guild's stock")
	public void theDailyCollectionFallsDueAndTheAdminOpensTheAdminPageWhileItIsReadingTheStock(LocalDateTime moment) {
		time.setTo(moment);
		stall.arm(At.STOCK);
		runs.dailyStarted(moment, log.lines().size());
		service.startTheDailyCollectionInTheBackground();
		stall.awaitReached();
		admins.openTheAdminPage();
	}

	private ShownCollections shownCollections() {
		MemberBrowser shownOn = admins.current();
		shownOn.awaitUntil(LOADED_AND_NOT_ASKING);
		ShownCollections shown = shownOn.read(READ_ADMIN, AdminPage.class).collections();

		assertThat(shown).as("the table of the last collections on the admin page").isNotNull();
		return shown;
	}
}
