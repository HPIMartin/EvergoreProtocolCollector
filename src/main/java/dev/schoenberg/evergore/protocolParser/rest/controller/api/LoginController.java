package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.util.Objects;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Consumes;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;

import dev.schoenberg.evergore.protocolParser.application.ChooseNewPassword;
import dev.schoenberg.evergore.protocolParser.application.LogIn;
import dev.schoenberg.evergore.protocolParser.application.LogInOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordRefusal;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.LoginRequest;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.LoginStep;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.NewPasswordRequest;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.Refusal;
import dev.schoenberg.evergore.protocolParser.rest.filter.ClientScheme;

import static io.micronaut.http.MediaType.APPLICATION_JSON;

@Controller(LoginController.PATH)
public class LoginController {
	public static final String PATH = "/api/v1/login";
	public static final String NEW_PASSWORD_PATH = "/new-password";

	private final LogIn logIn;
	private final ChooseNewPassword chooseNewPassword;
	private final ClientScheme clientScheme;

	public LoginController(LogIn logIn, ChooseNewPassword chooseNewPassword, ClientScheme clientScheme) {
		this.logIn = logIn;
		this.chooseNewPassword = chooseNewPassword;
		this.clientScheme = clientScheme;
	}

	@Post
	@Consumes(APPLICATION_JSON)
	@Produces(APPLICATION_JSON)
	public HttpResponse<?> logIn(HttpRequest<?> request, @Body LoginRequest body) {
		LogInOutcome outcome = logIn.with(textOf(body.name()), textOf(body.password()));

		return outcome.accept(new Answer(ReturnTarget.of(body.next()), clientScheme.isHttps(request)));
	}

	@Post(NEW_PASSWORD_PATH)
	@Consumes(APPLICATION_JSON)
	@Produces(APPLICATION_JSON)
	public HttpResponse<?> chooseNewPassword(HttpRequest<?> request, @Body NewPasswordRequest body) {
		LogInOutcome outcome = chooseNewPassword.with(textOf(body.name()), textOf(body.issuedPassword()), textOf(body.newPassword()));

		return outcome.accept(new Answer(ReturnTarget.of(body.next()), clientScheme.isHttps(request)));
	}

	private static String textOf(String field) {
		return Objects.requireNonNullElse(field, "");
	}

	private static final class Answer implements LogInOutcome.Visitor<HttpResponse<?>> {
		private final String next;
		private final boolean secure;

		Answer(String next, boolean secure) {
			this.next = next;
			this.secure = secure;
		}

		@Override
		public HttpResponse<?> onLoggedIn(String loginValue) {
			return HttpResponse.ok(LoginStep.loggedInTo(next)).header(SessionCookie.HEADER, SessionCookie.holding(loginValue, secure));
		}

		@Override
		public HttpResponse<?> onChooseNewPassword() {
			return HttpResponse.ok(LoginStep.CHOOSE_NEW_PASSWORD);
		}

		@Override
		public HttpResponse<?> onRefused() {
			return HttpResponse.status(HttpStatus.UNAUTHORIZED).body(Refusal.WRONG_NAME_OR_PASSWORD);
		}

		@Override
		public HttpResponse<?> onResting() {
			return HttpResponse.status(HttpStatus.FORBIDDEN).body(Refusal.RESTING);
		}

		@Override
		public HttpResponse<?> onNewPasswordRefused(PasswordRefusal refusal) {
			return HttpResponse.badRequest(Refusal.of(refusal));
		}
	}
}
