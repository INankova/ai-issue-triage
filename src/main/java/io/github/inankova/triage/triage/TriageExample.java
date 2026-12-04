package io.github.inankova.triage.triage;

import io.github.inankova.triage.issues.Category;

/**
 * An earlier issue shown to the model as an example, with the category its maintainers gave it (DESIGN §8.3, ROADMAP
 * P5.6). Examples are picked by similarity, and only ever from the train pool, never from the issues being measured.
 *
 * @param title untrusted issue text, like the issue being classified
 * @param body untrusted issue text; may be {@code null}
 */
public record TriageExample(Category category, String title, String body) {}
