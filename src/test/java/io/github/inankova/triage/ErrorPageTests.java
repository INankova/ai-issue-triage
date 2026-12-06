package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * An error such as a 404 gets a page in the app's own style instead of Spring Boot's "Whitelabel" page (P8.7). It
 * needs a real server: MockMvc doesn't forward an error to {@code /error}, where Spring Boot renders error.html.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ErrorPageTests {

    @Test
    void aMissingIssueGetsTheAppsOwnErrorPage(@LocalServerPort int port) throws Exception {
        // The test database is empty, so no issue has a classification.
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/issues/999999"))
                .header("Accept", "text/html")
                .build();

        HttpResponse<String> response;
        try (HttpClient client = HttpClient.newHttpClient()) {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        }

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body())
                .contains("Page not found")
                .contains("href=\"/issues\"")
                .doesNotContain("Whitelabel")
                .doesNotContain("No classification of #999999"); // the exception's message stays out of the page
    }
}
