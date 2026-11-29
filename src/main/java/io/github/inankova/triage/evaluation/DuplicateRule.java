package io.github.inankova.triage.evaluation;

/** Which rule of EVALUATION §2.3 found a duplicate's original. */
public enum DuplicateRule {
    /** Rule 1: "duplicate of #N" or a link to another Spring Boot issue, in any comment. */
    DUPLICATE_OF,
    /** Rule 2: another "#N" reference, in a comment written by a maintainer. */
    MAINTAINER_REFERENCE
}
