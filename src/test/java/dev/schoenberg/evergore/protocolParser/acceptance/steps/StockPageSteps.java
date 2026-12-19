package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.STOCK;
import static org.assertj.core.api.Assertions.assertThat;

public class StockPageSteps {
	private final MemberBrowser browser;
	private final GameStock stock;

	public StockPageSteps(MemberBrowser browser, GameStock stock) {
		this.browser = browser;
		this.stock = stock;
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
