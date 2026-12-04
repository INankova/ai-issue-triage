package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import io.github.inankova.triage.jobs.FailedJob;
import io.github.inankova.triage.jobs.JobAdmin;
import io.github.inankova.triage.jobs.JobStatus;
import io.github.inankova.triage.jobs.JobTypeCounts;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The jobs admin page: counts per type and status, the failed jobs, and running a dead one again (ROADMAP P6.2). */
@WebMvcTest(JobsAdminController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
@WithMockUser(roles = "REVIEWER")
class JobsAdminControllerTests {

    private static final Instant FAILED = Instant.parse("2026-12-04T09:00:00Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private JobAdmin jobs;

    JobsAdminControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void showsTheCountsAndTheFailedJobsWithARunAgainButtonForTheDeadOnes() {
        given(jobs.counts()).willReturn(List.of(new JobTypeCounts("EMBED", 3, 1, 40, 2)));
        given(jobs.failed(JobsAdminController.FAILED_SHOWN))
                .willReturn(List.of(
                        new FailedJob(
                                8,
                                "EMBED",
                                "embed:42",
                                JobStatus.PENDING,
                                2,
                                5,
                                "IllegalStateException: Ollama is down",
                                FAILED.plusSeconds(60),
                                FAILED),
                        new FailedJob(
                                7,
                                "EMBED",
                                "embed:41",
                                JobStatus.DEAD,
                                5,
                                5,
                                "IllegalArgumentException: <script>alert(1)</script>",
                                FAILED,
                                FAILED)));

        MvcTestResult page = mvc.get().uri("/admin/jobs").exchange();

        assertThat(page).hasStatusOk().hasViewName("admin/jobs");
        assertThat(page)
                .bodyText()
                .contains("id=\"pending-EMBED\">3<", "id=\"running-EMBED\">1<", "id=\"done-EMBED\">40<")
                .contains("id=\"dead-EMBED\">2<")
                .containsSubsequence("embed:42", "IllegalStateException: Ollama is down", "2026-12-04 09:01 UTC")
                .contains("action=\"/admin/jobs/7/run-again\"")
                .doesNotContain("action=\"/admin/jobs/8/run-again\"") // still has tries of its own
                .contains("&lt;script&gt;") // an error message is shown as text, never as HTML
                .doesNotContain("<script>alert")
                .contains("href=\"/admin/jobs\""); // the reviewer sees the page in the menu
    }

    @Test
    void saysSoWhenNothingFailed() {
        given(jobs.counts()).willReturn(List.of());
        given(jobs.failed(JobsAdminController.FAILED_SHOWN)).willReturn(List.of());

        assertThat(mvc.get().uri("/admin/jobs").exchange())
                .bodyText()
                .contains("No jobs yet.")
                .contains("No failed jobs.");
    }

    @Test
    void runsADeadJobAgainAndGoesBackToThePage() {
        given(jobs.runAgain(7)).willReturn(true);

        MvcTestResult answer =
                mvc.post().uri("/admin/jobs/7/run-again").with(csrf()).exchange();

        assertThat(answer).hasStatus3xxRedirection().hasRedirectedUrl("/admin/jobs");
        assertThat(answer).flash().containsEntry("message", "Job 7 is queued again.");
        then(jobs).should().runAgain(7);
    }

    @Test
    void saysSoWhenTheJobWasNotDead() {
        given(jobs.runAgain(8)).willReturn(false);

        assertThat(mvc.post().uri("/admin/jobs/8/run-again").with(csrf()).exchange())
                .flash()
                .containsEntry("message", "Job 8 is not dead, so nothing changed.");
    }
}
