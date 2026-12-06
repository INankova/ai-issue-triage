# ADR-0016: An own stylesheet with design tokens, not a CSS framework

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

[ADR-0006](0006-server-side-ui-thymeleaf-htmx.md) chose Thymeleaf and htmx with "minimal CSS (one small classless or utility stylesheet)" and no JavaScript build step. By P8.6 the pages worked on a phone and with a screen reader, but they still looked like unstyled HTML. The README's screenshots come next (P8.8), and the demo is what a recruiter clicks first, so P8.7 redesigns every page ([the design](../specs/2026-12-06-ui-redesign.md)).

The design asks for more than a classless stylesheet gives:

- the model's category must never look like a human's: a violet chip with a ✦ against a neutral chip with a border;
- a status as a coloured dot with words, number tiles, a segmented control, panels, and a confidence bar;
- the issue page in two columns with tabs, which stacks in a different order on a phone.

The constraints stay those of ADR-0006: no build step, one deployable, and every line explainable by the author.

## Decision

**One stylesheet of our own, `static/css/app.css`, built on design tokens.**

- **Tokens:** colours, spacing (4 to 32 px), radii and font sizes are CSS custom properties at the top of the file. A component uses a token, never a raw value, so a change of colour or spacing happens in one place.
- **Components:** a handful of classes the templates share: `.panel`, `.chip-model`, `.chip-human`, `.chip`, `.status`, `.tiles`, `.segmented`, `.btn`, `.verdict`, `.meter`, `.notice` and `.empty`. A template names what a thing is, not how it looks.
- **No JavaScript for layout:** the issue page's tabs are radio inputs that CSS shows and hides. The only script besides htmx is `notice.js`, which shows why an htmx action failed.
- ADR-0006 still holds, except that the stylesheet is no longer small or classless: it is about 480 lines.

## Alternatives considered

| Option | Pros | Cons |
|---|---|---|
| **Own stylesheet with design tokens** (chosen) | Fits ADR-0006 with no dependency and no build step. The look is made for this app, and every line can be explained. | More work than a framework. Buttons, fields and tables have to be styled by hand. |
| Bootstrap 5 (as a webjar) | Buttons, forms, tables and a grid come ready-made and well tested. | A generic look that reads as "Bootstrap". The templates fill with its classes, and it is a large dependency to explain for the few components used. |
| Pico.css | Classless: plain HTML looks good with no classes, close to ADR-0006's first idea. | It styles elements, not meanings, so the model's chip and the human's would need our own classes anyway. Its look is just as recognisable. |
| Tailwind CSS | Fast to style in the template, and a popular skill. | It needs a build step, which ADR-0006 rules out. Utility classes would also hide the design's few ideas in long class lists. |

## Consequences

- Easier: a new page reuses the components, and the tokens keep it consistent. The templates stay readable, and the stylesheet has no version to upgrade.
- Harder: anything new, such as a dark mode or a date picker, is ours to build. Browser quirks are ours to find.
- Every visible change still goes through the live check at 1280 and 375 px, since no framework's tests cover our CSS.
