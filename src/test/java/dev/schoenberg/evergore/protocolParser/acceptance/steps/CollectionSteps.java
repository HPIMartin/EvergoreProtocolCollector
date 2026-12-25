package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import io.cucumber.java.en.Given;

import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static org.assertj.core.api.Assertions.assertThat;

public class CollectionSteps {
	private static final LocalTime COLLECTION_TIME = LocalTime.of(5, 0);
	private static final String READ_THE_GAME = "Extraction finished!";
	private static final String SCRAPE_FAILED = "Scrape failed; the recompute still runs on the stored rows.";
	private static final LocalDate FIRST_DAY = LocalDate.of(2026, 1, 1);

	private final RunningService service;
	private final GameProtocols protocols;
	private final GameStock stock;
	private final ScenarioTime time;
	private final LedgerFaults faults;
	private final ServiceLog log;
	private final CollectionRuns runs;

	public CollectionSteps(RunningService service, GameProtocols protocols, GameStock stock, ScenarioTime time, LedgerFaults faults, ServiceLog log, CollectionRuns runs) {
		this.runs = runs;
		this.stock = stock;
		this.service = service;
		this.protocols = protocols;
		this.time = time;
		this.faults = faults;
		this.log = log;
	}

	@Given("the daily collection has run")
	public void theDailyCollectionHasRun() {
		LocalDate newestDay = protocols.newestMinute().map(LocalDateTime::toLocalDate).orElse(FIRST_DAY);
		time.setToUnlessPinned(newestDay.plusDays(1).atTime(COLLECTION_TIME));
		runTheCollection();
	}

	@Given("the daily collection ran at {moment}")
	public void theDailyCollectionRanAt(LocalDateTime moment) {
		time.setTo(moment);
		runTheCollection();
	}

	@Given("the daily collection ran at {moment} and found {int} {string} in the Stadtlager")
	public void theDailyCollectionRanAtAndFoundInTheStadtlager(LocalDateTime moment, int quantity, String item) {
		stock.holds(Storage.STADTLAGER, List.of(GameStock.Row.of(item, "", "", quantity)));
		theDailyCollectionRanAt(moment);
	}

	@Given("the daily collection ran at {moment} and could not read the guild's stock")
	public void theDailyCollectionRanAtAndCouldNotReadTheStock(LocalDateTime moment) {
		stock.doesNotServe(Storage.STADTLAGER);
		theDailyCollectionRanAt(moment);
		stock.servesAgain(Storage.STADTLAGER);
	}

	private void runTheCollection() {
		int logged = log.lines().size();
		runs.dailyStarted(LocalDateTime.ofInstant(time.now(), APP_ZONE), logged);
		int collections = service.runTheDailyCollection();

		assertThat(collections).as("the daily collections the service scheduled").isEqualTo(1);
		if (protocols.reachable()) {
			String reachedTheIngest = faults.refusesToSaveALedger() ? SCRAPE_FAILED : READ_THE_GAME;
			assertThat(log.lines().subList(logged, log.lines().size())).as("the collection's log").contains(reachedTheIngest);
		}
	}

	@Given("the daily collection ran at {moment}, its protocols and their recompute taking {int} minutes and its reading of the stock {int} minutes")
	public void theDailyCollectionRanAtTakingMinutes(LocalDateTime moment, int protocolMinutes, int stockMinutes) {
		protocols.takes(Duration.ofMinutes(protocolMinutes));
		stock.takes(Duration.ofMinutes(stockMinutes));
		theDailyCollectionRanAt(moment);
	}

	@Given("the daily collection ran at {moment}, its protocols taking {int} minutes and its reading of the stock {int} minutes")
	public void theDailyCollectionRanAtItsProtocolsTakingMinutes(LocalDateTime moment, int protocolMinutes, int stockMinutes) {
		theDailyCollectionRanAtTakingMinutes(moment, protocolMinutes, stockMinutes);
	}

	@Given("the daily collection ran at 05:00 on each of the {int} days from {date} to {date}")
	public void theDailyCollectionRanOnEachOfTheDays(int days, LocalDate first, LocalDate last) {
		assertThat(ChronoUnit.DAYS.between(first, last) + 1).as("the days from %s to %s", first, last).isEqualTo(days);
		for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
			theDailyCollectionRanAt(day.atTime(COLLECTION_TIME));
		}
	}

	@Given("the service cannot save its list of the last collections")
	public void theServiceCannotSaveItsListOfTheLastCollections() {
		faults.refuseToSaveTheCollectionList();
	}

	@Given("the service cannot save its list of the last collections and the daily collection ran at {moment}")
	public void theServiceCannotSaveItsListOfTheLastCollectionsAndTheDailyCollectionRanAt(LocalDateTime moment) {
		faults.refuseToSaveTheCollectionList();
		theDailyCollectionRanAt(moment);
	}

	@Given("a recompute failed at {moment}")
	public void aRecomputeFailedAt(LocalDateTime moment) {
		faults.refuseToSaveFigures();
		theDailyCollectionRanAt(moment);
	}

	@Given("no collection has ever run")
	public void noCollectionHasEverRun() {
		int collections = service.collectionsRun();

		assertThat(collections).isZero();
	}

	@Given("{word}'s stored movements cannot be read")
	public void storedMovementsCannotBeRead(String member) {
		faults.makeUnreadable(member);
	}

	@Given("{word}'s stored movements can be read again")
	public void storedMovementsCanBeReadAgain(String member) {
		faults.makeReadable(member);
	}

	@Given("the figures cannot be loaded")
	public void theFiguresCannotBeLoaded() {
		faults.withholdFigures();
	}
}
