package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.SearchContext;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;

import static java.nio.charset.StandardCharsets.UTF_8;

public final class MemberBrowser {
	static final Duration HANG_GUARD = Duration.ofSeconds(30);
	private static final String SETTLED = "const content = document.querySelector('[data-testid=page-content]');"
			+ " if (document.querySelector('main.login-page [data-testid=view-title]') !== null) { return true }"
			+ " return content !== null && content.children.length > 0 && document.querySelector('[data-testid=status-panel][data-variant=loading]') === null";
	private static final int SHOWN_TEXT_REPORTED = 200;
	private static final int RESOURCE_TIMING_ENTRIES_KEPT = 100000;
	private static final String REPORTS_DELIVERED = "(performance.setResourceTimingBufferSize(" + RESOURCE_TIMING_ENTRIES_KEPT
			+ "), performance.getEntriesByType('resource').filter((entry) => entry.name.endsWith('/api/v1/usage/events')).length)";
	private static final String DOCUMENT = "String(performance.timeOrigin)";
	private static final String A_REPORT_SINCE = "(" + DOCUMENT + " !== arguments[0] ? " + REPORTS_DELIVERED + " >= 1 : " + REPORTS_DELIVERED + " > arguments[1])";
	private static final String LOGIN_PAGE_SHOWN = "document.querySelector('main.login-page') !== null";
	private static final String ACCOUNT_SHOWN = LOGIN_PAGE_SHOWN + " || document.querySelector('[data-testid=logged-in-as]') !== null";
	private static final ObjectMapper JSON = new ObjectMapper();

	private final RunningService service;
	private final BrowserChoice choice;
	private final DashboardOpening opening;
	private final LoginForm loginForm;
	private final PasswordChange passwordChange;
	private final NoticeAnswering noticeAnswering;
	private final AccountResets accountResets;
	private final AccountRoles accountRoles;
	private final CollectionStart collectionStart;
	private final LoggingOut loggingOut;
	private final RequestsWithoutALogin requestsWithoutALogin;
	private final ShiftedClock shiftedClock;
	private final TimeZoneBrowser timeZoneBrowser;
	private final ComputedColours computedColours;
	private final ShownNotes shownNotes;
	private final ThresholdEntering thresholdEntering;
	private final ThresholdChoosing thresholdChoosing;
	private final CourseOpening courseOpening;
	private WebDriver driver;
	private String lastReachedUrl;
	private String host;

	public MemberBrowser(RunningService service, BrowserChoice choice, ServiceLog log) {
		this.service = service;
		this.choice = choice;
		this.host = choice.serviceHost();
		this.opening = new DashboardOpening(this);
		this.loginForm = new LoginForm(this, log);
		this.passwordChange = new PasswordChange(this);
		this.noticeAnswering = new NoticeAnswering(this);
		this.accountResets = new AccountResets(this);
		this.accountRoles = new AccountRoles(this);
		this.collectionStart = new CollectionStart(this);
		this.loggingOut = new LoggingOut(this);
		this.requestsWithoutALogin = new RequestsWithoutALogin(this);
		this.shiftedClock = new ShiftedClock(() -> driver);
		this.timeZoneBrowser = new TimeZoneBrowser(choice);
		this.computedColours = new ComputedColours(this);
		this.shownNotes = new ShownNotes(this);
		this.thresholdEntering = new ThresholdEntering(this);
		this.thresholdChoosing = new ThresholdChoosing(this);
		this.courseOpening = new CourseOpening(this);
	}

	public DashboardOpening opening() {
		return opening;
	}

	public LoginForm loginForm() {
		return loginForm;
	}

	public ShiftedClock clock() {
		return shiftedClock;
	}

	public TimeZoneBrowser timeZone() {
		return timeZoneBrowser;
	}

	public ComputedColours colours() {
		return computedColours;
	}

	public ShownNotes notes() {
		return shownNotes;
	}

	public void opensTheServiceOffTheLoopback() {
		host = choice.serviceHostOffTheLoopback();
	}

	public void openHref(String href) {
		driver().get(addressOf(href));
		awaitSettled();
		awaitTheLoadedPageReported();
		shiftedClock.assertIsShown();
		rememberTheReachedUrl();
	}

	boolean hasALogin() {
		return driver().getCurrentUrl().startsWith("http") && driver().manage().getCookieNamed("epc_session") != null;
	}

	public void reload() {
		driver().navigate().refresh();
		awaitSettled();
		awaitTheLoadedPageReported();
		rememberTheReachedUrl();
	}

	public void follow(String linkText) {
		followWithin(browser -> browser, linkText);
	}

	public void followInTheFrame(String linkText) {
		followWithin(MemberBrowser::theFrameOf, linkText);
	}

	private void followWithin(Function<WebDriver, SearchContext> searched, String linkText) {
		String before = driver().getCurrentUrl();
		ReportsSeen reportsBefore = reportsSeen();
		awaitTheAccountShown();
		searched.apply(driver()).findElement(By.linkText(linkText)).click();
		awaitTheMoveFrom(before, reportsBefore);
	}

	private static SearchContext theFrameOf(WebDriver browser) {
		List<WebElement> frames = browser.findElements(By.cssSelector("nav[aria-label=Hauptnavigation]"));
		if (frames.isEmpty()) {
			throw new AssertionError("The page at " + browser.getCurrentUrl() + " has no frame to follow a link in");
		}
		return frames.get(0);
	}

	public void followTheLinkIn(String listHeading, String entryText) {
		String before = driver().getCurrentUrl();
		ReportsSeen reportsBefore = reportsSeen();
		WebElement list = driver()
				.findElements(By.cssSelector("p[data-testid]"))
				.stream()
				.filter(paragraph -> paragraph.getText().strip().startsWith(listHeading + ": "))
				.findFirst()
				.orElseThrow(() -> new AssertionError("The page shows no list headed " + listHeading));
		WebElement entry = list
				.findElements(By.cssSelector("[data-testid=finding]"))
				.stream()
				.filter(candidate -> candidate.getText().strip().equals(entryText))
				.findFirst()
				.orElseThrow(() -> new AssertionError("The list " + listHeading + " has no entry " + entryText));
		entry.findElement(By.tagName("a")).click();
		awaitTheMoveFrom(before, reportsBefore);
	}

	public void followALinkFromAnotherSite(String href) {
		String page = "<a id=\"across\" href=\"" + addressOf(href) + "\">to the dashboard</a>";
		String anotherSite = "data:text/html;charset=utf-8," + URLEncoder.encode(page, UTF_8).replace("+", "%20");
		driver().get(anotherSite);
		String before = driver().getCurrentUrl();
		ReportsSeen reportsBefore = reportsSeen();
		driver().findElement(By.id("across")).click();
		awaitTheMoveFrom(before, reportsBefore);
	}

	public String lastReachedUrl() {
		return lastReachedUrl;
	}

	public void openExactly(String href) {
		driver().get(href);
		awaitSettled();
		awaitTheLoadedPageReported();
		shiftedClock.assertIsShown();
		rememberTheReachedUrl();
	}

	public void choose(String optionLabel) {
		driver().findElement(By.xpath("//label[normalize-space(.)='" + optionLabel + "']/input")).click();
	}

	public void clickTheColumnHeader(RosterName roster, String header) {
		clickTheColumnHeaderWithin("//*[@data-testid='" + (roster == RosterName.ACTIVE ? "active-roster" : "dormant-roster") + "']", header);
	}

	public void clickTheLedgerColumnHeader(String header) {
		String before = driver().getCurrentUrl();
		ReportsSeen reportsBefore = reportsSeen();
		clickTheColumnHeaderWithin("//table[contains(concat(' ', normalize-space(@class), ' '), ' data-table ')]", header);
		awaitTheMoveFrom(before, reportsBefore);
	}

	private void clickTheColumnHeaderWithin(String scopeXPath, String header) {
		driver().findElement(By.xpath(scopeXPath + "//button[.//span[@data-testid='column-label'][normalize-space(text())='" + header + "']]")).click();
	}

	public ReportsSeen reportsSeen() {
		List<?> seen = (List<?>) execute("return [" + DOCUMENT + ", " + REPORTS_DELIVERED + "]");
		return new ReportsSeen((String) seen.get(0), ((Number) seen.get(1)).intValue());
	}

	public void awaitAReportSince(ReportsSeen before) {
		awaitTheReport(LOGIN_PAGE_SHOWN + " || " + A_REPORT_SINCE, before.document(), before.reports());
	}

	public void awaitUntil(String condition, Object... arguments) {
		new WebDriverWait(driver(), HANG_GUARD).until(browser -> Boolean.TRUE.equals(javascript(browser).executeScript("return " + condition, arguments)));
	}

	public <T> T read(String scriptResource, Class<T> type) {
		String json = (String) executeResource(scriptResource);
		try {
			return JSON.readValue(json, type);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public Overview overview() {
		return read("read-overview.js", Overview.class);
	}

	public MemberLedger ledger() {
		return read("read-ledger.js", MemberLedger.class);
	}

	public StockPage stockPage() {
		return read("read-stock-page.js", StockPage.class);
	}

	public List<OpenedCourse> openedCourses() {
		return List.of(read("read-stock-course.js", OpenedCourse[].class));
	}

	public CourseChartReading courseChart() {
		return read("read-course-chart.js", CourseChartReading.class);
	}

	public CourseChartLabels courseChartLabels() {
		return read("read-course-chart-labels.js", CourseChartLabels.class);
	}

	public CourseOpening courseOpening() {
		return courseOpening;
	}

	public String pageText() {
		return driver().findElement(By.tagName("body")).getText();
	}

	public ThresholdsPage thresholdsPage() {
		return read("read-thresholds-page.js", ThresholdsPage.class);
	}

	public ThresholdEntering thresholdEntering() {
		return thresholdEntering;
	}

	public ThresholdChoosing thresholdChoosing() {
		return thresholdChoosing;
	}

	public Navigation navigation() {
		awaitTheAccountShown();
		return read("read-navigation.js", Navigation.class);
	}

	public Frame frame() {
		awaitTheAccountShown();
		return read("read-frame.js", Frame.class);
	}

	public Notice notice() {
		awaitTheAccountShown();
		return read("read-notice.js", Notice.class);
	}

	public void awaitTheAccountShown() {
		try {
			awaitUntil(ACCOUNT_SHOWN);
		} catch (TimeoutException theHangGuard) {
			throw new AssertionError("Neither the login page nor the account was shown; the page at " + driver().getCurrentUrl() + " showed: " + shownText());
		}
	}

	private String shownText() {
		String text = driver().findElement(By.tagName("body")).getText();
		return text.length() > SHOWN_TEXT_REPORTED ? text.substring(0, SHOWN_TEXT_REPORTED) : text;
	}

	public NoticeAnswering noticeAnswering() {
		return noticeAnswering;
	}

	public PasswordChange passwordChange() {
		return passwordChange;
	}

	public AccountResets accountResets() {
		return accountResets;
	}

	public AccountRoles accountRoles() {
		return accountRoles;
	}

	public CollectionStart collectionStart() {
		return collectionStart;
	}

	public boolean adminPageIsOpen() {
		return accountResets.isOpen();
	}

	public LoggingOut loggingOut() {
		return loggingOut;
	}

	public RequestsWithoutALogin requestsWithoutALogin() {
		return requestsWithoutALogin;
	}

	void clickInTheAccountArea(String buttonLabel) {
		awaitTheAccountShown();
		driver().findElement(By.xpath("//*[@data-testid='account-area']//button[normalize-space(.)='" + buttonLabel + "']")).click();
	}

	void fillIn(String label, String text) {
		WebElement field = driver().findElement(By.xpath("//label[normalize-space(.)='" + label + "']/input"));
		field.clear();
		if (!text.isEmpty()) {
			field.sendKeys(text);
		}
	}

	public void leave() {
		if (driver == null) {
			return;
		}
		try {
			shiftedClock.forget();
			forgetTheLogin();
			driver.get("about:blank");
		} catch (RuntimeException | Error cleanupFailure) {
			giveTheDriverBackKeeping(cleanupFailure);
			throw cleanupFailure;
		}
		giveTheDriverBack(true);
	}

	private void forgetTheLogin() {
		if (driver.getCurrentUrl().startsWith("about:")) {
			return;
		}
		if (!driver.getCurrentUrl().startsWith(addressOf("/"))) {
			driver.get(addressOf("/health"));
		}
		driver.manage().deleteAllCookies();
	}

	private void giveTheDriverBackKeeping(Throwable cleanupFailure) {
		try {
			giveTheDriverBack(false);
		} catch (RuntimeException quitFailure) {
			cleanupFailure.addSuppressed(quitFailure);
		}
	}

	private void giveTheDriverBack(boolean cleaned) {
		WebDriver leaving = driver;
		driver = null;
		if (timeZoneBrowser.quitIfStartedHere(leaving)) {
			return;
		}
		if (cleaned) {
			Browsers.release(leaving);
		} else {
			Browsers.discard(leaving);
		}
	}

	WebDriver driver() {
		if (driver == null) {
			if (timeZoneBrowser.isRequested()) {
				driver = timeZoneBrowser.start();
				timeZoneBrowser.assertIsAppliedTo(driver);
			} else {
				driver = Browsers.acquire(choice);
			}
			shiftedClock.shiftIfRead();
		}
		return driver;
	}

	private void awaitTheMoveFrom(String before, ReportsSeen reportsBefore) {
		new WebDriverWait(driver(), HANG_GUARD).until(browser -> !before.equals(browser.getCurrentUrl()));
		awaitSettled();
		awaitAReportSince(reportsBefore);
		rememberTheReachedUrl();
	}

	void rememberTheReachedUrl() {
		lastReachedUrl = driver().getCurrentUrl();
	}

	void awaitTheLoadedPageReported() {
		awaitTheReport(LOGIN_PAGE_SHOWN + " || " + REPORTS_DELIVERED + " >= 1");
	}

	private void awaitTheReport(String condition, Object... arguments) {
		try {
			awaitUntil(condition, arguments);
		} catch (TimeoutException noReportCame) {}
	}

	void awaitSettled() {
		new WebDriverWait(driver(), HANG_GUARD).until(browser -> Boolean.TRUE.equals(javascript(browser).executeScript(SETTLED)));
	}

	Object execute(String script, Object... arguments) {
		return javascript(driver()).executeScript(script, arguments);
	}

	void executeAsynchronously(String script, Object... arguments) {
		javascript(driver()).executeAsyncScript(script, arguments);
	}

	Object executeResource(String resource, Object... arguments) {
		return execute(scriptFrom(resource), arguments);
	}

	String addressOf(String href) {
		return "http://" + host + ":" + service.port() + href;
	}

	private static JavascriptExecutor javascript(WebDriver browser) {
		return (JavascriptExecutor) browser;
	}

	private static String scriptFrom(String resource) {
		try (InputStream script = MemberBrowser.class.getResourceAsStream("/acceptance/" + resource)) {
			if (script == null) {
				throw new IllegalStateException("No browser script " + resource);
			}
			return new String(script.readAllBytes(), UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
