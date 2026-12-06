# UI redesign (P8.7) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every page gets the approved style A look, plus "Next in queue" after a decision and visible loading, empty
and error states. Nothing changes underneath.

**Architecture:**
- The whole look is in the one stylesheet, built on CSS custom properties (design tokens).
- The shared header fragment becomes a sidebar, and the templates get new markup.
- The only new Java is `ReviewQueue.next()`, which the two controllers put into the review panel's model.
- The only new JavaScript is `notice.js`, which shows why an htmx action failed.

**Tech Stack:** Spring Boot 4.2 MVC, Thymeleaf, htmx 2.0.11, plain CSS, JUnit 5, AssertJ, Mockito, MockMvcTester,
Testcontainers.

**Spec:** [2026-12-06-ui-redesign.md](2026-12-06-ui-redesign.md). Read it first: it has the why, the components, and
the calls already made.

## Global Constraints

- **The stack (ADR-0006):** Thymeleaf, htmx and one stylesheet, `src/main/resources/static/css/app.css`. No build step,
  no web fonts, no CDNs.
- **Untrusted text:**
  - issue text and model output only through `th:text`;
  - keep `hx-disable` on the issue text's `<section>` and on the reply body's `<pre>`.
- **Forms:** every form keeps a plain `th:action` next to its `th:hx-post`, for the CSRF token and for a browser
  without JavaScript.
- **Accessibility:**
  - keep `aria-current="page"` on the current navigation link, as exactly `<a href="/issues" aria-current="page">Issues</a>`;
  - keep the `.visually-hidden` texts;
  - decorative glyphs (✦, ≠) get `aria-hidden="true"`.
- **Words, not names:** categories and statuses are shown with `@formats.words(...)`, for example "Enhancement" and
  "Needs review". Form values stay the enum names.
- **A phone:** at 375 px no page scrolls sideways (`document.documentElement.scrollWidth` equals `clientWidth`).
- **Copy pinned by the spec, used exactly:**
  - "Next in queue →"
  - "The review queue is empty."
  - "≠ The model and the maintainers differ"
  - "✓ They agree"
  - "No earlier classifications."
  - "That didn't work (<status>). Reload the page and try again."
  - "Can't reach the server. Check the connection and try again."
- **Commits:**
  - nothing is committed until the author asks;
  - then one Conventional Commit, `feat: redesign the pages in a calm, minimal style (P8.7)`, ending with the
    `Co-Authored-By` line;
  - each task ends at a checkpoint, not a commit.
- **Maven runs from PowerShell** (`.\mvnw.cmd`). Run `.\mvnw.cmd spotless:apply` before `verify`.

## Review Focus

1. **An issue the model couldn't answer** (`INVALID_OUTPUT`, the category is null):
   - the model's chip says "No answer";
   - there is no Accept button, but Correct is still offered;
   - there is no verdict strip.

   Tested in Task 4.
2. **The read-only demo's issue page:**
   - no `<form>` anywhere;
   - the review and reply panels show their "off in this read-only demo" lines;
   - the sidebar has no "Sign in".

   Tested in Task 4.
3. **A session that has expired before a click** (a 403 HTML answer): the notice shows the fixed line, not the HTML.
   Live check in Task 7, because the project has no JavaScript tests.
4. **A long unbroken title or label at 375 px:** it wraps, or scrolls inside the table, and the page doesn't scroll
   sideways. The title cells get `overflow-wrap: anywhere`. Live check in Task 7.
5. **A very long issue body:** it scrolls inside its box, and on a laptop the decision panel stays next to it. Live
   check in Task 7.

---

### Task 1: Next in queue

**Files:**
- Modify: `src/main/java/io/github/inankova/triage/review/ReviewQueue.java`
- Modify: `src/main/java/io/github/inankova/triage/web/ReviewController.java`
- Modify: `src/main/java/io/github/inankova/triage/web/IssuesController.java`
- Modify: `src/main/resources/templates/issues/review.html`
- Test (new): `src/test/java/io/github/inankova/triage/review/ReviewQueueTests.java`
- Test: `src/test/java/io/github/inankova/triage/web/ReviewControllerTests.java`
- Test: `src/test/java/io/github/inankova/triage/web/IssuesControllerTests.java`

**Interfaces:**
- **Produces:**
  - `public Optional<TriagedIssue> next()` on `ReviewQueue`, which returns the first of `waiting`;
  - the model attribute `next`, a `TriagedIssue` or null, which the review panel reads.

- [ ] **Step 1: Write the failing tests**

```java
// ReviewQueueTests
@Test void theNextIssueIsTheFirstOneThatWaits() {
    // waiting = [issue 201, issue 202]
    assertThat(queue.next()).map(TriagedIssue::number).contains(201);
}
@Test void nothingIsNextWhenNothingWaits() {
    assertThat(new ReviewQueue(List.of(), 3, 0).next()).isEmpty();
}

// ReviewControllerTests. The @BeforeEach stubs reviews.queue(REPO) with an empty ReviewQueue, so the old tests pass.
@Test void acceptsAndLinksTheNextIssueInTheQueue() {
    // queue: waiting = [issue 103 "Port setting ignored"]; POST accept with HX-Request: true
    assertThat(result).bodyText()
            .contains("Next in queue →").contains("href=\"/issues/103\"").contains("Port setting ignored");
}
@Test void saysSoWhenTheQueueIsEmptyAfterADecision() {
    assertThat(result).bodyText().contains("The review queue is empty.").doesNotContain("Next in queue");
}

// IssuesControllerTests
@Test void linksTheNextIssueOnceThisOneIsDecided() {
    // decisionFor(latest id) = a decision; queue waiting = [issue 103]
    assertThat(page).bodyText().contains("Next in queue →").contains("href=\"/issues/103\"");
}
@Test void linksNoNextIssueBeforeADecision() {
    assertThat(page).bodyText().doesNotContain("Next in queue").doesNotContain("The review queue is empty.");
}
```

- [ ] **Step 2: Run them, and check that they fail**

Run: `.\mvnw.cmd -q test "-Dtest=ReviewQueueTests,ReviewControllerTests,IssuesControllerTests"`
Expected: a compile error, because `next()` doesn't exist yet. Then assertion failures on "Next in queue".

- [ ] **Step 3: Implement**
  - Add `ReviewQueue.next()`, with a Javadoc saying it is the least certain undecided issue.
  - `ReviewController`: `answer` becomes an instance method and adds
    `model.addAttribute("next", reviews.queue(IssuesController.REPO).next().orElse(null))` before it returns the
    fragment.
  - `IssuesController.detail`: when the decision isn't null, it adds `next` the same way.
  - `review.html`: inside the `decision != null` block:
    - with a next issue, `<a class="next" th:href="@{/issues/{n}(n=${next.number()})}">`, whose text is
      "Next in queue → #N" and then the title in its own `th:text` span;
    - otherwise, `<p class="muted">The review queue is empty.</p>`.

- [ ] **Step 4: Run them again, and check that they pass**

Run: the same command as in Step 2. Expected: all tests pass.

- [ ] **Checkpoint:** the three test classes are green. Nothing is committed.

---

### Task 2: Tokens, the sidebar shell, and the notice

**Files:**
- Modify: `src/main/resources/static/css/app.css`. It is rewritten from the top: the tokens, the base styles, the
  layout, the sidebar, the demo banner, `.notice`, and the phone rules. The components come in the tasks that use them.
- Modify: `src/main/resources/templates/fragments/page.html`
- Modify: `issues/list.html`, `issues/queue.html`, `issues/detail.html`, `dashboard.html`, `admin/jobs.html` and
  `login.html`. Each includes `top` at the top of `main`.
- Create: `src/main/resources/static/js/notice.js`
- Test: `src/test/java/io/github/inankova/triage/web/IssuesControllerTests.java`

**Interfaces:**
- **Produces:**
  - the fragment `fragments/page :: top`, included first in every page's `main`. It holds the demo banner
    (`<p th:if="${demo == true}" class="demo-banner">`, with the same text as today) and
    `<div id="notice" class="notice error" role="alert" hidden></div>`;
  - the `header(current=…)` fragment keeps its name and its parameter;
  - the tokens `--text`, `--muted`, `--border`, `--page`, `--sidebar`, `--accent`, `--model`, `--model-bg`,
    `--danger`, `--danger-bg`, `--warn`, `--good`, `--good-bg`, `--space-1` to `--space-6` (4, 8, 12, 16, 24, 32 px),
    `--radius-s` (6 px), `--radius-m` (10 px), and `--text-xs` to `--text-xl` (12, 13, 15, 18, 22 px).

- [ ] **Step 1: Write the failing test.** The issues list test also asserts:
  - `.contains("id=\"notice\"")`;
  - `.contains("/js/notice.js")`;
  - `.contains("<a href=\"/issues\" aria-current=\"page\">Issues</a>")`, as it does today.

- [ ] **Step 2: Run it, and check that it fails**

Run: `.\mvnw.cmd -q test "-Dtest=IssuesControllerTests"`. Expected: it fails on `id="notice"`.

- [ ] **Step 3: Implement**
  - **`page.html`:**
    - `<header class="sidebar">` holds the brand, `<nav aria-label="Pages">` (the same links and `aria-current`
      expressions), and a `.sidebar-foot` with "Source on GitHub" and the sign-in or sign-out;
    - the demo notice moves out of the sidebar into the `top` fragment;
    - load `notice.js` with `defer`, after htmx.
  - **`app.css`:**
    - `body` is a grid, `grid-template-columns: 15rem 1fr`;
    - at `max-width: 48rem` it is one column, and the sidebar is a top bar whose links wrap.
  - **`notice.js`:** exactly this, since it carries the spec's copy:

```js
// Shows why an htmx action failed (P8.7). htmx swaps nothing on an error answer, so without this a failed click looks
// like nothing happened. textContent, never innerHTML: whatever the server answered is shown as text.
document.addEventListener("htmx:responseError", (event) => {
    const answer = event.detail.xhr;
    const plainText = (answer.getResponseHeader("Content-Type") || "").startsWith("text/plain");
    show(plainText ? answer.responseText : `That didn't work (${answer.status}). Reload the page and try again.`);
});
document.addEventListener("htmx:sendError", () => show("Can't reach the server. Check the connection and try again."));

function show(text) {
    const notice = document.getElementById("notice");
    if (notice) {
        notice.textContent = text;
        notice.hidden = false;
    }
}
```

- [ ] **Step 4: Run it again, and check that it passes**

Run: `.\mvnw.cmd -q test "-Dtest=IssuesControllerTests,DemoDeadEndsTests"`. Expected: pass.

- [ ] **Checkpoint.**

---

### Task 3: The issues list, the review queue, and the shared table

**Files:**
- Modify: `issues/table.html`, `issues/list.html`, `issues/queue.html` and `app.css`. The components are `.chip-model`,
  `.chip-human`, `.status`, the table, `.segmented` (the filters), `.tiles` (the queue's counts), and `.empty`.
- Test: `IssuesControllerTests`, `QueueControllerTests`

**Interfaces:**
- **Consumes:** the tokens and the notice from Task 2.
- **Produces:** the classes `.chip-model`, `.chip-human`, `.status` and `.tiles`, which Tasks 4 and 5 reuse.
- **The model's chip:** `<span class="chip-model"><span aria-hidden="true">✦</span> Enhancement</span>`. With no
  answer, it is `<span class="chip-model none">No answer</span>`.
- **The table's columns** are #, Title, Model (the chip, then the confidence in `<span class="confidence">`),
  Maintainers, Status and Classified.

- [ ] **Step 1: Update the tests first**
  - **The list test asserts:**
    - `class="chip-model"` and `class="chip-human"`;
    - `>Needs review<`;
    - the ≠ span and the `.visually-hidden` span, both as today;
    - `doesNotContain(">NEEDS_REVIEW<")` and `doesNotContain(">ENHANCEMENT<")`.
  - **The queue test** keeps the ids `count-needs-review`, `count-invalid-output`, `count-reviewed` and
    `count-auto-accepted`, and the `waiting` class only above 0.
- [ ] **Step 2: Run them, and check that they fail**
  (`.\mvnw.cmd -q test "-Dtest=IssuesControllerTests,QueueControllerTests"`)
- [ ] **Step 3: Implement**
  - Restyle the three templates and add the components.
  - A disagreeing row keeps its class `disagrees`, which draws the red left edge.
  - The title cells get `overflow-wrap: anywhere`.
- [ ] **Step 4: Run them again, and check that they pass.**
- [ ] **Checkpoint.**

---

### Task 4: The issue page

**Files:**
- Modify: `issues/detail.html`, `issues/review.html`, `issues/reply.html`, `issues/similar.html` and `app.css`. The
  components are `.issue-layout`, `.panel` (it replaces `.card`), `.verdict`, `.meter`, `.tabs` and `.next`.
- Test: `IssuesControllerTests`, `DemoIssuePageTests`, and `ReplyControllerTests` and `SimilarIssuesControllerTests`
  wherever they check `card`.

**Interfaces:**
- **Consumes:** `next` from Task 1, and the chips and `.status` from Task 3.
- **The tabs' markup**, which the tests check exactly:
  - three radios: `<input type="radio" name="issue-tab" id="tab-similar" class="tab-input">`, then `id="tab-reply"`,
    then `id="tab-history"`;
  - `tab-similar` has `th:checked="${replyPanel.error() == null}"`;
  - `tab-reply` has `th:checked="${replyPanel.error() != null}"`;
  - each radio has a `<label for=…>`;
  - the panels are `#panel-similar` (it keeps the htmx `hx-trigger="load"` placeholder), `#panel-reply` (the reply
    panel) and `#panel-history`.
- **The order:** the issue text, then the tabs, both in `.issue-main`, then `<aside class="decision panel">`.

- [ ] **Step 1: Update the tests and add new ones**

```java
// IssuesControllerTests
showsTheIssueTextBeforeTheModelsAnswer: containsSubsequence("Issue text", "Body text", "Model suggests", "Maintainers")
saysWhetherTheModelAgreesWithTheMaintainers: 102 → "≠ The model and the maintainers differ"; 101 → "✓ They agree"
opensTheSimilarIssuesTabFirst: contains("id=\"tab-similar\" class=\"tab-input\" checked=\"checked\"")
opensTheReplyTabWhenDraftingFailed: flash replyError → contains("id=\"tab-reply\" class=\"tab-input\" checked=\"checked\"")
saysThereAreNoEarlierClassifications: one result → contains("No earlier classifications.")
offersOnlyACorrectionWhenTheModelGaveNoAnswer: // Review Focus 1, signed in as the reviewer, as the existing review tests are
    contains("No answer").contains("Save correction").doesNotContain(">Accept ")
    .doesNotContain("The model and the maintainers differ").doesNotContain("They agree")
// DemoIssuePageTests, Review Focus 2
showsNoFormAnywhereInTheDemo: doesNotContain("<form").doesNotContain("href=\"/login\"")
    .contains("Reviewing is off in this read-only demo.")
    .contains("Drafting and reviewing replies is off in this read-only demo.")
```

- [ ] **Step 2: Run them, and check that they fail**
  (`.\mvnw.cmd -q test "-Dtest=IssuesControllerTests,DemoIssuePageTests,ReplyControllerTests,SimilarIssuesControllerTests"`)
- [ ] **Step 3: Implement**
  - **The layout** follows the approved mockup.
  - **The decision panel** has:
    - the verdict strip, only when both categories exist;
    - "Model suggests": the chip, `.meter` (`<span class="meter"><span style="width: 90%"></span></span>`, the width from
      the confidence), and "Confidence 0.90 · regression: no";
    - "Maintainers": the chip and the labels;
    - "Why the model thinks so": the rationale, or the error, and the "made by" line;
    - then `th:replace="~{issues/review :: panel}"`.
  - **The review panel's buttons:** `class="btn btn-primary"` with "Accept Enhancement", where the category is in
    words; then the correction `<select>`, whose options are words with enum values, and "Save correction".
- [ ] **Step 4: Run them again, and check that they pass.**
- [ ] **Checkpoint.**

---

### Task 5: The dashboard, the jobs page, and sign-in

**Files:**
- Modify: `dashboard.html`, `admin/jobs.html`, `login.html` and `app.css`. The components are `.lead`, the tables in
  `.panel`, and a narrow `.panel` for sign-in.
- Test: `DashboardControllerTests`, `JobsAdminControllerTests`, `DemoDeadEndsTests`

**Interfaces:**
- **Consumes:** `.panel` and `.tiles` from Tasks 3 and 4, and `.btn` from Task 4.

- [ ] **Step 1: Run the three test classes before changing anything.** They check text, not classes, so they should
  pass now and keep passing.
- [ ] **Step 2: Implement**
  - **Dashboard:**
    - the P8.6 sentence becomes `<p class="lead">`;
    - the agreement uses `.tiles`;
    - both tables sit in `.panel`, with `.table-scroll` inside.
  - **Jobs:** the same, and "Run again" becomes `class="btn"`.
  - **Sign-in:** a narrow panel in the middle. The demo's text stays.
- [ ] **Step 3: Run the tests again, and check that they pass.**
  (`.\mvnw.cmd -q test "-Dtest=DashboardControllerTests,JobsAdminControllerTests,DemoDeadEndsTests"`)
- [ ] **Checkpoint.**

---

### Task 6: The error page

**Files:**
- Create: `src/main/resources/templates/error.html`
- Test (new): `src/test/java/io/github/inankova/triage/ErrorPageTests.java`

**Interfaces:**
- **Consumes:** the `head`, `header` and `top` fragments, and `.panel`.
- **The data:** Spring Boot's `BasicErrorController` gives the template `status` and `error`. The app's
  `@ControllerAdvice` values may be missing on this page, so every `th:if` on them must work when they are null.
- **The copy:**
  - for 404: the heading "Page not found" and the sentence "There is no such page, or the issue has no
    classification yet.";
  - for anything else: the heading "Something went wrong" and the sentence "The error was logged. Try again in a
    moment.";
  - always the status number, and the link "Back to the issues" to `/issues`.

- [ ] **Step 1: Write the failing test**

```java
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ErrorPageTests {
    @Test void aMissingIssueGetsTheAppsOwnErrorPage(@LocalServerPort int port) {
        // GET /issues/999999 with Accept: text/html; an empty database has no such issue
        assertThat(status).isEqualTo(404);
        assertThat(body).contains("Page not found").contains("href=\"/issues\"")
                .doesNotContain("Whitelabel")
                .doesNotContain("No classification of #999999"); // the exception's message stays out
    }
}
```

- [ ] **Step 2: Run it, and check that it fails**
  (`.\mvnw.cmd -q test "-Dtest=ErrorPageTests"`). Expected: it fails on "Page not found". Docker must be running.
- [ ] **Step 3: Implement `error.html`** with the copy above.
- [ ] **Step 4: Run it again, and check that it passes.**
- [ ] **Checkpoint.**

---

### Task 7: The docs, the full build, and the live check

**Files:**
- Modify: `docs/ROADMAP.md`
  - insert **P8.7 UI redesign** before Final README, and renumber README to P8.8 and API docs to P8.9;
  - the progress row becomes `| 8. Polish and launch | 9 | 6 |`, and the core total `**70** | **67**`;
  - tick P8.7 and raise the done counts to 7 and 68 only after the live check.
- Create: `docs/adr/0016-own-stylesheet-with-design-tokens.md`. It records the decision, the alternatives (Bootstrap,
  Pico and Tailwind, with their trade-offs from the spec) and the consequences, and links ADR-0006.
- Modify: `docs/specs/2026-12-06-ui-redesign.md`, whose status becomes "implemented".
- Modify: `docs/RESOURCES.md`, where `OpenAPI UI (P8.8)` becomes `(P8.9)`.
- Modify: `notes-bg/narachnik.md` (git-ignored). Add P8.7 notes in gender-neutral Bulgarian, with .NET comparisons.

The ROADMAP entry:

```
- [ ] **P8.7 UI redesign:** a modern, professional look for every page, style A ("calm and minimal") chosen from three mockups. It brings a sidebar, design tokens in the one stylesheet, a model's answer that never looks like a human one, the issue page in two columns with tabs, "Next in queue" after a decision, and clear loading, empty and error states. Design: [docs/specs/2026-12-06-ui-redesign.md](specs/2026-12-06-ui-redesign.md). Added after P8.6, so the steps after it moved up by one.
  *Done when:* every page follows the design at 1280 and 375 px, in demo mode and as a reviewer, and `verify` is green.
```

- [ ] **Step 1:** Run `.\mvnw.cmd spotless:apply`, then `.\mvnw.cmd clean verify` in the background. Expected: exit 0,
  and every test passes.
- [ ] **Step 2: The live check.** Start the app with `preview_start` (`triage-app`), signed in as the reviewer with a
  local test password. Then check:
  - at 1280 and at 375 px: the issues, the queue, an issue (with the similar issues loaded, and each tab), the
    dashboard, the jobs, sign-in, and `/issues/999999`;
  - at 375 px, `scrollWidth == clientWidth` on every page;
  - accept an issue: the panel shows "Next in queue →", and the link opens the next issue;
  - Review Focus 3: delete the session cookie, then click Accept. The notice shows "That didn't work (403). Reload the
    page and try again.";
  - Review Focus 4 and 5: the longest title at 375 px, and the longest body on a laptop;
  - restart with `--triage.demo.enabled=true`, and check the issue page and the sidebar in demo mode;
  - take screenshots as proof, and reset the viewport.
- [ ] **Step 3:** Tick P8.7 and update the counts. Then wrap up, and wait for the author's commit.
