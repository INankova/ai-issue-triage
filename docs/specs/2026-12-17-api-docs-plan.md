# API docs and developer ergonomics (P8.9) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A read-only JSON API over the data the pages show, described in Swagger UI, with `http/` files that call it.

**Architecture:**
- Two `@RestController` classes in `web` map the existing module records (`TriagedIssue`, `TriagedIssueDetail`, `ReviewDecision`, `EvalRun`) to response records.
- An advice limited to those two controllers turns `ResponseStatusException` into Problem Details.
- springdoc reads the controllers and lists only `/api/**` and the webhook.

**Tech Stack:** Spring Boot 4.2 MVC, Jackson 3, springdoc-openapi 3.3.0, JUnit with `@WebMvcTest` and `@SpringBootTest`, the IntelliJ HTTP client and its CLI image.

**Spec:** [2026-12-17-api-docs.md](2026-12-17-api-docs.md)

## Global Constraints

- **Read-only:** only `@GetMapping` under `/api`. No endpoint writes anything.
- **No issue text in the API:** responses have no `body`, and `htmlUrl` points to GitHub.
- **One new dependency:** `org.springdoc:springdoc-openapi-starter-webmvc-ui` 3.3.0, version in a `springdoc.version` property.
- **Problem Details only for the API controllers:** the HTML pages keep `error.html`.
- **Project rules:**
  - records for response types, constructor injection, no Lombok;
  - the `web` module uses only the modules' public types.
- **Build:**
  - tests first;
  - `.\mvnw.cmd spotless:apply`, then `.\mvnw.cmd verify` green;
  - Maven runs from PowerShell only.
- **The webhook secret** lives only in the git-ignored `http/http-client.private.env.json`. It is never committed or printed.
- **No commit or push** without the author's word.

## Review Focus

1. **Dates as numbers.** An `Instant` must reach the client as an ISO-8601 string. Covered by Task 1's `classifiedAt` assertion.
2. **A non-numeric issue number,** such as `/api/issues/abc`, must answer a 400 Problem Detail, not the HTML error page or a 500. Covered by a Task 1 test.
3. **Problem Details leaking into the HTML pages.** `/issues/999999` must still render `error.html`. Covered by the existing `ErrorPageTests`, run in Task 1.
4. **The demo's Swagger UI must not offer the webhook.** Covered by Task 2's demo test.
5. **An issue the model couldn't classify.** Its `null` category and confidence must come out as JSON `null`, not break the mapping. Covered by a Task 1 test.

---

### Task 1: The read-only API

**Files:**
- Create in `src/main/java/io/github/inankova/triage/web/`:
  - `IssuesApiController.java`
  - `EvalRunsApiController.java`
  - `IssueSummaryResponse.java`
  - `IssueDetailResponse.java`
  - `ApiExceptionHandler.java`
- Test: `src/test/java/io/github/inankova/triage/web/IssuesApiControllerTests.java` and `EvalRunsApiControllerTests.java`

**Interfaces:**
- Produces: `GET /api/issues?filter=`, `GET /api/issues/{number}` and `GET /api/eval-runs`.
- Produces: `IssueSummaryResponse(int number, String title, Category predicted, Category actual, Double confidence, TriageStatus status, Instant classifiedAt, boolean disagrees)`, with `static IssueSummaryResponse of(TriagedIssue)`.
- Produces: `IssueDetailResponse(int number, String title, String htmlUrl, List<String> labels, Category actual, List<Classification> classifications, Review review)`, with `static of(TriagedIssueDetail, ReviewDecision /* nullable */)`. Its nested records:
  - `Classification(Category category, Boolean regression, Double confidence, String rationale, TriageStatus status, String model, String promptVersion, Instant classifiedAt)`;
  - `Review(Decision decision, Category correctedCategory)`.
- Produces: `ApiExceptionHandler`, a `@RestControllerAdvice(assignableTypes = {IssuesApiController.class, EvalRunsApiController.class})` that extends `ResponseEntityExceptionHandler` and has no methods of its own. Spring's base class already turns `ResponseStatusException` and type mismatches into Problem Details.

- [ ] **Step 1: Write the failing tests.**
  - Use `@WebMvcTest({IssuesApiController.class, ApiExceptionHandler.class})` and `@Import(SecurityConfiguration.class)`, with `@MockitoBean` for `TriageResults` and `Reviews`, as `IssuesControllerTests` does.
  - Tests:
    - `listsTheNewestClassificationOfEachIssue`:
      - 200, `application/json`;
      - `$[0].number`, `$[0].predicted` `"BUG"`, `$[0].actual` `"INVALID"`, `$[0].confidence` `0.8`;
      - `$[0].classifiedAt` `"2026-12-01T16:06:00Z"`;
      - `$[0].disagrees` `true`;
      - `$[0].resultId` doesn't exist.
    - `passesTheFilterOn`: `?filter=disagreements`, then `verify(results).list(REPO, TriageFilter.DISAGREEMENTS)`.
    - `refusesAnUnknownFilterWithAProblem`: 400, `application/problem+json`, `$.status` 400, `$.detail` contains `Unknown filter`.
    - `showsAnIssueTheModelCouldNotClassify`: `predicted` and `confidence` are `null`, and `status` is `"INVALID_OUTPUT"`.
    - `returnsOneIssueWithItsClassificationsAndReview`:
      - two results, newest first;
      - `$.classifications.length()` 2;
      - `$.review.decision` `"CORRECT"`, `$.review.correctedCategory` `"DOCUMENTATION"`;
      - `$.htmlUrl` is set;
      - `$.body` doesn't exist.
    - `hasNoReviewBeforeOne`: `$.review` is `null`.
    - `answersAnUnknownIssueWith404Problem`: 404, `application/problem+json`, `$.detail` `"No classification of #999999"`.
    - `answersANonNumericIssueWith400Problem`: `/api/issues/abc` gives 400 and `application/problem+json`.
  - `EvalRunsApiControllerTests`:
    - `listsTheLatestRuns`: `$[0].dataset`, `$[0].macroF1` `0.502`, `$[0].startedAt` as an ISO string;
    - `answersAnEmptyListBeforeAnyRun`: `[]`.
- [ ] **Step 2: Run them.**
  - Run: `.\mvnw.cmd test "-Dtest=IssuesApiControllerTests,EvalRunsApiControllerTests"`.
  - Expected: a compilation failure, because the classes don't exist.
- [ ] **Step 3: Implement.**
  - The controllers use `IssuesController.REPO`.
  - The filter parsing is the same switch as `IssuesController.parse`. Make that method package-private `static` and call it, rather than copying it.
  - The detail looks the decision up with `reviews.decisionFor(issue.latest().id())`.
- [ ] **Step 4: Run them again, plus the HTML error page and the issues page tests.**
  - Run: `.\mvnw.cmd test "-Dtest=IssuesApiControllerTests,EvalRunsApiControllerTests,IssuesControllerTests,ErrorPageTests"`.
  - Expected: all pass.

### Task 2: springdoc and Swagger UI

**Files:**
- Modify:
  - `pom.xml`: the dependency, and a `springdoc.version` property of 3.3.0;
  - `src/main/resources/application.yml`;
  - `src/main/resources/application-demo.yml`;
  - the two API controllers and `GitHubWebhookController`, for annotations.
- Create: `src/main/java/io/github/inankova/triage/web/ApiDocsConfiguration.java`.
- Test:
  - create `src/test/java/io/github/inankova/triage/ApiDocsTests.java`;
  - add one test to `DemoProfileTests.java`.

**Interfaces:**
- Consumes: Task 1's controllers.
- Produces:
  - the spec at `/v3/api-docs`, and Swagger UI at `/swagger-ui.html` (which redirects to `/swagger-ui/index.html`);
  - `springdoc.paths-to-match`: `/api/**, /webhooks/github` by default, and `/api/**` in the demo.

- [ ] **Step 1: Write the failing tests.**
  - `ApiDocsTests` uses `@Import(TestcontainersConfiguration.class) @SpringBootTest @AutoConfigureMockMvc`, as `ActuatorHealthTests` does.
  - Tests:
    - `describesTheApiAndTheWebhookOnly`:
      - `GET /v3/api-docs` answers 200;
      - `$.info.title` is `"AI Issue Triage API"`;
      - `$.paths` has `/api/issues`, `/api/issues/{number}`, `/api/eval-runs` and `/webhooks/github`;
      - `$.paths` doesn't have `/issues`, `/dashboard` or `/actuator/health`.
    - `servesSwaggerUi`: `GET /swagger-ui/index.html` answers 200.
  - `DemoProfileTests.documentsTheApiButNotTheWebhook`: the spec has `/api/issues` and not `/webhooks/github`.
- [ ] **Step 2: Run them.**
  - Run: `.\mvnw.cmd test "-Dtest=ApiDocsTests,DemoProfileTests"`.
  - Expected: `ApiDocsTests` fails with 404 on `/v3/api-docs`. The new demo test fails the same way. The other demo tests pass.
- [ ] **Step 3: Implement.**
  - **Dependency:** add springdoc to `pom.xml`.
  - **Paths to list:** set `springdoc.paths-to-match` in `application.yml`, and to `/api/**` in the demo profile.
  - **`ApiDocsConfiguration`:** `@Configuration` with `@OpenAPIDefinition(info = @Info(title = "AI Issue Triage API", version = "1", description = …))`. The description says the API is read-only, mirrors the pages, has no issue text, and that the webhook needs `X-Hub-Signature-256`.
  - **API controllers:** `@Tag`, `@Operation(summary = …)`, `@Parameter` on `filter` and `number`, and `@ApiResponse(responseCode = "404")` on the detail.
  - **Webhook:** `@Operation` with the signature explained, and `@Parameter` on its three headers.
- [ ] **Step 4: Run them again.**
  - Run: `.\mvnw.cmd test "-Dtest=ApiDocsTests,DemoProfileTests,ArchitectureTests"`.
  - Expected: all pass.

### Task 3: The `http/` files, checked against a running app

**Files:**
- Create in `http/`:
  - `http-client.env.json`
  - `api.http`
  - `webhook.http`
  - `actuator.http`
- Modify: `.gitignore` gains `http/http-client.private.env.json`.

**Interfaces:**
- Consumes: the endpoints of Task 1 and the webhook.
- Produces: the environments `local` (`{{host}}` = `http://localhost:8080`) and `demo` (`{{host}}` = `https://ai-issue-triage-latest.onrender.com`). The private file adds `webhookSecret` to `local`.

- [ ] **Step 1: Write the files.**
  - Each request has a response handler with `client.test(...)`, which checks the status and, for the API, the content type.
  - `api.http` calls:
    - the list;
    - the list with `filter=disagreements`;
    - one issue, whose number comes from the list (saved with `client.global.set`);
    - an unknown issue (404);
    - an unknown filter (400);
    - the eval runs.
  - `webhook.http`:
    - a pre-request script signs a `ping` body with `crypto.hmac.sha256().withTextSecret(request.environment.get("webhookSecret")).updateWithText(body).digest().toHex()` and sets `X-Hub-Signature-256: sha256=<hex>`; expected 204;
    - a second request has a wrong signature; expected 401.
  - `actuator.http` calls the health check and expects `UP`.
- [ ] **Step 2: Start an app for the check.**
  - Check that port 8080 is free.
  - Generate a throwaway secret, write it only into the git-ignored private env file, and start the app from PowerShell in the background, with `TRIAGE_WEBHOOK_SECRET` set to the same value and `TRIAGE_JOBS_ENABLED=false`.
  - Wait until `/actuator/health` answers UP.
  - *Ruling:* not `preview_start`, because its launch configuration holds the reviewer password, and this check needs another environment variable. Changing that file would mean reading it.
- [ ] **Step 3: Run the files with the CLI image.**
  - The author allowed `jetbrains/intellij-http-client`, about 151 MB.
  - Run: `docker run --rm -v <repo>/http:/workdir jetbrains/intellij-http-client -D --env-file http-client.env.json --private-env-file http-client.private.env.json --env local api.http webhook.http actuator.http`.
  - Expected: every test passes, with 0 failed.
- [ ] **Step 4: Run `api.http` against the demo.**
  - It runs after the redeploy only, so in this step it is skipped, with a note.
  - The demo isn't redeployed until the PR merges. Record it as a check for the author after the merge.
- [ ] **Step 5: Stop the app started in Step 2,** by its process id.

### Task 4: Docs and closing

**Files:**
- Modify:
  - `README.md`: "Getting started" gets a line on Swagger UI and `http/`, and the Documentation table a row;
  - `docs/OPERATIONS.md`: a section "API docs and the `http/` files";
  - `CLAUDE.md`: rows in the command table;
  - `docs/DESIGN.md`: a short API subsection where the web layer is described;
  - `docs/RESOURCES.md`: links to the IntelliJ HTTP client and its CLI;
  - `docs/ROADMAP.md`: tick P8.9 with notes, row 19 becomes `| 9 | 9 |`, the core total becomes `**70** | **70**`, and milestone M5 is marked reached;
  - the spec's status becomes `implemented`;
  - `notes-bg/narachnik.md`.

- [ ] **Step 1: Write the docs.**
  - The README stays under 700 words above "Getting started". Re-run the P8.8 word count with a short script.
- [ ] **Step 2: Format and verify.**
  - Run in PowerShell: `.\mvnw.cmd spotless:apply`, then `.\mvnw.cmd clean verify` in the background.
  - Expected: `BUILD SUCCESS`, with the test count up by the new tests.
- [ ] **Step 3: Check Swagger UI live.**
  - On the app from Task 3, or a fresh one, open `/swagger-ui.html` in the browser pane.
  - Expect three API operations and the webhook. "Try it out" on `/api/issues` should answer 200.
  - Take a screenshot as proof.
- [ ] **Step 4: Final self-review** of the branch against the five Review Focus lines.
- [ ] **Step 5: Commit, only when the author says so,** with `git commit -F` from Bash.
