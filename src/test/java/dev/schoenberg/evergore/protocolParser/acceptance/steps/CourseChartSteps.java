package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.ChartPoint;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.CourseChartLabels;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.CourseChartReading;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ViewedBrowser;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class CourseChartSteps {
	private static final double SAME_PLACE = 1e-6;
	private static final double WHOLE = 100.0;
	private static final int MOMENT_COLUMN = 0;
	private static final int STADTLAGER_COLUMN = 1;
	private static final int GILDENLAGER_COLUMN = 2;

	private final ViewedBrowser viewed;

	public CourseChartSteps(ViewedBrowser viewed) {
		this.viewed = viewed;
	}

	@Then("the course's chart draws a line \"Stadtlager\" and a line \"Gildenlager\" through exactly these points, from left to right:")
	public void theChartDrawsBothLinesThroughExactlyThesePoints(DataTable expected) {
		CourseChartReading chart = theChart();

		List<ChartPoint> stadtlager = chart.pointsOf(Storage.STADTLAGER);
		List<ChartPoint> gildenlager = chart.pointsOf(Storage.GILDENLAGER);
		boolean stadtlagerJoined = chart.joinsEachPointToTheNext(Storage.STADTLAGER);
		boolean gildenlagerJoined = chart.joinsEachPointToTheNext(Storage.GILDENLAGER);

		assertThat(momentsAndQuantitiesOf(stadtlager)).as("the points of the line Stadtlager").isEqualTo(expectedColumn(expected, STADTLAGER_COLUMN));
		assertThat(momentsAndQuantitiesOf(gildenlager)).as("the points of the line Gildenlager").isEqualTo(expectedColumn(expected, GILDENLAGER_COLUMN));
		assertThat(stadtlager).extracting(ChartPoint::x).as("the points of the line Stadtlager, left to right").isSorted();
		assertThat(gildenlager).extracting(ChartPoint::x).as("the points of the line Gildenlager, left to right").isSorted();
		assertThat(stadtlagerJoined).as("the line Stadtlager joins each point to the next and nothing else").isTrue();
		assertThat(gildenlagerJoined).as("the line Gildenlager joins each point to the next and nothing else").isTrue();
	}

	@Then("the chart's points of {moment} and {moment} stand twice as far apart as those of {moment} and {moment}")
	public void theChartsPointsStandTwiceAsFarApart(LocalDateTime firstOfTheFar, LocalDateTime secondOfTheFar, LocalDateTime firstOfTheNear, LocalDateTime secondOfTheNear) {
		CourseChartReading chart = theChart();

		double far = distanceBetween(chart, firstOfTheFar, secondOfTheFar);
		double near = distanceBetween(chart, firstOfTheNear, secondOfTheNear);

		assertThat(far).isCloseTo(2 * near, within(SAME_PLACE));
	}

	@Then("at {moment} the chart's point of the Gildenlager stands half as high above the line of 0 as the point of the Stadtlager")
	public void theGildenlagerStandsHalfAsHigh(LocalDateTime moment) {
		CourseChartReading chart = theChart();

		double gildenlager = heightAbove0(pointAt(chart, Storage.GILDENLAGER, moment));
		double stadtlager = heightAbove0(pointAt(chart, Storage.STADTLAGER, moment));

		assertThat(gildenlager).isCloseTo(stadtlager / 2, within(SAME_PLACE));
	}

	@Then("at {moment} the chart's point of the Gildenlager stands twice as high above the line of 0 as the point of the Stadtlager")
	public void theGildenlagerStandsTwiceAsHigh(LocalDateTime moment) {
		CourseChartReading chart = theChart();

		double gildenlager = heightAbove0(pointAt(chart, Storage.GILDENLAGER, moment));
		double stadtlager = heightAbove0(pointAt(chart, Storage.STADTLAGER, moment));

		assertThat(gildenlager).isCloseTo(stadtlager * 2, within(SAME_PLACE));
	}

	@Then("between {moment} and {moment} both lines run straight on, with no point between")
	public void bothLinesRunStraightOn(LocalDateTime from, LocalDateTime to) {
		CourseChartReading chart = theChart();

		for (Storage storage : Storage.values()) {
			List<LocalDateTime> moments = chart.pointsOf(storage).stream().map(ChartPoint::moment).toList();
			int placeOfFrom = moments.indexOf(from);
			int placeOfTo = moments.indexOf(to);
			boolean joined = chart.joinsEachPointToTheNext(storage);

			assertThat(moments).as("the points of the line %s", storage).contains(from, to);
			assertThat(placeOfTo).as("the point of %s after the point of %s", to, from).isEqualTo(placeOfFrom + 1);
			assertThat(joined).as("the line %s runs straight from %s to %s", storage, from, to).isTrue();
		}
	}

	@Then("the only quantity the course's chart names is {word}")
	public void theOnlyQuantityTheChartNamesIs(String quantity) {
		CourseChartLabels labels = theLabels();

		assertThat(labels.quantities()).containsExactly(quantity);
		assertThat(labels.drawingText()).as("the text inside the drawing").isEmpty();
	}

	@Then("the only quantities the course's chart names are {word} at its foot and {word} at its top")
	public void theOnlyQuantitiesTheChartNamesAre(String foot, String top) {
		CourseChartLabels labels = theLabels();

		assertThat(labels.quantities()).hasSize(2);
		assertThat(labels.foot()).isEqualTo(foot);
		assertThat(labels.top()).isEqualTo(top);
		assertThat(labels.drawingText()).as("the text inside the drawing").isEmpty();
	}

	@Then("the only moments the course's chart names are {moment} below its left end and {moment} below its right end")
	public void theOnlyMomentsTheChartNamesAre(LocalDateTime left, LocalDateTime right) {
		CourseChartLabels labels = theLabels();

		assertThat(labels.moments()).containsExactly(MINUTE.format(left), MINUTE.format(right));
	}

	private CourseChartLabels theLabels() {
		CourseChartLabels labels = viewed.current().courseChartLabels();

		assertThat(labels).as("the chart of the open course").isNotNull();
		return labels;
	}

	private CourseChartReading theChart() {
		CourseChartReading chart = viewed.current().courseChart();

		assertThat(chart).as("the chart of the open course").isNotNull();
		return chart;
	}

	private static double distanceBetween(CourseChartReading chart, LocalDateTime first, LocalDateTime second) {
		return Math.abs(pointAt(chart, Storage.STADTLAGER, second).x() - pointAt(chart, Storage.STADTLAGER, first).x());
	}

	private static ChartPoint pointAt(CourseChartReading chart, Storage storage, LocalDateTime moment) {
		List<ChartPoint> points = chart.pointsOf(storage).stream().filter(point -> point.moment().equals(moment)).toList();

		assertThat(points).as("the points of the line %s at %s", storage, moment).hasSize(1);
		return points.getFirst();
	}

	private static double heightAbove0(ChartPoint point) {
		return WHOLE - point.y();
	}

	private static List<List<String>> momentsAndQuantitiesOf(List<ChartPoint> points) {
		return points.stream().map(point -> List.of(MINUTE.format(point.moment()), String.valueOf(point.quantity()))).toList();
	}

	private static List<List<String>> expectedColumn(DataTable expected, int column) {
		Function<List<String>, List<String>> momentAndQuantity = row -> List.of(row.get(MOMENT_COLUMN), row.get(column).replace(".", ""));
		return expected.cells().subList(1, expected.height()).stream().map(momentAndQuantity).toList();
	}
}
