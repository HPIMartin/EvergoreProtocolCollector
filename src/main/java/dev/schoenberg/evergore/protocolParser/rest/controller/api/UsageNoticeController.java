package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;

import dev.schoenberg.evergore.protocolParser.application.UsageNotice;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.exceptions.AccessNotAllowed;
import dev.schoenberg.evergore.protocolParser.rest.filter.LoginAttribute;

@Controller(UsageNoticeController.PATH)
public class UsageNoticeController {
	public static final String PATH = "/api/v1/usage/notice";

	private final UsageNotice notice;

	public UsageNoticeController(UsageNotice notice) {
		this.notice = notice;
	}

	@Post
	public HttpResponse<?> answer(HttpRequest<?> request) {
		Login login = request.getAttribute(LoginAttribute.NAME, Login.class).orElseThrow(AccessNotAllowed::new);

		return notice.answer(login) ? HttpResponse.noContent() : HttpResponse.status(HttpStatus.FORBIDDEN);
	}
}
