package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.util.Optional;
import java.util.regex.Pattern;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.exceptions.HttpStatusException;

import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.exceptions.NoElementFound;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockCourseWire;

import static io.micronaut.http.HttpStatus.BAD_REQUEST;
import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(StockCourseController.PATH)
public class StockCourseController {
	public static final String PATH = StockController.PATH + "/course";
	private static final Pattern WHOLE_NUMBER = Pattern.compile("-?[0-9]+");

	private final StockReadings readings;

	public StockCourseController(StockReadings readings) {
		this.readings = readings;
	}

	@Get
	@Produces(APPLICATION_JSON)
	public StockCourseWire course(@QueryValue("item") Optional<String> item, @QueryValue("quality") Optional<String> quality, @QueryValue("variant") Optional<String> variant) {
		String name = item.filter(text -> !text.isEmpty()).orElseThrow(StockCourseController::cannotBeRead);
		StockItem asked = new StockItem(name, quality.map(StockCourseController::wholeNumber), variant);
		return readings.courseOf(asked).map(StockCourseWire::of).orElseThrow(() -> new NoElementFound("the course asked for"));
	}

	private static int wholeNumber(String text) {
		if (!WHOLE_NUMBER.matcher(text).matches()) {
			throw cannotBeRead();
		}
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			throw cannotBeRead();
		}
	}

	private static HttpStatusException cannotBeRead() {
		return new HttpStatusException(BAD_REQUEST, "The course cannot be asked for");
	}
}
