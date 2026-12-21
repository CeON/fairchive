package edu.harvard.iq.dataverse.globalid;

import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.DoiDataCiteRestApiUrl;
import static org.slf4j.LoggerFactory.getLogger;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import javax.annotation.PostConstruct;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;

import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.NameValuePair;
import org.apache.http.NoHttpResponseException;
import org.apache.http.StatusLine;
import org.apache.http.client.ClientProtocolException;
import org.apache.http.client.HttpResponseException;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import edu.harvard.iq.dataverse.settings.SettingsServiceBean;

/**
 * Http client for communicating with datacite via rest api
 * 
 * @author madryk
 * @see https://support.datacite.org/docs/api
 */
@ApplicationScoped
public class DataCiteRestApiClient {
	private static final Logger logger = getLogger(DataCiteRestApiClient.class);

	/** Cursor of the first page of a search. */
	public static final String FIRST_CURSOR = "1";

	/** The largest page DataCite returns. */
	public static final int MAX_PAGE_SIZE = 1000;

	static final String PAGE_CURSOR_PARAM = "page[cursor]";
	static final String PAGE_SIZE_PARAM = "page[size]";

	private static final int TOO_MANY_REQUESTS = 429;

	/**
	 * Waits before the retries of a request that failed transiently: three
	 * retries, the last one past DataCite's five-minute rate-limit window.
	 */
	private static final long[] RETRY_DELAYS_MILLIS = {10_000L, 60_000L, 240_000L};

	private static final long[] NO_RETRIES = {};

	/**
	 * How often a wait before a retry checks whether the caller asked to
	 * stop.
	 */
	private static final long STOP_CHECK_INTERVAL_MILLIS = 1_000L;

	private static final int CONNECT_TIMEOUT_MILLIS = 30_000;

	/**
	 * A search page of 1000 full records takes DataCite about ten seconds.
	 */
	private static final int SOCKET_TIMEOUT_MILLIS = 120_000;

	private SettingsServiceBean settings;
	private final ObjectMapper mapper = new ObjectMapper();
	private final ObjectMapper pageMapper = new ObjectMapper();
	private long[] retryDelaysMillis = RETRY_DELAYS_MILLIS;

	// -------------------- CONSTRUCTORS --------------------

	DataCiteRestApiClient() {
		// JEE requirement
	}

	@Inject
	public DataCiteRestApiClient(final SettingsServiceBean settings) {
		
		this.settings = settings;
	}

	// -------------------- LOGIC --------------------

	@PostConstruct
	public void postConstruct() {
		
		this.mapper.configure(DeserializationFeature.UNWRAP_ROOT_VALUE, true);
		this.mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
		this.pageMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
	}

	/**
	 * Makes an GET request to DataCite api which obtains information about provided
	 * doi. A failed request is not retried: the caller gives up on the DOI at
	 * once, even when DataCite is down or rate-limits it.
	 * 
	 * @param doiAuthority  - authority part of the doi
	 * @param doiIdentifier - identifier part of the doi
	 * @return response from DataCite parsed into an object
	 * @throws IOException in case of in communication with DataCite &ndash; an
	 *         {@link HttpResponseException} with status 404 when DataCite
	 *         has no findable record of the DOI
	 * @see #findDoiWithRetries(String, String, BooleanSupplier)
	 * @see https://support.datacite.org/docs/api-get-doi - documentation of invoked
	 *      api endpoint
	 * @see https://api.test.datacite.org/dois/10.5438/0012 - example response
	 */
	public DataCiteFindDoiResponse findDoi(final String doiAuthority, 
			final String doiIdentifier) throws IOException {

		// with no retries nothing waits, so the stop condition is never read
		return findDoi(doiAuthority, doiIdentifier, NO_RETRIES, () -> false);
	}

	/**
	 * Like {@link #findDoi(String, String)}, but retries a rate limit, server
	 * error or timeout after each of the {@link #RETRY_DELAYS_MILLIS delays}
	 * &ndash; minutes in all, so only for a caller that would rather wait
	 * than lose the DOI, such as a harvest. Gives up waiting for a retry,
	 * and retries no more, once the given condition is true.
	 *
	 * @param stopped tells whether the caller no longer wants the result;
	 *        asked again during each wait, so it may change meanwhile
	 * @throws IOException as {@link #findDoi(String, String)}, once the
	 *         retries are used up or the failure is not transient &ndash;
	 *         an {@link InterruptedIOException} when it gave up because of
	 *         the condition
	 */
	public DataCiteFindDoiResponse findDoiWithRetries(final String doiAuthority,
			final String doiIdentifier, final BooleanSupplier stopped) throws IOException {

		return findDoi(doiAuthority, doiIdentifier, this.retryDelaysMillis, stopped);
	}

	/**
	 * Makes a GET request to the DataCite search for DOIs and returns one page
	 * of the records it matches. Pages are read with cursors: the first page
	 * with {@link #FIRST_CURSOR}, every next one with the cursor
	 * {@link #nextCursor(DataCiteDoisPage)} reads from the previous page.
	 * Facets are not requested. A rate limit, server error or timeout is
	 * retried after each of the {@link #RETRY_DELAYS_MILLIS delays}, unless
	 * the given condition is true by then.
	 *
	 * @param queryParams search parameters sent as they are, e.g.
	 *        {@code affiliation-country=PL} or
	 *        {@code query=creators.affiliation.name:"AGH University of Krakow"};
	 *        must not contain the paging parameters
	 * @param cursor  cursor of the page to read
	 * @param pageSize number of records per page, at most
	 *        {@link #MAX_PAGE_SIZE}
	 * @param stopped tells whether the caller no longer wants the page;
	 *        asked again during each wait, so it may change meanwhile
	 * @return the page; its list of records is empty past the last match
	 * @throws IOException in case of a communication error, or when DataCite
	 *         answers with a status other than 200, after retrying a rate
	 *         limit, server error or timeout &ndash; the exception then
	 *         carries DataCite's error message (for example a query syntax
	 *         error); an {@link InterruptedIOException} when it gave up
	 *         because of the condition
	 * @see <a href="https://support.datacite.org/reference/get_dois">GET
	 *      /dois</a>
	 */
	public DataCiteDoisPage searchDois(final Map<String, String> queryParams,
			final String cursor, final int pageSize, final BooleanSupplier stopped) throws IOException {

		final URI uri = createSearchUri(queryParams, cursor, pageSize);

		return getWithRetries(uri, this::handleSearchResponse, this.retryDelaysMillis, stopped);
	}

	/**
	 * Reads the cursor of the next page from the {@code links.next} URL of a
	 * search page.
	 *
	 * @return the cursor, or empty on the last page
	 */
	public static Optional<String> nextCursor(final DataCiteDoisPage page) {

		return Optional.ofNullable(page.getLinks().getNext())
				.flatMap(next -> URLEncodedUtils.parse(URI.create(next), UTF_8).stream()
						.filter(param -> PAGE_CURSOR_PARAM.equals(param.getName()))
						.map(NameValuePair::getValue)
						.findFirst());
	}

	// -------------------- PRIVATE --------------------

	private DataCiteFindDoiResponse findDoi(final String doiAuthority, final String doiIdentifier,
			final long[] retryDelaysMillis, final BooleanSupplier stopped) throws IOException {

		final URI uri = createUri(doiAuthority, doiIdentifier);

		try {
			return getWithRetries(uri, (requestUri, response) -> handleResponse(response), retryDelaysMillis,
					stopped);
		} catch (final HttpResponseException e) {
			logger.warn("Non 200 response code on find doi - url: {}, statusCode: {}, reason: {}", uri.toString(),
					e.getStatusCode(), e.getReasonPhrase());
			throw e;
		}
	}

	/**
	 * Sends a GET request and reads its response, retrying a transient
	 * failure &ndash; status 429 (DataCite's rate limit) or 5xx, or a
	 * communication error such as a timeout &ndash; after each of the given
	 * delays in turn; with none, it is not retried. Any other failure, and
	 * the last transient one, is thrown. Once the stop condition is true,
	 * it waits and retries no more.
	 */
	private static <T> T getWithRetries(final URI uri, final ResponseReader<T> reader,
			final long[] retryDelaysMillis, final BooleanSupplier stopped) throws IOException {

		int attempt = 0;
		while (true) {
			try (final CloseableHttpClient client = createClient();
					final CloseableHttpResponse response = client.execute(new HttpGet(uri))) {
				return reader.read(uri, response);
			} catch (final IOException e) {
				if (attempt >= retryDelaysMillis.length || !isTransient(e)) {
					throw e;
				}
				throwIfStopped(stopped);
				logger.warn("DataCite request failed, retrying in {} ms - url: {}, error: {}",
						retryDelaysMillis[attempt], uri, e.getMessage());
				waitToRetry(retryDelaysMillis[attempt++], stopped);
			}
		}
	}

	/**
	 * Waits the given time, checking the stop condition every
	 * {@link #STOP_CHECK_INTERVAL_MILLIS} and once more at the end; the
	 * caller checks it before the wait.
	 *
	 * @throws InterruptedIOException as soon as the condition is true
	 */
	private static void waitToRetry(final long millis, final BooleanSupplier stopped) throws InterruptedIOException {

		final long end = System.currentTimeMillis() + millis;
		for (long left = millis; left > 0; left = end - System.currentTimeMillis()) {
			sleep(Math.min(left, STOP_CHECK_INTERVAL_MILLIS));
			throwIfStopped(stopped);
		}
	}

	private static void throwIfStopped(final BooleanSupplier stopped) throws InterruptedIOException {

		if (stopped.getAsBoolean()) {
			throw new InterruptedIOException("Stopped while waiting to retry a DataCite request");
		}
	}

	private static boolean isTransient(final IOException e) {

		if (e instanceof HttpResponseException) {
			final int status = ((HttpResponseException) e).getStatusCode();
			return status == TOO_MANY_REQUESTS || status >= 500;
		}
		// timeouts (InterruptedIOException), refused or reset connections
		return e instanceof InterruptedIOException || e instanceof SocketException
				|| e instanceof NoHttpResponseException;
	}

	private static void sleep(final long millis) throws InterruptedIOException {

		try {
			Thread.sleep(millis);
		} catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new InterruptedIOException("Interrupted while waiting to retry a DataCite request");
		}
	}

	private static CloseableHttpClient createClient() {

		return HttpClients.custom()
				.setDefaultRequestConfig(RequestConfig.custom()
						.setConnectTimeout(CONNECT_TIMEOUT_MILLIS)
						.setSocketTimeout(SOCKET_TIMEOUT_MILLIS)
						.build())
				.build();
	}

	private URI createSearchUri(final Map<String, String> queryParams,
			final String cursor, final int pageSize) {

		try {
			final URIBuilder builder = new URIBuilder(
					this.settings.getValueForKey(DoiDataCiteRestApiUrl) + "/dois");
			queryParams.forEach(builder::addParameter);
			return builder.addParameter(PAGE_SIZE_PARAM, String.valueOf(pageSize))
					.addParameter(PAGE_CURSOR_PARAM, cursor)
					.addParameter("disable-facets", "true")
					.build();
		} catch (final URISyntaxException e) {
			throw new IllegalStateException("Invalid DataCite REST API URL", e);
		}
	}

	private DataCiteDoisPage handleSearchResponse(final URI uri, final HttpResponse response)
			throws IOException {

		final StatusLine status = response.getStatusLine();
		final HttpEntity entity = response.getEntity();

		if (status.getStatusCode() != 200) {
			final String body = entity == null ? "" : EntityUtils.toString(entity, UTF_8);
			logger.warn("Non 200 response code on search dois - url: {}, statusCode: {}, body: {}",
					uri, status.getStatusCode(), body);
			throw new HttpResponseException(status.getStatusCode(),
					status.getReasonPhrase() + " " + body);
		}
		if (entity == null) {
			throw new ClientProtocolException("Response contains no content");
		}

		try (final InputStream in = entity.getContent()) {
			return this.pageMapper.readValue(in, DataCiteDoisPage.class);
		}
	}

	private URI createUri(final String doiAuthority, final String doiIdentifier) {

		return URI.create(this.settings.getValueForKey(DoiDataCiteRestApiUrl) + 
				"/dois/" + doiAuthority + '/' + doiIdentifier);
	}

	private DataCiteFindDoiResponse handleResponse(final HttpResponse response) 
			throws IOException {

		final StatusLine status = response.getStatusLine();

		if (status.getStatusCode() != 200) {
			throw new HttpResponseException(status.getStatusCode(), status.getReasonPhrase());
		}

		final HttpEntity entity = response.getEntity();
		if (entity == null) {
			throw new ClientProtocolException("Response contains no content");
		}

		try (final InputStream in = entity.getContent()) {
			return this.mapper.readValue(in, DataCiteFindDoiResponse.class);
		}
	}

	// -------------------- SETTERS --------------------

	/**
	 * Replaces the {@link #RETRY_DELAYS_MILLIS delays before retries}; for
	 * tests, which cannot wait minutes.
	 */
	void setRetryDelaysMillis(final long... retryDelaysMillis) {
		this.retryDelaysMillis = retryDelaysMillis;
	}

	// -------------------- INNER CLASSES --------------------

	@FunctionalInterface
	private interface ResponseReader<T> {
		T read(URI uri, HttpResponse response) throws IOException;
	}
}
