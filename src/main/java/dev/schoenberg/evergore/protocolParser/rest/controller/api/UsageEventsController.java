package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Consumes;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;

import dev.schoenberg.evergore.protocolParser.application.UsageReports;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.exceptions.AccessNotAllowed;
import dev.schoenberg.evergore.protocolParser.rest.filter.LoginAttribute;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(UsageEventsController.PATH)
public class UsageEventsController {
	public static final String PATH = "/api/v1/usage/events";

	private final UsageReports reports;

	public UsageEventsController(UsageReports reports) {
		this.reports = reports;
	}

	@Post
	@Consumes(APPLICATION_JSON)
	public HttpResponse<?> report(HttpRequest<?> request, @Nullable @Body Map<String, Object> body) {
		Login login = request.getAttribute(LoginAttribute.NAME, Login.class).orElseThrow(AccessNotAllowed::new);
		boolean taken = textsOf(body).map(sent -> reports.take(login, sent)).orElse(false);

		return taken ? HttpResponse.noContent() : HttpResponse.badRequest();
	}

	private static Optional<Map<String, String>> textsOf(Map<String, Object> body) {
		if (body == null) {
			return Optional.empty();
		}
		Map<String, String> texts = new HashMap<>();
		for (Map.Entry<String, Object> field : body.entrySet()) {
			if (!(field.getValue() instanceof String text)) {
				return Optional.empty();
			}
			texts.put(field.getKey(), text);
		}
		return Optional.of(texts);
	}
}
