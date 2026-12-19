package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.StockPage;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.STOCK;
import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;
import static org.assertj.core.api.Assertions.assertThat;

public class StockPageSteps {
	private final MemberBrowser browser;
	private final GameStock stock;
	private final CollectionRuns runs;

	public StockPageSteps(MemberBrowser browser, GameStock stock, CollectionRuns runs) {
		this.browser = browser;
		this.stock = stock;
		this.runs = runs;
	}

	@When("a member opens the stock page")
	public void aMemberOpensTheStockPage() {
		browser.opening().open(STOCK);
	}

	@Then("the stock page reads {string}")
	public void theStockPageReads(String text) {
		String shown = browser.stockPage().text();

		assertThat(shown).contains(text);
	}

	@Then("the stock page reads no {string}")
	public void theStockPageReadsNo(String text) {
		String shown = browser.stockPage().text();

		assertThat(shown).doesNotContain(text);
	}

	@Then("the stock page reads {string} above {string}")
	public void theStockPageReadsAbove(String upper, String lower) {
		String shown = browser.stockPage().text();

		assertThat(shown).contains(upper, lower);
		assertThat(shown.indexOf(upper)).isLessThan(shown.indexOf(lower));
	}

	@Then("the stock page dates the last failed reading of the guild's stock at {moment}")
	public void theStockPageDatesTheLastFailedReading(LocalDateTime moment) {
		String shown = browser.stockPage().text();

		assertThat(shown).contains("Der Bestand konnte am " + MINUTE.format(moment) + " nicht gelesen werden.");
	}

	@Then("the member finds the stock read at {moment} with {int} Gold in the Gildenkasse, holding exactly:")
	public void theMemberFindsTheStockReadAtHoldingExactly(LocalDateTime moment, int gold, DataTable expected) {
		assertTheStockPageShows(moment, gold, expected);
	}

	@Then("the member finds the stock read {int} minutes after that collection started, with {int} Gold in the Gildenkasse, holding exactly:")
	public void theMemberFindsTheStockReadMinutesAfterThatCollectionStarted(int minutes, int gold, DataTable expected) {
		assertTheStockPageShows(runs.lastStart().plusMinutes(minutes), gold, expected);
	}

	private void assertTheStockPageShows(LocalDateTime moment, int gold, DataTable expected) {
		StockPage page = browser.stockPage();
		List<List<String>> shown = Stream
				.of(Storage.values())
				.flatMap(storage -> page.rowsOf(storage).stream().map(row -> withTheStorageAndTheQuantityUngrouped(storage, row)))
				.toList();

		assertThat(page.text()).contains("Stand: " + MINUTE.format(moment));
		assertThat(page.text()).contains("Gildenkasse: " + String.format(Locale.GERMANY, "%,d", gold) + " Gold");
		assertThat(shown).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	private static List<String> withTheStorageAndTheQuantityUngrouped(Storage storage, List<String> row) {
		String name = storage.name().charAt(0) + storage.name().substring(1).toLowerCase(Locale.ROOT);
		return Stream.concat(Stream.of(name), Stream.concat(row.subList(0, row.size() - 1).stream(), Stream.of(row.getLast().replace(".", "")))).toList();
	}

	@Then("the stock page shows the {stockStorage} holding exactly:")
	public void theStockPageShowsTheStorageHoldingExactly(Storage storage, DataTable expected) {
		List<List<String>> shown = browser.stockPage().rowsOf(storage);

		assertThat(shown).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the stock page shows the {stockStorage} holding exactly, in this order:")
	public void theStockPageShowsTheStorageHoldingExactlyInThisOrder(Storage storage, DataTable expected) {
		List<List<String>> shown = browser.stockPage().rowsOf(storage);

		assertThat(shown).containsExactlyElementsOf(rowsOf(expected));
	}

	@Then("the stock page shows the {stockStorage} holding exactly {int} items, in this order, from {string} to {string}")
	public void theStockPageShowsTheStorageHoldingExactlyItemsInThisOrder(Storage storage, int count, String first, String last) {
		List<List<String>> served = stock.rowsHeldIn(storage).stream().map(row -> List.of(row.item(), row.quality(), row.variant(), String.valueOf(row.quantity()))).toList();
		List<List<String>> shown = browser.stockPage().rowsOf(storage);

		assertThat(shown).hasSize(count);
		assertThat(shown.getFirst().getFirst()).isEqualTo(first);
		assertThat(shown.getLast().getFirst()).isEqualTo(last);
		assertThat(shown).containsExactlyElementsOf(served);
	}

	private static List<List<String>> rowsOf(DataTable expected) {
		return expected.cells().subList(1, expected.height()).stream().map(row -> row.stream().map(cell -> cell == null ? "" : cell).toList()).toList();
	}
}
