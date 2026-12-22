package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.SecondBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.StockPage;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ViewedBrowser;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.STOCK;
import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;
import static org.assertj.core.api.Assertions.assertThat;

public class StockPageSteps {
	private static final String CATEGORY_COLUMN = "Kategorie";

	private final MemberBrowser browser;
	private final SecondBrowser secondBrowser;
	private final ViewedBrowser viewed;
	private final GameStock stock;
	private final CollectionRuns runs;

	public StockPageSteps(MemberBrowser browser, SecondBrowser secondBrowser, ViewedBrowser viewed, GameStock stock, CollectionRuns runs) {
		this.browser = browser;
		this.secondBrowser = secondBrowser;
		this.viewed = viewed;
		this.stock = stock;
		this.runs = runs;
	}

	@When("a member opens the stock page")
	public void aMemberOpensTheStockPage() {
		browser.opening().open(STOCK);
	}

	@When("the other member opens the stock page")
	public void theOtherMemberOpensTheStockPage() {
		secondBrowser.browser().opening().open(STOCK);
		viewed.lookAt(secondBrowser.browser());
	}

	@Then("the stock page shows under \"Nachkaufen\" exactly: {string}, no quality, no variant, \"Bestand\" {int}, \"Schwelle\" {int}")
	public void theStockPageShowsUnderNachkaufenExactlyOneItem(String item, int quantity, int threshold) {
		List<List<String>> shown = viewed.current().stockPage().warnings();

		assertThat(shown).containsExactly(List.of(item, "", "", String.valueOf(quantity), String.valueOf(threshold)));
	}

	@Then("the stock page shows under \"Nachkaufen\" exactly:")
	public void theStockPageShowsUnderNachkaufenExactly(DataTable expected) {
		List<List<String>> shown = viewed.current().stockPage().warnings();

		assertThat(shown).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the stock page reads {string}")
	public void theStockPageReads(String text) {
		String shown = viewed.current().stockPage().text();

		assertThat(shown).contains(text);
	}

	@Then("the stock page reads no {string}")
	public void theStockPageReadsNo(String text) {
		String shown = viewed.current().stockPage().text();

		assertThat(shown).doesNotContain(text);
	}

	@Then("the stock page reads {string} above {string}")
	public void theStockPageReadsAbove(String upper, String lower) {
		String shown = viewed.current().stockPage().text();

		assertThat(shown).contains(upper, lower);
		assertThat(shown.indexOf(upper)).isLessThan(shown.indexOf(lower));
	}

	@Then("the stock page dates the last failed reading of the guild's stock at {moment}")
	public void theStockPageDatesTheLastFailedReading(LocalDateTime moment) {
		String shown = viewed.current().stockPage().text();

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
		StockPage page = viewed.current().stockPage();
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
		List<List<String>> shown = rowsShownFor(storage, expected);

		assertThat(shown).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the stock page shows the {stockStorage} holding exactly, in this order:")
	public void theStockPageShowsTheStorageHoldingExactlyInThisOrder(Storage storage, DataTable expected) {
		List<List<String>> shown = rowsShownFor(storage, expected);

		assertThat(shown).containsExactlyElementsOf(rowsOf(expected));
	}

	@Then("the stock page heads the {stockStorage}'s items with exactly {namesWithAnd}, in this order")
	public void theStockPageHeadsTheStorageItemsWithExactly(Storage storage, List<String> headings) {
		List<String> shown = viewed.current().stockPage().headingsOf(storage);

		assertThat(shown).containsExactlyElementsOf(headings);
	}

	@Then("the stock page heads no item with a category")
	public void theStockPageHeadsNoItemWithACategory() {
		StockPage page = viewed.current().stockPage();

		List<String> headings = Stream.of(Storage.values()).flatMap(storage -> page.headingsOf(storage).stream()).toList();

		assertThat(headings).isEmpty();
	}

	private List<List<String>> rowsShownFor(Storage storage, DataTable expected) {
		StockPage page = viewed.current().stockPage();
		return expected.row(0).contains(CATEGORY_COLUMN) ? page.rowsWithTheirCategoryOf(storage) : page.rowsOf(storage);
	}

	@Then("the stock page shows the {stockStorage} holding exactly {int} items, in this order, from {string} to {string}")
	public void theStockPageShowsTheStorageHoldingExactlyItemsInThisOrder(Storage storage, int count, String first, String last) {
		List<List<String>> served = stock.rowsHeldIn(storage).stream().map(row -> List.of(row.item(), row.quality(), row.variant(), String.valueOf(row.quantity()))).toList();
		List<List<String>> shown = viewed.current().stockPage().rowsOf(storage);

		assertThat(shown).hasSize(count);
		assertThat(shown.getFirst().getFirst()).isEqualTo(first);
		assertThat(shown.getLast().getFirst()).isEqualTo(last);
		assertThat(shown).containsExactlyElementsOf(served);
	}

	private static List<List<String>> rowsOf(DataTable expected) {
		return expected.cells().subList(1, expected.height()).stream().map(row -> row.stream().map(cell -> cell == null ? "" : cell).toList()).toList();
	}
}
