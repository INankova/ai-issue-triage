package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyDrafter;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.replies.ReplyReviewException;
import io.github.inankova.triage.replies.ReplyReviewException.Reason;
import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.replies.ReplySource;
import io.github.inankova.triage.replies.StoredReply;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Drafting, approving and rejecting a suggested reply from the issue page (ROADMAP P7.3). htmx gets back only the
 * reply panel; a plain form post is redirected back to the issue page. Nothing is ever posted to GitHub.
 */
@WebMvcTest(ReplyController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
@WithMockUser(roles = "REVIEWER") // signed in, so these tests are about the actions; SecurityTests covers who may act
class ReplyControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant DRAFTED = Instant.parse("2026-12-05T12:00:00Z");

    private static final Instant DECIDED = Instant.parse("2026-12-05T12:30:00Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private ReplyDrafter drafter;

    @MockitoBean
    private ReplyReviews replies;

    ReplyControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void draftsAndAnswersHtmxWithTheReplyPanelOnly() {
        given(replies.newest(REPO, 102)).willReturn(Optional.of(stored(Status.DRAFT, false, null)));

        MvcTestResult panel = htmxPost("/issues/102/replies");

        then(drafter).should().draftAndSave(REPO, 102);
        assertThat(panel).hasStatusOk().hasViewName("issues/reply :: panel");
        assertThat(panel)
                .bodyText()
                .contains("id=\"reply\"")
                .contains(">Answer<") // the kind and status read as words (P8.6)
                .contains(">Draft<")
                .contains("1 attempt, drafted")
                .contains("The environment variable wins, as explained in ")
                .contains("<a href=\"https://github.com/spring-projects/spring-boot/issues/101\"")
                .contains("SERVER_PORT wins over application.properties") // the sources, for checking the claims
                .contains("llama3.2")
                .contains("hx-post=\"/issues/102/replies/9/approve\"")
                .contains("hx-post=\"/issues/102/replies/9/reject\"")
                .contains("Not posted to GitHub");
    }

    @Test
    void aFormPostIsRedirectedBackToTheIssuePage() {
        MvcTestResult answer =
                mvc.post().uri("/issues/102/replies").with(csrf()).exchange();

        then(drafter).should().draftAndSave(REPO, 102);
        assertThat(answer).hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/issues/102");
    }

    @Test
    void saysSoWhenTheModelCantBeReachedWithoutTheDetails() {
        given(drafter.draftAndSave(REPO, 102))
                .willThrow(new LlmException("Connection refused: localhost:11434", 0, null));

        MvcTestResult panel = htmxPost("/issues/102/replies");

        assertThat(panel).hasStatusOk().hasViewName("issues/reply :: panel");
        assertThat(panel)
                .bodyText()
                .contains("The model call failed, so no reply was drafted.")
                .doesNotContain("11434"); // hosts and ports stay in the log
    }

    @Test
    void answers404ForAnIssueThatIsNotStored() {
        given(drafter.draftAndSave(REPO, 999)).willThrow(new IllegalArgumentException("Issue #999 is not stored"));

        assertThat(htmxPost("/issues/999/replies")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void approves() {
        given(replies.approve(REPO, 102, 9)).willReturn(stored(Status.APPROVED, false, DECIDED));

        MvcTestResult panel = htmxPost("/issues/102/replies/9/approve");

        assertThat(panel).hasStatusOk().hasViewName("issues/reply :: panel");
        assertThat(panel)
                .bodyText()
                .contains("Approved 2026-12-05 12:30 UTC")
                .contains("copy it into a comment on GitHub yourself")
                .doesNotContain("/issues/102/replies/9/approve");
    }

    @Test
    void rejects() {
        given(replies.reject(REPO, 102, 9)).willReturn(stored(Status.REJECTED, false, DECIDED));

        MvcTestResult panel = htmxPost("/issues/102/replies/9/reject");

        assertThat(panel)
                .bodyText()
                .contains("Rejected 2026-12-05 12:30 UTC")
                .contains("hx-post=\"/issues/102/replies\""); // a new draft can be asked for
    }

    @ParameterizedTest
    @CsvSource({
        "NO_SUCH_DRAFT, 404",
        "NOT_THE_NEWEST, 409",
        "ALREADY_DECIDED, 409",
        "NOTHING_TO_DECIDE, 409",
        "ISSUE_CHANGED, 409"
    })
    void answersARefusalWithItsStatusAndReason(Reason reason, int status) {
        given(replies.approve(REPO, 102, 9)).willThrow(new ReplyReviewException(reason, "Refused: " + reason));

        MvcTestResult answer = htmxPost("/issues/102/replies/9/approve");

        assertThat(answer).hasStatus(status).bodyText().isEqualTo("Refused: " + reason);
    }

    @Test
    void warnsThatTheIssueChangedAndOffersNoApproval() {
        given(replies.reject(REPO, 102, 9)).willReturn(stored(Status.DRAFT, true, null));

        assertThat(htmxPost("/issues/102/replies/9/reject"))
                .bodyText()
                .contains("The issue was edited after this draft")
                .doesNotContain("/issues/102/replies/9/approve")
                .contains("hx-post=\"/issues/102/replies/9/reject\"");
    }

    @Test
    void showsAnInvalidAnswerWithItsErrorAndAWayToDraftAgain() {
        ReplyDraft invalid = new ReplyDraft(
                102,
                Status.INVALID_OUTPUT,
                null,
                null,
                List.of(),
                List.of(101),
                "citation #999 is not one of the sources",
                3L,
                "llama3.2",
                "v1",
                2);
        given(replies.newest(REPO, 102))
                .willReturn(Optional.of(new StoredReply(9, invalid, List.of(), false, DRAFTED, null)));

        assertThat(htmxPost("/issues/102/replies"))
                .bodyText()
                .contains("citation #999 is not one of the sources")
                .contains("hx-post=\"/issues/102/replies\"")
                .doesNotContain("/approve");
    }

    @Test
    void escapesMarkupInTheModelsText() {
        // The reply is model output about untrusted issue text: markup must show as text, never run.
        ReplyDraft draft = new ReplyDraft(
                102,
                Status.DRAFT,
                ReplyKind.NEEDS_INFO,
                "<script>alert(1)</script> Which version do you use?",
                List.of(),
                List.of(),
                null,
                3L,
                "llama3.2",
                "v1",
                1);
        given(replies.newest(REPO, 102))
                .willReturn(Optional.of(new StoredReply(9, draft, List.of(), false, DRAFTED, null)));

        assertThat(htmxPost("/issues/102/replies"))
                .bodyText()
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;")
                .doesNotContain("<script>alert");
    }

    private MvcTestResult htmxPost(String uri) {
        return mvc.post().uri(uri).with(csrf()).header("HX-Request", "true").exchange();
    }

    private static StoredReply stored(Status status, boolean issueChanged, Instant decidedAt) {
        ReplyDraft draft = new ReplyDraft(
                102,
                status,
                ReplyKind.ANSWER,
                "The environment variable wins, as explained in #101.",
                List.of(101),
                List.of(101, 103),
                null,
                3L,
                "llama3.2",
                "v1",
                1);
        List<ReplySource> sources = List.of(
                new ReplySource(
                        101,
                        "SERVER_PORT wins over application.properties",
                        "https://github.com/spring-projects/spring-boot/issues/101",
                        true),
                new ReplySource(
                        103,
                        "Tomcat starts on 8080",
                        "https://github.com/spring-projects/spring-boot/issues/103",
                        false));
        return new StoredReply(9, draft, sources, issueChanged, DRAFTED, decidedAt);
    }
}
