# UI redesign (P8.7)

- **Status:** implemented
- **Date:** 2026-12-06

## Why

The pages work, but they look like unstyled HTML. The author wants a modern, professional look that fits a triage
tool, and wants it before the README's screenshots are taken (P8.8).

Two groups use the pages:

- **A reviewer** scans many issues, compares the model's answer with the maintainers' one, and accepts or corrects it.
- **A visitor of the read-only demo**, often a recruiter, decides in a couple of minutes whether the project is good.

## Goals

- **Style A, "calm and minimal",** chosen from three mockups: a light sidebar, a white page, thin borders, the
  system font and one violet accent. It is close to Linear or Notion.
- **The model's answer never looks like a human one.** The model's category is a violet chip with a ✦. The
  maintainers' category, and a reviewer's correction, is a neutral chip with a border.
- **A disagreement is easy to spot:** the row gets a red edge on the left and the ≠ from P8.6, with its words for a
  screen reader.
- **The issue page has two columns.**
  - The issue text is on the left.
  - The decision panel is on the right. It has the verdict, the model and the maintainers side by side, a
    confidence bar, the rationale, who made the answer, and the buttons.
  - Under the text, three tabs: similar issues, the suggested reply, and earlier classifications.
- **"Next in queue →" after a decision,** chosen as option 3 of three. A reviewer goes from one issue to the next
  without going back to the list.
- **Clear states:**
  - loading: the htmx indicators, and "Searching…" in the similar issues;
  - empty: each list says why it is empty;
  - error: a failed action shows its reason, and errors such as 404 and 500 get a page in the app's style instead of
    Spring Boot's Whitelabel page.
- **Every page is redesigned:** the issues, the review queue, an issue, the dashboard, the jobs, sign-in, and the new
  error page.
- **A phone still works:** at 375 px no page scrolls sideways, which is P8.6's *Done when*.

## Non-goals

- **No other new features.** The only additions are "Next in queue", the error notice and the error page.
- **No Accept buttons in the queue's rows** (option 2). They invite accepting without reading the issue, and the demo
  couldn't show them.
- **No priority or assignee.** The model predicts only a category, with a confidence.
- **No changes to the backend's logic,** the endpoints or the data. "Next in queue" calls `Reviews.queue`, which
  already exists.
- **No dark mode.** `color-scheme: light` stays. (The designer's call: there is less to test.)
- **No counts in the sidebar.** They would cost a query on every page. (The designer's call.)

## Anti-goals

The redesign fails, even if it works, if:

- it looks like a generic Bootstrap admin page;
- the model's answer pushes the issue text out of view, since the reviewer has to read the issue first;
- the author can't explain a line of it;
- it needs a JavaScript build step;
- untrusted text gets rendered without escaping.

## Constraints

- **ADR-0006:** Thymeleaf and htmx, one stylesheet, and no build step.
- **Untrusted text:**
  - issue text and model output go through `th:text` only;
  - `hx-disable` stays on the issue text and the reply body.
- **The demo is read-only.** Where the buttons would be, it keeps its "off in this read-only demo" lines.
- **What must keep working:**
  - forms work without JavaScript;
  - `th:action` adds the CSRF token;
  - `aria-current` marks the current page;
  - the screen-reader texts stay.
- **No web fonts and no CDNs.** The app works offline, and no visitor data goes to a third party.
- **The tests:**
  - the web tests check pieces of HTML, so they change with the markup;
  - the ArchUnit rules must still pass. The web module already uses the review module's public API.

## Approaches

| | Approach | Trade-off |
|---|---|---|
| **Chosen** | **An own stylesheet with design tokens:** CSS variables for colours, spacing, radii and font sizes, plus a few components. | It fits ADR-0006, every line can be explained, and the look is made for this app. It takes more work than a framework. |
| Rejected | **Bootstrap 5 (webjar) or Pico.css** | Buttons and forms come ready-made. But the look is generic, every template fills with the framework's classes, and it adds a dependency to explain. |
| Ruled out | **Tailwind** | It needs a build step, which ADR-0006 rules out. |

The author decided: style A, "Next in queue" (option 3), and the own stylesheet.

## Design

### Tokens

CSS custom properties at the top of `app.css`:

- **colours:**
  - text, muted text, borders, the page, the sidebar;
  - the accent and the model's violet (around `#5b3fd1` on `#f1edff`);
  - red for a disagreement and for errors, amber for "needs review", green for agreement and approval;
- **spacing:** a scale of 4, 8, 12, 16, 24 and 32 px;
- **radii:** 6 px for chips and buttons, 10 px for panels;
- **font sizes:** 12, 13, 15, 18 and 22 px.

The components use only these variables, so a colour changes in one place.

### Layout

- **The header becomes a sidebar.** `fragments/page.html` keeps its `header` fragment and its `current` parameter,
  but the `<header>` becomes a sidebar, which stays a banner landmark.
  - At the top: the brand, then the navigation with `aria-current`.
  - At the bottom: "Source on GitHub", and "Sign in" or "Signed in as … · Sign out".
- **The page is a grid:** the sidebar on the left, `main` on the right.
- **The demo notice** is a slim banner at the top of `main`.
- **On a screen of 48 rem or less,** the sidebar becomes a bar at the top whose links wrap. It is CSS only, with no
  menu button.

### Components

| Class | What it is |
|---|---|
| `.chip-model` | The model's category: violet, with a ✦ in a `span` that has `aria-hidden="true"` |
| `.chip-human` | The maintainers' category, or a reviewer's correction: neutral, with a border |
| `.status` | A coloured dot and words on one line (no wrapping: this fixes "Needs review" breaking into two lines) |
| `.btn`, `.btn-primary` | Buttons. The primary one is black, as in the mockup. |
| `.panel` | A box with a border and a radius. It replaces `.card`. |
| `.verdict` | The issue page's "≠ The model and the maintainers differ" or "✓ They agree" strip |
| `.meter` | The confidence bar, with its number next to it |
| `.tabs` | Tabs made of radio inputs and labels. CSS shows the checked one, with no JavaScript. |
| `.notice` | An error, warning or information line |
| `.empty` | A short "nothing here, and why" block |
| `.table-scroll` | Kept from P8.6. Rows get a hover colour, and a disagreeing row gets the red edge. |

### Pages

- **Issues:**
  - the title, a one-line introduction, and the filters as a segmented control;
  - the table's columns are #, Title, Model (chip and confidence), Maintainers, Status and Classified.
- **Review queue:** four number tiles (the waiting ones are highlighted when above 0), then the same table.
- **An issue:** as in the approved mockup.
  - Phone order: the text, then the decision panel, then the tabs.
  - The similar issues are the tab shown first. When drafting a reply failed without JavaScript (`replyError`), the
    reply tab opens instead, so the error isn't hidden. (The designer's call.)
  - The earlier-classifications tab is always there. With a single classification it says "No earlier
    classifications." (The designer's call.)
- **Dashboard:**
  - the sentence from P8.6 as the page's lead;
  - the agreement as number tiles;
  - the eval runs and the cost per day as tables in panels.
- **Jobs:** the counts and the recent jobs as tables in panels. "Run again" is a small button.
- **Sign-in:** a narrow panel in the middle. In the demo it keeps its "off" text.
- **Error (new):** `templates/error.html`, which Spring Boot uses for errors. It shows the status, a sentence and a
  link back to the issues, and nothing from the exception.

### Next in queue

- **The data:** after a decision, `ReviewController` adds the first issue of `reviews.queue(REPO).waiting()` to the
  model. `IssuesController.detail` does the same when the issue already has a decision.
  - The decided issue is no longer in `waiting`, so the first one is the next least certain issue.
- **The review panel:**
  - with a next issue, it shows "Next in queue → #N title" under the decision;
  - with none, it shows "The review queue is empty."
- **Without JavaScript,** the form already redirects to the issue page, which shows the same link.

### A failed action

- **Today it fails silently.** htmx doesn't swap a 4xx or 5xx answer, so the button seems to do nothing. One example
  is `ReviewController`'s 409 when someone else decided first.
- **The fix:** a few lines of JavaScript in `static/js/notice.js` listen to htmx's `htmx:responseError` event. They
  put the reason into a `#notice` area at the top of `main`, with `textContent`, so nothing is read as HTML.
  - This replaces the first idea, an `htmx-config` meta tag with `responseHandling`. htmx 2.0.11 supports that, but it
    can't tell a plain-text answer from an HTML one.
- **A plain-text answer** is shown as it is. It is a one-line reason the app wrote itself, such as
  `ReviewController`'s refusals, never issue text.
- **Any other answer** is never pasted into the notice. Examples are the new error page, or Spring Security's 403 when
  a session has expired. Then the notice shows a fixed line with the status: "That didn't work (403). Reload the page
  and try again." (The designer's call.)
- **A server that can't be reached** (`htmx:sendError`) gets "Can't reach the server. Check the connection and try
  again."

## Testing

- **Update the web tests'** expected HTML.
- **Add tests for:**
  - "Next in queue", both with an issue and with an empty queue;
  - the error page;
  - the tabs on the issue page.
- **Check in the browser:** every page at 1280 px and at 375 px, as a signed-in reviewer locally and in demo mode. On
  every page, `scrollWidth` equals the width.
- **`verify` is green.**

## Docs

- **ROADMAP:**
  - add **P8.7 UI redesign**; Final README becomes P8.8, and API docs P8.9;
  - Phase 8 then has 9 steps, and the core total is 70.
- **ADR-0016:** a short decision record for the own stylesheet with tokens instead of a framework. It extends
  ADR-0006.
- **narachnik:** notes with .NET comparisons.

## Left to the builder

- The exact colour and spacing values, within the tokens.
- The markup inside each component.
- The test names, and how the tests are split up.
