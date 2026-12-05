package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.evaluation.ReplyCase.Status;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The score files of the reply eval (ROADMAP P7.4): the judge's scores, and a form for a person to score the same
 * replies. They hold issue numbers and 0/1 scores only (CLAUDE.md); the replies themselves are in {@code review.md},
 * which stays in the git-ignored {@code eval-output/}.
 */
public final class ReplyScoreFiles {

    public static final String JUDGE_SCORES = "judge-scores.csv";

    public static final String HUMAN_SCORES = "human-scores.csv";

    private static final String JUDGE_HEADER = "number,category,status,kind,grounded,cites,correct,appropriate";

    private static final String HUMAN_HEADER = "number,grounded,correct,appropriate";

    private ReplyScoreFiles() {}

    /** One row per issue: an invalid draft scores 0 everywhere, an unscored reply has empty scores. */
    public static void writeJudgeScores(List<ReplyCase> cases, Path csv) throws IOException {
        StringBuilder text = new StringBuilder(JUDGE_HEADER).append('\n');
        for (ReplyCase reply : cases) {
            text.append(reply.number())
                    .append(',')
                    .append(reply.category())
                    .append(',')
                    .append(reply.status())
                    .append(',')
                    .append(reply.kind() == null ? "" : reply.kind())
                    .append(',')
                    .append(
                            switch (reply.status()) {
                                case SCORED ->
                                    "%s,1,%s,%s"
                                            .formatted(
                                                    bit(reply.scores().grounded()),
                                                    bit(reply.scores().correct()),
                                                    bit(reply.scores().appropriate()));
                                case INVALID_DRAFT -> "0,0,0,0";
                                case UNSCORED -> ",,,";
                            })
                    .append('\n');
        }
        Files.writeString(csv, text);
    }

    /** The judge's scores written by {@link #writeJudgeScores}, for the replies it scored. */
    public static Map<Integer, ReplyScores> readJudgeScores(Path csv) throws IOException {
        Map<Integer, ReplyScores> scores = new LinkedHashMap<>();
        for (String[] fields : rows(csv, JUDGE_HEADER)) {
            if (Status.valueOf(fields[2]) == Status.SCORED) {
                scores.put(
                        Integer.parseInt(fields[0]),
                        new ReplyScores(fields[4].equals("1"), fields[6].equals("1"), fields[7].equals("1")));
            }
        }
        return scores;
    }

    /** An empty form with one row for each reply the judge scored; a person fills in 0 or 1. */
    public static void writeHumanForm(List<ReplyCase> cases, Path csv) throws IOException {
        StringBuilder text = new StringBuilder(HUMAN_HEADER).append('\n');
        for (ReplyCase reply : cases) {
            if (reply.status() == Status.SCORED) {
                text.append(reply.number()).append(",,,\n");
            }
        }
        Files.writeString(csv, text);
    }

    /**
     * The rows a person filled in. A row left empty wasn't scored and is skipped, so scoring part of the replies is
     * fine.
     *
     * @throws IllegalArgumentException for a row that is only partly filled in, or holds anything but 0 or 1
     */
    public static Map<Integer, ReplyScores> readHumanScores(Path csv) throws IOException {
        Map<Integer, ReplyScores> scores = new LinkedHashMap<>();
        for (String[] fields : rows(csv, HUMAN_HEADER)) {
            List<String> values = List.of(fields[1].strip(), fields[2].strip(), fields[3].strip());
            if (values.stream().allMatch(String::isEmpty)) {
                continue;
            }
            if (!values.stream().allMatch(value -> value.equals("0") || value.equals("1"))) {
                throw new IllegalArgumentException(
                        "The row for #" + fields[0] + " in " + csv + " must have 0 or 1 in every column, or nothing");
            }
            scores.put(
                    Integer.parseInt(fields[0].strip()),
                    new ReplyScores(
                            values.get(0).equals("1"),
                            values.get(1).equals("1"),
                            values.get(2).equals("1")));
        }
        return scores;
    }

    /** The rows after the header, each split into its fields, empty ones included. */
    private static List<String[]> rows(Path csv, String header) throws IOException {
        List<String> lines = Files.readAllLines(csv);
        String first = lines.isEmpty() ? "" : lines.getFirst().replace("﻿", ""); // Notepad's byte order mark
        if (!first.strip().equals(header)) {
            throw new IllegalArgumentException(csv + " is not a score file: its first line should be " + header);
        }
        int columns = header.split(",").length;
        List<String[]> rows = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) {
                continue;
            }
            String[] fields = line.split(",", -1); // -1 keeps the empty fields at the end
            if (fields.length != columns) {
                throw new IllegalArgumentException(
                        "The row for #" + fields[0] + " in " + csv + " should have " + columns + " columns");
            }
            rows.add(fields);
        }
        return rows;
    }

    private static String bit(boolean value) {
        return value ? "1" : "0";
    }
}
