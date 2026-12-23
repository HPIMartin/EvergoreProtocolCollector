package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.CourseItem;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.CoursePlace;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.OpenedCourse;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ViewedBrowser;

import static org.assertj.core.api.Assertions.assertThat;

public class StockCourseSteps {
	private static final Pattern QUOTED = Pattern.compile("\"([^\"]+)\"");
	private static final Pattern QUALITY = Pattern.compile(" of quality (\\d+) (with|without) \"([^\"]+)\"");

	private final MemberBrowser browser;
	private final ViewedBrowser viewed;
	private final LedgerFaults faults;

	public StockCourseSteps(MemberBrowser browser, ViewedBrowser viewed, LedgerFaults faults) {
		this.browser = browser;
		this.viewed = viewed;
		this.faults = faults;
	}

	@ParameterType("\"[^\"]+\"(?: of quality \\d+ (?:with|without) \"[^\"]+\")?")
	public CourseItem courseItem(String phrase) {
		Matcher name = QUOTED.matcher(phrase);
		name.find();
		Matcher qualified = QUALITY.matcher(phrase);
		if (!qualified.find()) {
			return new CourseItem(name.group(1), Optional.empty(), Optional.empty());
		}
		Optional<String> variant = Optional.of(qualified.group(3)).filter(any -> qualified.group(2).equals("with"));
		return new CourseItem(name.group(1), Optional.of(Integer.valueOf(qualified.group(1))), variant);
	}

	@ParameterType("the Stadtlager|the Gildenlager|\"Nachkaufen\"")
	public CoursePlace courseTable(String phrase) {
		return switch (phrase) {
			case "the Stadtlager" -> CoursePlace.STADTLAGER;
			case "the Gildenlager" -> CoursePlace.GILDENLAGER;
			default -> CoursePlace.NACHKAUFEN;
		};
	}

	@ParameterType("in the Stadtlager|in the Gildenlager|under \"Nachkaufen\"")
	public CoursePlace courseRowPlace(String phrase) {
		return switch (phrase) {
			case "in the Stadtlager" -> CoursePlace.STADTLAGER;
			case "in the Gildenlager" -> CoursePlace.GILDENLAGER;
			default -> CoursePlace.NACHKAUFEN;
		};
	}

	@Given("the course of an item cannot be loaded")
	public void theCourseOfAnItemCannotBeLoaded() {
		faults.withholdCourses();
	}

	@Given("a/the member/admin has opened the course of {courseItem} from {courseTable}")
	public void aMemberHasOpenedTheCourse(CourseItem item, CoursePlace table) {
		browser.courseOpening().open(table, item);
	}

	@When("a/the member/admin opens the course of {courseItem} from {courseTable}")
	public void aMemberOpensTheCourse(CourseItem item, CoursePlace table) {
		browser.courseOpening().open(table, item);
	}

	@Given("the member has closed the course")
	public void theMemberHasClosedTheCourse() {
		browser.courseOpening().close();
	}

	@Given("the member has left the course open")
	public void theMemberHasLeftTheCourseOpen() {
		List<OpenedCourse> courses = browser.openedCourses();

		assertThat(courses).as("the courses open on the page").hasSize(1);
	}

	@When("the member closes the course")
	public void theMemberClosesTheCourse() {
		browser.courseOpening().close();
	}

	@Given("the member has switched the course to {string}")
	public void theMemberHasSwitchedTheCourseTo(String option) {
		browser.courseOpening().switchTo(option);
	}

	@When("the member switches the course to {string}")
	public void theMemberSwitchesTheCourseTo(String option) {
		browser.courseOpening().switchTo(option);
	}

	@Then("the course offers {string} and {string} as its {string}")
	public void theCourseOffersAsItsPeriod(String first, String second, String legend) {
		OpenedCourse.Period period = theOnlyCourse().period();

		assertThat(period).as("the switch of the open course").isNotNull();
		assertThat(period.legend()).isEqualTo(legend);
		assertThat(period.options()).containsExactly(first, second);
	}

	@Then("the course shows its {string} as {string}")
	public void theCourseShowsItsPeriodAs(String legend, String option) {
		OpenedCourse.Period period = theOnlyCourse().period();

		assertThat(period).as("the switch of the open course").isNotNull();
		assertThat(period.legend()).isEqualTo(legend);
		assertThat(period.chosen()).containsExactly(option);
	}

	@Then("the course draws no chart")
	public void theCourseDrawsNoChart() {
		OpenedCourse course = theOnlyCourse();

		assertThat(course.charted()).isFalse();
	}

	@Then("the course is headed {string}")
	public void theCourseIsHeaded(String heading) {
		OpenedCourse course = theOnlyCourse();

		assertThat(course.heading()).isEqualTo(heading);
	}

	@Then("the course lists exactly these readings, in this order:")
	public void theCourseListsExactlyTheseReadings(DataTable expected) {
		OpenedCourse course = theOnlyCourse();

		assertThat(course.readings()).containsExactlyElementsOf(rowsOf(expected));
	}

	@Then("the course reads {string}")
	public void theCourseReads(String text) {
		OpenedCourse course = theOnlyCourse();

		assertThat(course.text()).contains(text);
	}

	@Then("the stock page shows one course, that of {string}, right under its row {courseRowPlace}")
	public void theStockPageShowsOneCourseRightUnderItsRow(String item, CoursePlace place) {
		OpenedCourse course = theOnlyCourse();

		assertThat(course.heading()).isEqualTo("Verlauf: " + item);
		assertThat(course.table()).isEqualTo(place.tableId());
		assertThat(course.itemRow()).as("the row right above the course").isNotEmpty();
		assertThat(course.itemRow().getFirst()).isEqualTo(item);
	}

	@Then("the stock page shows the course of {string}, and no other")
	public void theStockPageShowsTheCourseOfAndNoOther(String item) {
		OpenedCourse course = theOnlyCourse();

		assertThat(course.heading()).isEqualTo("Verlauf: " + item);
	}

	@Then("the stock page shows no course")
	public void theStockPageShowsNoCourse() {
		List<OpenedCourse> courses = viewed.current().openedCourses();

		assertThat(courses).isEmpty();
	}

	private OpenedCourse theOnlyCourse() {
		List<OpenedCourse> courses = viewed.current().openedCourses();

		assertThat(courses).as("the courses open on the stock page").hasSize(1);
		return courses.getFirst();
	}

	private static List<List<String>> rowsOf(DataTable expected) {
		return expected.cells().subList(1, expected.height()).stream().map(row -> row.stream().map(cell -> cell == null ? "" : cell).toList()).toList();
	}
}
