package by.bsuir.blog.migrate;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Fetches an OAuth 2.0 access token of the service account the code runs as, from Google Cloud's
 * metadata server, for IAM database authentication (doc/cloud-plan.md, decision C9): the token is
 * the password of the database user of type {@code CLOUD_IAM_SERVICE_ACCOUNT}, and lives about an
 * hour, longer than a run.
 * <p>
 * A GET of {@link #GOOGLE} with the header {@code Metadata-Flavor: Google}, which the server
 * requires (it refuses requests without it, so a page tricked into fetching the address gets
 * nothing), with short timeouts, no proxy and no redirects; the answer is JSON whose member
 * {@code access_token} is read by {@link JsonStrings}. A failure to connect or an answer 5xx is
 * tried again, up to {@code attempts} times. The token is never logged or put in a message.
 */
public final class MetadataServerToken {

    /** The token of the default service account, on Cloud Run's (and Compute Engine's) metadata server */
    public static final URI GOOGLE = URI.create(
            "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token");

    private static final Logger LOGGER = LogManager.getLogger(MetadataServerToken.class);

    private final URI uri;
    private final HttpClient client;
    private final Duration timeout;
    private final int attempts;
    private final Duration pause;

    /**
     * @param uri      the token's address: {@link #GOOGLE}, or a test server's
     * @param timeout  for connecting and for the whole answer
     * @param attempts how many times to ask, at least 1
     * @param pause    between attempts
     */
    public MetadataServerToken(URI uri, Duration timeout, int attempts, Duration pause) {
        this.uri = uri;
        this.timeout = timeout;
        this.attempts = Math.max(1, attempts);
        this.pause = pause;
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** The token at {@code uri} ({@link #GOOGLE} in the cloud): 3 seconds, 3 attempts a second apart */
    public static MetadataServerToken google(URI uri) {
        return new MetadataServerToken(uri, Duration.ofSeconds(3), 3, Duration.ofSeconds(1));
    }

    /**
     * @throws MigrationException when no token came: the server could not be reached, refused, or
     *                            answered something else than a token
     */
    public String fetch() throws MigrationException {
        HttpRequest request = HttpRequest.newBuilder(this.uri)
                .header("Metadata-Flavor", "Google")
                .timeout(this.timeout)
                .GET()
                .build();
        String problem = null;
        for (int attempt = 1; attempt <= this.attempts; attempt++) {
            if (attempt > 1) {
                LOGGER.warn("No token from the metadata server ({}); asking again", problem);
                pause();
            }
            HttpResponse<String> response;
            try {
                response = this.client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } catch (IOException e) {
                problem = "cannot reach " + this.uri + ": " + e;
                continue;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new MigrationException("interrupted while asking " + this.uri + " for a token", e);
            }
            if (response.statusCode() >= 500) {
                problem = this.uri + " answered " + response.statusCode();
                continue;
            }
            if (response.statusCode() != 200) {
                throw new MigrationException(this.uri + " answered " + response.statusCode()
                        + " instead of a token: does the runner run as a service account?");
            }
            return token(response.body());
        }
        throw new MigrationException("no token from the metadata server: " + problem);
    }

    private String token(String body) throws MigrationException {
        Optional<String> token;
        try {
            token = JsonStrings.member(body, "access_token");
        } catch (IllegalArgumentException e) {
            throw new MigrationException(this.uri + " answered something else than JSON: " + e.getMessage());
        }
        if (token.isEmpty() || token.get().isEmpty()) {
            throw new MigrationException(this.uri + " answered without an access_token");
        }
        return token.get();
    }

    private void pause() throws MigrationException {
        try {
            Thread.sleep(this.pause.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MigrationException("interrupted while waiting for the metadata server", e);
        }
    }

}
