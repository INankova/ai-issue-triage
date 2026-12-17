package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The OpenAPI description and Swagger UI (ROADMAP P8.9): they describe the JSON API and the webhook, and leave out the
 * HTML pages, whose forms aren't an API.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ApiDocsTests {

    private final MockMvcTester mvc;

    ApiDocsTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void describesTheApiAndTheWebhookOnly() {
        MvcTestResult spec = mvc.get().uri("/v3/api-docs").exchange();

        assertThat(spec).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        assertThat(spec).bodyJson().extractingPath("$.info.title").isEqualTo("AI Issue Triage API");
        // Exactly these: no page such as /issues or /dashboard, and no actuator endpoint.
        assertThat(spec)
                .bodyJson()
                .extractingPath("$.paths")
                .asMap()
                .containsOnlyKeys("/api/issues", "/api/issues/{number}", "/api/eval-runs", "/webhooks/github");
    }

    @Test
    void describesJsonAnswersFromTheServerThePageCameFrom() {
        MvcTestResult spec = mvc.get().uri("/v3/api-docs").exchange();

        // Relative, so "Try it out" calls the address the page came from: on the demo that is https, while the app
        // behind the host's proxy sees http.
        assertThat(spec).bodyJson().extractingPath("$.servers[0].url").isEqualTo("/");
        assertThat(spec)
                .bodyJson()
                .hasPath("$.paths['/api/issues'].get.responses['200'].content['application/json']")
                .hasPath("$.paths['/api/issues/{number}'].get.responses['200'].content['application/json']")
                .hasPath("$.paths['/api/eval-runs'].get.responses['200'].content['application/json']");
    }

    @Test
    void servesSwaggerUi() {
        assertThat(mvc.get().uri("/swagger-ui/index.html").exchange())
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.TEXT_HTML);
        // The short address the README gives leads there.
        assertThat(mvc.get().uri("/swagger-ui.html").exchange()).hasStatus3xxRedirection();
    }
}
