package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.ThresholdsPage;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ViewedBrowser;

import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.THRESHOLDS;
import static org.assertj.core.api.Assertions.assertThat;

public class ThresholdsPageSteps {
	private static final String REFUSAL = "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000.";
	private static final int ITEM_COLUMNS = 3;

	private final MemberBrowser browser;
	private final ViewedBrowser viewed;

	public ThresholdsPageSteps(MemberBrowser browser, ViewedBrowser viewed) {
		this.browser = browser;
		this.viewed = viewed;
	}

	@ParameterType("the stock page's \"Nachkaufen\"|the page \"Schwellen\"")
	public Function<MemberBrowser, List<List<String>>> shownList(String phrase) {
		if (phrase.equals("the page \"Schwellen\"")) {
			return opened -> opened.thresholdsPage().rows().stream().map(row -> row.subList(0, ITEM_COLUMNS)).toList();
		}
		return opened -> opened.stockPage().warnings().stream().map(row -> row.subList(0, ITEM_COLUMNS)).toList();
	}

	@Then("{shownList} lists these items in this order:")
	public void theListShowsTheseItemsInThisOrder(Function<MemberBrowser, List<List<String>>> list, DataTable expected) {
		List<List<String>> wanted = rowsOf(expected);

		List<List<String>> shown = list.apply(viewed.current()).stream().filter(wanted::contains).toList();

		assertThat(shown).isEqualTo(wanted);
	}

	@Given("the admin has set these thresholds on the page \"Schwellen\":")
	public void theAdminHasSetTheseThresholds(DataTable thresholds) {
		theMemberHasSetTheseThresholds(thresholds);
	}

	@Given("the member has saved {string} as the threshold of {string} on the page \"Schwellen\"")
	public void theMemberHasSavedAsTheThresholdOf(String entry, String item) {
		browser.thresholdEntering().keep(item, Optional.empty(), Optional.empty(), entry);
	}

	@Given("the member has saved the threshold of {string} with an empty field on the page \"Schwellen\"")
	public void theMemberHasSavedTheThresholdWithAnEmptyField(String item) {
		browser.thresholdEntering().keep(item, Optional.empty(), Optional.empty(), "");
	}

	@Given("the member has set these thresholds on the page \"Schwellen\":")
	public void theMemberHasSetTheseThresholds(DataTable thresholds) {
		browser.opening().open(THRESHOLDS);
		for (Map<String, String> row : thresholds.asMaps()) {
			browser
					.thresholdEntering()
					.keep(cell(row, "Gegenstand"), Optional.of(cell(row, "Qualität")).filter(text -> !text.isEmpty()).map(Integer::valueOf),
							Optional.of(cell(row, "Variante")).filter(text -> !text.isEmpty()), cell(row, "Schwelle"));
		}
	}

	@Given("the admin has chosen on the page \"Schwellen\" what the stock page shows:")
	public void theAdminHasChosenWhatTheStockPageShows(DataTable choices) {
		theMemberHasChosenWhatTheStockPageShows(choices);
	}

	@Given("the member has chosen on the page \"Schwellen\" what the stock page shows:")
	public void theMemberHasChosenWhatTheStockPageShows(DataTable choices) {
		browser.opening().open(THRESHOLDS);
		for (Map<String, String> row : choices.asMaps()) {
			browser
					.thresholdChoosing()
					.tickTo(cell(row, "Gegenstand"), Optional.of(cell(row, "Qualität")).filter(text -> !text.isEmpty()).map(Integer::valueOf),
							Optional.of(cell(row, "Variante")).filter(text -> !text.isEmpty()), cell(row, "Zeigen").equals("ja"));
		}
	}

	@When("the member saves {string} as the threshold of {string} on the page \"Schwellen\"")
	public void theMemberSavesAsTheThresholdOf(String entry, String item) {
		browser.thresholdEntering().save(item, Optional.empty(), Optional.empty(), entry);
	}

	@Then("the page \"Schwellen\" offers exactly:")
	public void thePageOffersExactly(DataTable expected) {
		List<List<String>> offered = viewed.current().thresholdsPage().rows();

		assertThat(offered).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the page \"Schwellen\" shows for the stock page exactly:")
	public void thePageShowsForTheStockPageExactly(DataTable expected) {
		List<List<String>> chosen = viewed.current().thresholdsPage().choices();

		assertThat(chosen).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
	}

	@Then("the page offers no item and no threshold")
	public void thePageOffersNoItemAndNoThreshold() {
		ThresholdsPage page = viewed.current().thresholdsPage();

		assertThat(page.rows()).isEmpty();
	}

	@Then("the page shows no refusal")
	public void thePageShowsNoRefusal() {
		String shown = viewed.current().thresholdsPage().text();

		assertThat(shown).doesNotContain(REFUSAL);
	}

	@Then("the page \"Schwellen\" shows {string} as the threshold of {string}")
	public void thePageShowsAsTheThresholdOf(String kept, String item) {
		List<List<String>> offered = viewed.current().thresholdsPage().rows();

		assertThat(offered).contains(List.of(item, "", "", kept));
	}

	private static List<List<String>> rowsOf(DataTable expected) {
		return expected.cells().subList(1, expected.height()).stream().map(row -> row.stream().map(cell -> cell == null ? "" : cell).toList()).toList();
	}

	private static String cell(Map<String, String> row, String column) {
		return Optional.ofNullable(row.get(column)).orElse("");
	}
}
