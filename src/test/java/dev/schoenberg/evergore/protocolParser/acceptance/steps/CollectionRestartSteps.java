package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;

import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionStall.At;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;

public class CollectionRestartSteps {
	private static final String ADMIN_PAGE = "/admin";
	private static final String MOMENT = "\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}";
	private static final int MOMENT_LENGTH = 16;

	private final RunningService service;
	private final CollectionStall stall;
	private final ScenarioTime time;
	private final ServiceLog log;
	private final CollectionRuns runs;
	private final MemberBrowser browser;

	public CollectionRestartSteps(RunningService service, CollectionStall stall, ScenarioTime time, ServiceLog log, CollectionRuns runs, MemberBrowser browser) {
		this.service = service;
		this.stall = stall;
		this.time = time;
		this.log = log;
		this.runs = runs;
		this.browser = browser;
	}

	@ParameterType("the daily collection of " + MOMENT + "|a collection the admin had started on the admin page at " + MOMENT)
	public RunningCollection runningCollection(String phrase) {
		LocalDateTime start = LocalDateTime.parse(phrase.substring(phrase.length() - MOMENT_LENGTH), MINUTE);
		return new RunningCollection(phrase.startsWith("a collection the admin"), start);
	}

	@ParameterType("reading the game's protocols|recomputing the guild's figures|reading the guild's stock")
	public At doing(String phrase) {
		return switch (phrase) {
			case "reading the game's protocols" -> At.PROTOCOLS;
			case "recomputing the guild's figures" -> At.RECOMPUTE;
			default -> At.STOCK;
		};
	}

	@Given("the service was restarted while {runningCollection} was {doing}")
	public void theServiceWasRestartedWhile(RunningCollection collection, At doing) {
		time.setTo(collection.start());
		stall.arm(doing);
		if (collection.byHand()) {
			runs.startedByHand(collection.start(), log.lines().size());
			browser.opening().openAsTheAdmin(ADMIN_PAGE);
			browser.collectionStart().click();
		} else {
			runs.dailyStarted(collection.start(), log.lines().size());
			service.startTheDailyCollectionInTheBackground();
		}
		stall.awaitReached();
		service.restartLeavingTheRunningCollectionsBehind();
	}

	public record RunningCollection(boolean byHand, LocalDateTime start) {}
}
