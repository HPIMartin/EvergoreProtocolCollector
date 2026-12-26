package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName.BANK;
import static dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName.STORAGE;

public class ProtocolSteps {
	private static final List<String> NEW_STORAGE_MOVEMENT = List.of("02.01.2026 12:00 Aurora Einlagerung", "1 Eisenbarren");

	private final GameProtocols protocols;
	private final GameStock stock;
	private final LedgerFaults faults;
	private final CollectionSteps collection;
	private final CollectionRuns runs;

	public ProtocolSteps(GameProtocols protocols, GameStock stock, LedgerFaults faults, CollectionSteps collection, CollectionRuns runs) {
		this.protocols = protocols;
		this.stock = stock;
		this.faults = faults;
		this.collection = collection;
		this.runs = runs;
	}

	@Given("the game's {ledger} protocol shows:")
	public void theGamesProtocolShows(LedgerName protocol, String text) {
		List<String> lines = text.lines().toList();
		if (protocol == BANK) {
			protocols.bank().show(lines);
		} else {
			protocols.storage().show(lines);
		}
	}

	@Given("after that collection the game's {ledger} protocol shows:")
	public void afterThatCollectionTheGamesProtocolShows(LedgerName protocol, String text) {
		runs.lastStart();
		theGamesProtocolShows(protocol, text);
	}

	@Given("the game's protocols show no entry")
	public void theGamesProtocolsShowNoEntry() {
		protocols.showNoEntry();
	}

	@Given("the game cannot be reached")
	public void theGameCannotBeReached() {
		protocols.cutOff();
		stock.cutOff();
	}

	@Given("the game cannot be reached and the guild's figures cannot be saved")
	public void theGameCannotBeReachedAndTheGuildsFiguresCannotBeSaved() {
		theGameCannotBeReached();
		theGuildsFiguresCannotBeSaved();
	}

	@Given("the guild bank ledger cannot be saved, the guild's figures cannot be saved and the game serves a stock page of the Stadtlager that cannot be read")
	public void theBankLedgerAndTheFiguresCannotBeSavedAndTheStadtlagerCannotBeRead() {
		theGuildLedgerCannotBeSaved(BANK);
		theGuildsFiguresCannotBeSaved();
		stock.servesAnUnreadablePageOf(Storage.STADTLAGER);
	}

	@Given("the game can be reached again")
	public void theGameCanBeReachedAgain() {
		protocols.reconnect();
		stock.reconnect();
	}

	@Given("the guild {ledger} ledger cannot be saved")
	public void theGuildLedgerCannotBeSaved(LedgerName ledger) {
		faults.refuseToSave(ledger);
	}

	@Given("the game's storage protocol shows a new movement and the guild storage ledger cannot be saved")
	public void theGamesStorageProtocolShowsANewMovementAndTheGuildStorageLedgerCannotBeSaved() {
		runs.lastStart();
		protocols.storage().show(NEW_STORAGE_MOVEMENT);
		faults.refuseToSave(STORAGE);
	}

	@Given("the guild's figures cannot be saved")
	public void theGuildsFiguresCannotBeSaved() {
		faults.refuseToSaveFigures();
	}

	@Given("the guild's figures can be saved again")
	public void theGuildsFiguresCanBeSavedAgain() {
		faults.saveFiguresAgain();
	}

	@When("the daily collection runs")
	public void theDailyCollectionRuns() {
		collection.theDailyCollectionHasRun();
	}
}
