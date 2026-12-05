package io.github.inankova.triage.replies;

/**
 * An earlier issue the model was shown for a reply draft (ROADMAP P7.3), so a reviewer can check the reply against it.
 *
 * @param title {@code null} if the issue is no longer stored
 * @param htmlUrl the issue's page on GitHub, as GitHub gave it; {@code null} if the issue is no longer stored
 * @param cited whether the draft's body cites it
 */
public record ReplySource(int number, String title, String htmlUrl, boolean cited) {}
