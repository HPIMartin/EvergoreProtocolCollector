package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;

public record CourseChartReading(String first, String last, String top, Line stadtlager, Line gildenlager) {
	public record Mark(String x, String y) {}

	public record Segment(String x1, String y1, String x2, String y2) {}

	public record Line(List<Mark> points, List<Segment> segments) {}

	public List<ChartPoint> pointsOf(Storage storage) {
		ChartScale scale = scale();
		return lineOf(storage)
				.points()
				.stream()
				.map(mark -> new ChartPoint(scale.momentAt(mark.x()), scale.quantityAt(mark.y()), ChartScale.percentOf(mark.x()), ChartScale.percentOf(mark.y())))
				.toList();
	}

	public boolean joinsEachPointToTheNext(Storage storage) {
		List<Mark> points = lineOf(storage).points();
		List<Segment> segments = lineOf(storage).segments();
		return segments.size() == Math.max(0, points.size() - 1)
				&& IntStream.range(0, segments.size()).allMatch(at -> segments.get(at).equals(joining(points.get(at), points.get(at + 1))));
	}

	private Line lineOf(Storage storage) {
		return storage == Storage.STADTLAGER ? stadtlager : gildenlager;
	}

	private ChartScale scale() {
		return new ChartScale(LocalDateTime.parse(first, MINUTE), LocalDateTime.parse(last, MINUTE), top == null ? 0 : Integer.parseInt(top.replace(".", "")));
	}

	private static Segment joining(Mark from, Mark to) {
		return new Segment(from.x(), from.y(), to.x(), to.y());
	}
}
