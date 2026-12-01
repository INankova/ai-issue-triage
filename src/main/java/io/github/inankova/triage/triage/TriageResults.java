package io.github.inankova.triage.triage;

import java.util.List;
import java.util.Optional;

/** Reads saved classifications back, for the review pages (ROADMAP P4.1). */
public interface TriageResults {

    /** The newest classification of every classified issue in the repository, highest issue number first. */
    List<TriagedIssue> list(String repo, TriageFilter filter);

    /** An issue with all its classifications, or empty if it was never classified. */
    Optional<TriagedIssueDetail> find(String repo, int number);
}
