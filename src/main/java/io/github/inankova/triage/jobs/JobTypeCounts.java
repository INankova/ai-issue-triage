package io.github.inankova.triage.jobs;

/** How many jobs of one type are in each status, for the admin page (ROADMAP P6.2). */
public record JobTypeCounts(String type, long pending, long running, long done, long dead) {}
