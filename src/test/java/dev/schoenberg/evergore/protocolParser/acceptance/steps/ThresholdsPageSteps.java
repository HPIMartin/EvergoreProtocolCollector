package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.cucumber.datatable.DataTable;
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

	private final MemberBrowser browser;
	private final ViewedBrowser viewed;

	public ThresholdsPageSteps(MemberBrowser browser, ViewedBrowser viewed) {
		this.browser = browser;
		this.viewed = viewed;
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

	@When("the member saves {string} as the threshold of {string} on the page \"Schwellen\"")
	public void theMemberSavesAsTheThresholdOf(String entry, String item) {
		browser.thresholdEntering().save(item, Optional.empty(), Optional.empty(), entry);
	}

	@Then("the page \"Schwellen\" offers exactly:")
	public void thePageOffersExactly(DataTable expected) {
		List<List<String>> offered = viewed.current().thresholdsPage().rows();

		assertThat(offered).containsExactlyInAnyOrderElementsOf(rowsOf(expected));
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
