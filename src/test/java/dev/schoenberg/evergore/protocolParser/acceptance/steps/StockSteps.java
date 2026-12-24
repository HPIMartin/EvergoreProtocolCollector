package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.operator.Answer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockAsker;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockQuestions;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock.Row;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static org.assertj.core.api.Assertions.assertThat;

public class StockSteps {
	private static final String ABSENT = "";
	private static final String ROW_SEPARATOR = "|";
	private static final String CATEGORY_COLUMN = "Kategorie";
	private static final String WHOLE_STOCK = "the stock";
	private static final String ITEM_PREFIX = "Artikel ";
	private static final String WITHOUT_CATEGORIES = " do not fit its rows; its stock is kept without them.";
	private static final int NOT_FOUND = 404;
	private static final int BAD_REQUEST = 400;

	private final GameStock stock;
	private final GameProtocols protocols;
	private final StockRequests requests;
	private final ClientAnswer received;
	private final CollectionRuns runs;
	private final ServiceLog log;
	private final RunningService service;

	public StockSteps(GameStock stock, GameProtocols protocols, StockRequests requests, ClientAnswer received, CollectionRuns runs, ServiceLog log, RunningService service) {
		this.log = log;
		this.service = service;
		this.stock = stock;
		this.protocols = protocols;
		this.requests = requests;
		this.received = received;
		this.runs = runs;
	}

	@Given("(after that collection )the game's {stockStorage} holds:")
	public void theGameStorageHolds(Storage storage, DataTable rows) {
		stock.holds(storage, rows.asMaps().stream().map(StockSteps::rowOf).toList());
	}

	@Given("(after that collection )the game's {stockStorage} holds nothing")
	public void theGameStorageHoldsNothing(Storage storage) {
		stock.holds(storage, List.of());
	}

	@Given("the service holds the stock of {moment}, kept before it read the game's categories, with {int} Gold in the Gildenkasse, holding:")
	public void theServiceHoldsAStockKeptBeforeItReadTheCategories(LocalDateTime moment, int gold, DataTable holdings) {
		List<StockHolding> kept = holdings.asMaps().stream().map(StockSteps::holdingOf).toList();

		service.storeTheStockReading(new StockReading(instantOf(moment), gold, kept));
	}

	@Given("(after that collection )the game's Gildenkasse holds {int} Gold")
	public void theGameGildenkasseHolds(int gold) {
		stock.gildenkasseHolds(gold);
	}

	@Given("the game's {stockStorage} holds {int} different items of Handwerksmaterial, one of each, which the game lists from {string} to {string}")
	public void theGameStorageHoldsDifferentItems(Storage storage, int count, String first, String last) {
		List<Row> rows = IntStream.rangeClosed(1, count).mapToObj(number -> Row.of(ITEM_PREFIX + String.format("%03d", number), ABSENT, ABSENT, 1)).toList();

		assertThat(rows.getFirst().item()).as("the first item the game lists").isEqualTo(first);
		assertThat(rows.getLast().item()).as("the last item the game lists").isEqualTo(last);
		stock.holds(storage, rows);
	}

	@Given("the game serves a stock page of the {stockStorage} that cannot be read")
	public void theGameServesAStockPageThatCannotBeRead(Storage storage) {
		stock.servesAnUnreadablePageOf(storage);
	}

	@Given("the game does not serve the {stockStorage}'s stock")
	public void theGameDoesNotServeTheStorage(Storage storage) {
		stock.doesNotServe(storage);
	}

	@Given("the game serves fewer rows of the {stockStorage}'s stock than its pages announce")
	public void theGameServesFewerRowsThanItsPagesAnnounce(Storage storage) {
		stock.servesFewerRowsThanItAnnounces(storage);
	}

	@Given("the game counts more rows under the {stockStorage}'s categories than its pages announce")
	public void theGameCountsMoreRowsUnderTheCategories(Storage storage) {
		stock.countsMoreRowsUnderItsCategoriesThanItAnnounces(storage);
	}

	@Given("the game counts fewer rows under the {stockStorage}'s categories than its pages announce, and the row it leaves out names its kind")
	public void theGameCountsFewerRowsUnderTheCategories(Storage storage) {
		stock.countsFewerRowsUnderItsCategoriesThanItAnnounces(storage);
	}

	@Given("the game counts a row of the {stockStorage} under another category than the kind the row names")
	public void theGameCountsARowUnderAnotherCategory(Storage storage) {
		stock.countsARowUnderAnotherCategoryThanItsKind(storage);
	}

	@Given("the game splits the {stockStorage}'s {int} {string} into a row of {int} under {string} and a row of {int} under {string}, neither naming its kind")
	public void theGameSplitsAnItemUnderTwoCategories(Storage storage, int quantity, String item, int first, String firstCategory, int second, String secondCategory) {
		Row held = stock.rowsHeldIn(storage).stream().filter(row -> row.item().equals(item)).findFirst().orElseThrow();

		assertThat(held.quantity()).as("how many the storage holds").isEqualTo(quantity).isEqualTo(first + second);
		stock.splits(storage, item, List.of(Row.of(item, ABSENT, ABSENT, first).inCategory(firstCategory), Row.of(item, ABSENT, ABSENT, second).inCategory(secondCategory)));
	}

	@Given("the game's {stockStorage} serves the row {string}, whose quantity is no number")
	public void theGameServesARowWhoseQuantityIsNoNumber(Storage storage, String row) {
		stock.servesTheRowWithNoNumber(storage, row);
	}

	@Given("the game does not serve the Gildenkasse")
	public void theGameDoesNotServeTheGildenkasse() {
		stock.doesNotServeTheGildenkasse();
	}

	@Given("the Gildenkasse's balance cannot be read")
	public void theGildenkassesBalanceCannotBeRead() {
		stock.servesAnUnreadableBalance();
	}

	@Given("the game serves the {stockStorage}'s stock again")
	public void theGameServesTheStorageAgain(Storage storage) {
		stock.servesAgain(storage);
	}

	@Given("the game's protocols cannot be read")
	public void theGameProtocolsCannotBeRead() {
		protocols.cutOff();
	}

	@ParameterType(StockQuestions.PHRASES)
	public String stockQuestion(String phrase) {
		return StockQuestions.of(phrase, () -> instantOf(runs.lastStart()));
	}

	@When("the operator asks the service for {stockQuestion}")
	public void theOperatorAsksTheServiceFor(String address) {
		received.remember(requests.asTheOperator(address));
	}

	@When("a client logged in as {string} with the password {string} asks for {stockQuestion}")
	public void aClientLoggedInAsAsksFor(String name, String password, String address) {
		received.remember(requests.withTheLoginOf(name, password, address));
	}

	@Then("the operator finds the stock read at {moment} with {int} Gold in the Gildenkasse, holding exactly:")
	public void theOperatorFindsTheStockReadAtHoldingExactly(LocalDateTime moment, int gold, DataTable expected) {
		StockAnswer answer = theStockAnswer();

		assertThat(answer.readAt()).as("the moment the reading started").isEqualTo(instantOf(moment).toString());
		assertThat(answer.gildenkasse()).as("the Gildenkasse's gold").isEqualTo(gold);
		assertThat(holdingsOf(answer, expected)).as("what the reading holds").containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the operator finds the stock read at {moment} with {int} Gold in the Gildenkasse and no item")
	public void theOperatorFindsTheStockReadAtWithNoItem(LocalDateTime moment, int gold) {
		StockAnswer answer = theStockAnswer();

		assertThat(answer.readAt()).as("the moment the reading started").isEqualTo(instantOf(moment).toString());
		assertThat(answer.gildenkasse()).as("the Gildenkasse's gold").isEqualTo(gold);
		assertThat(answer.holdingRows()).as("what the reading holds").isEmpty();
	}

	@Then("the operator finds the stock read {int} minutes after that collection started, with {int} Gold in the Gildenkasse, holding exactly:")
	public void theOperatorFindsTheStockReadMinutesAfterThatCollectionStarted(int minutes, int gold, DataTable expected) {
		Instant started = instantOf(runs.lastStart().plusMinutes(minutes));
		StockAnswer answer = theStockAnswer();

		assertThat(answer.readAt()).as("the moment the reading started").isEqualTo(started.toString());
		assertThat(answer.gildenkasse()).as("the Gildenkasse's gold").isEqualTo(gold);
		assertThat(holdingsOf(answer, expected)).as("what the reading holds").containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the operator finds {int} {string} in the Stadtlager in that answer")
	public void theOperatorFindsInTheStadtlagerInThatAnswer(int quantity, String item) {
		List<String> rows = theStockAnswer().holdingRows();

		assertThat(rows).contains(String.join(ROW_SEPARATOR, "Stadtlager", item, ABSENT, ABSENT, String.valueOf(quantity)));
	}

	@Then("the operator finds none of {namesWithAnd} in that answer")
	public void theOperatorFindsNoneOfInThatAnswer(List<String> names) {
		String body = received.current().body();

		assertThat(body).as("the answer").doesNotContain(names);
	}

	@Then("the operator finds the moments {string}")
	public void theOperatorFindsTheMoments(String moments) {
		List<String> expected = List.of(moments.split(", ")).stream().map(StockSteps::momentText).toList();

		assertThat(StockAnswer.of(received.current()).moments()).as("the moments of the readings, newest first").containsExactlyElementsOf(expected);
	}

	@Then("the operator finds no moment")
	public void theOperatorFindsNoMoment() {
		StockAnswer answer = StockAnswer.of(received.current());

		assertThat(answer.status()).as("the answer's status: " + answer.body()).isEqualTo(200);
		assertThat(answer.moments()).as("the moments of the readings").isEmpty();
	}

	@Then("the operator finds the moments of the guild's stock readings, asked for with {stockAsker}, to be {string}")
	public void theOperatorFindsTheMomentsAskedForWithTheLoginToBe(StockAsker asker, String moments) {
		Answer answer = asker.asks(requests, StockQuestions.MOMENTS);
		List<String> expected = List.of(moments.split(", ")).stream().map(StockSteps::momentText).toList();

		assertThat(StockAnswer.of(answer).moments()).as("the moments of the readings, newest first").containsExactlyElementsOf(expected);
	}

	@Then("the operator finds the failed reading of {stockPart} at {moment} named in the service's log")
	public void theOperatorFindsTheFailedReadingNamedInTheLog(String part, LocalDateTime moment) {
		List<String> lines = log.lines();
		List<String> sinceThatCollectionStarted = lines.subList(runs.logSizeAtStartOf(moment), lines.size());

		assertThat(sinceThatCollectionStarted).as("the log since the collection of " + moment).contains(failureLine(part));
	}

	@Then("the operator finds the {stockStorage}, and no other storage, named in the service's log as read without its categories")
	public void theOperatorFindsTheStorageNamedAsReadWithoutItsCategories(Storage storage) {
		List<String> named = log.lines().stream().filter(line -> line.endsWith(WITHOUT_CATEGORIES)).toList();

		assertThat(named).as("the log's lines of storages read without their categories").containsExactly("The categories of the " + nameOf(storage) + WITHOUT_CATEGORIES);
	}

	@Then("the operator finds the answer that the moment cannot be read")
	public void theOperatorFindsTheAnswerThatTheMomentCannotBeRead() {
		Answer answer = received.current();

		assertThat(answer.status()).as("the answer's status").isEqualTo(BAD_REQUEST);
		assertThat(answer.body()).as("the answer's body").isEmpty();
	}

	@Then("the operator finds the answer that no such stock is kept")
	public void theOperatorFindsTheAnswerThatNoSuchStockIsKept() {
		Answer answer = received.current();

		assertThat(answer.status()).as("the answer's status").isEqualTo(NOT_FOUND);
		assertThat(answer.body()).as("the answer's body").isEmpty();
	}

	private StockAnswer theStockAnswer() {
		StockAnswer answer = StockAnswer.of(received.current());

		assertThat(answer.status()).as("the answer's status: " + answer.body()).isEqualTo(200);
		return answer;
	}

	private static String nameOf(Storage storage) {
		return switch (storage) {
			case STADTLAGER -> "Stadtlager";
			case GILDENLAGER -> "Gildenlager";
		};
	}

	private static String failureLine(String part) {
		String place = part.equals(WHOLE_STOCK) ? "" : " at " + part.replace(" with the row ", ", at the row ");
		return "Reading the guild's stock failed" + place + "; no reading is kept.";
	}

	private static Row rowOf(Map<String, String> cells) {
		Row item = Row.of(cell(cells, "Gegenstand"), cell(cells, "Qualität"), cell(cells, "Variante"), Integer.parseInt(cell(cells, "Menge")));
		Row row = cells.containsKey(CATEGORY_COLUMN) ? item.inCategory(cell(cells, CATEGORY_COLUMN)) : item;
		Optional<String> owner = Optional.of(cell(cells, "Besitzer")).filter(name -> !name.isBlank());
		Optional<String> access = Optional.of(cell(cells, "Zugriff")).filter(mark -> !mark.isBlank());
		return owner.isPresent() && access.isPresent() ? row.ownedBy(owner.get(), access.get()) : row;
	}

	private static List<String> holdingsOf(StockAnswer answer, DataTable expected) {
		return namesCategory(expected) ? answer.holdingRowsWithTheirCategory() : answer.holdingRows();
	}

	private static boolean namesCategory(DataTable expected) {
		return expected.row(0).contains(CATEGORY_COLUMN);
	}

	private static StockHolding holdingOf(Map<String, String> cells) {
		Storage storage = Storage.valueOf(cell(cells, "Lager").toUpperCase(Locale.ROOT));
		Optional<Integer> quality = Optional.of(cell(cells, "Qualität")).filter(text -> !text.isBlank()).map(Integer::valueOf);
		Optional<String> variant = Optional.of(cell(cells, "Variante")).filter(text -> !text.isBlank());
		return new StockHolding(storage, cell(cells, "Gegenstand"), quality, variant, Integer.parseInt(cell(cells, "Menge")), Optional.empty());
	}

	private static List<String> rowsOf(DataTable expected) {
		List<String> columns = namesCategory(expected)
				? List.of("Lager", CATEGORY_COLUMN, "Gegenstand", "Qualität", "Variante", "Menge")
				: List.of("Lager", "Gegenstand", "Qualität", "Variante", "Menge");
		return expected.asMaps().stream().map(cells -> String.join(ROW_SEPARATOR, columns.stream().map(column -> cell(cells, column)).toList())).toList();
	}

	private static String cell(Map<String, String> cells, String column) {
		return Optional.ofNullable(cells.get(column)).orElse(ABSENT);
	}

	private static Instant instantOf(LocalDateTime moment) {
		return moment.atZone(APP_ZONE).toInstant();
	}

	private static String momentText(String moment) {
		return instantOf(LocalDateTime.parse(moment, MINUTE)).toString();
	}
}
