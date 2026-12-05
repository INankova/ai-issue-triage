package io.github.inankova.triage.ingestion;

/** What became of a GitHub webhook delivery (ROADMAP P6.4); the endpoint answers each with its own HTTP status. */
public enum WebhookOutcome {

    /** A sync of the issue was queued: {@code 202 Accepted}. */
    QUEUED,

    /** This delivery was queued before, and GitHub sent it again: {@code 202 Accepted} too, as the first time. */
    DUPLICATE,

    /** A valid delivery we don't act on, such as {@code ping} or an issue being assigned: {@code 204 No Content}. */
    IGNORED,

    /** No secret is set, or the signature is missing or wrong: {@code 401 Unauthorized}. */
    UNAUTHORIZED,

    /** Signed, but without a delivery id or without the fields we read: {@code 400 Bad Request}. */
    MALFORMED
}
