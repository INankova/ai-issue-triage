package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.inankova.triage.evaluation.ReplyCase.Status;
import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.replies.ReplyKind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The score files of the reply eval hold issue numbers and 0/1 scores only (CLAUDE.md, ROADMAP P7.4). */
class ReplyScoreFilesTests {

    private static final List<ReplyCase> CASES = List.of(
            new ReplyCase(500, Category.BUG, Status.SCORED, ReplyKind.ANSWER, new ReplyScores(true, false, true)),
            new ReplyCase(501, Category.QUESTION, Status.INVALID_DRAFT, null, null),
            new ReplyCase(502, Category.DOCUMENTATION, Status.UNSCORED, ReplyKind.NEEDS_INFO, null),
            new ReplyCase(
                    503,
                    Category.QUESTION,
                    Status.SCORED,
                    ReplyKind.STACK_OVERFLOW,
                    new ReplyScores(true, true, true)));

    @TempDir
    Path folder;

    @Test
    void writesTheJudgesScoresAsZeroOrOne() throws IOException {
        Path csv = folder.resolve(ReplyScoreFiles.JUDGE_SCORES);

        ReplyScoreFiles.writeJudgeScores(CASES, csv);

        assertThat(Files.readString(csv)).isEqualTo("""
                        number,category,status,kind,grounded,cites,correct,appropriate
                        500,BUG,SCORED,ANSWER,1,1,0,1
                        501,QUESTION,INVALID_DRAFT,,0,0,0,0
                        502,DOCUMENTATION,UNSCORED,NEEDS_INFO,,,,
                        503,QUESTION,SCORED,STACK_OVERFLOW,1,1,1,1
                        """);
        assertThat(ReplyScoreFiles.readJudgeScores(csv))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        500, new ReplyScores(true, false, true),
                        503, new ReplyScores(true, true, true)));
    }

    @Test
    void writesAnEmptyFormForTheRepliesTheJudgeScored() throws IOException {
        Path csv = folder.resolve(ReplyScoreFiles.HUMAN_SCORES);

        ReplyScoreFiles.writeHumanForm(CASES, csv);

        assertThat(Files.readString(csv)).isEqualTo("""
                        number,grounded,correct,appropriate
                        500,,,
                        503,,,
                        """);
    }

    @Test
    void readsTheFilledInRowsAndSkipsEmptyOnes() throws IOException {
        Path csv = folder.resolve(ReplyScoreFiles.HUMAN_SCORES);
        // Notepad may save with a byte order mark, and a spreadsheet may end the last line differently.
        Files.writeString(csv, "﻿number,grounded,correct,appropriate\r\n500,1,0,1\r\n503,,,\r\n");

        assertThat(ReplyScoreFiles.readHumanScores(csv))
                .containsExactlyEntriesOf(Map.of(500, new ReplyScores(true, false, true)));
    }

    @Test
    void refusesAPartlyFilledRowOrAnotherValue() throws IOException {
        Path partly = folder.resolve("partly.csv");
        Files.writeString(partly, "number,grounded,correct,appropriate\n500,1,,0\n");
        Path other = folder.resolve("other.csv");
        Files.writeString(other, "number,grounded,correct,appropriate\n500,1,yes,0\n");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> ReplyScoreFiles.readHumanScores(partly))
                .withMessageContaining("#500");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ReplyScoreFiles.readHumanScores(other))
                .withMessageContaining("#500");
    }

    @Test
    void refusesAFileThatIsNotAScoreForm() throws IOException {
        Path csv = folder.resolve("dev.csv");
        Files.writeString(csv, "number,category,regression\n500,BUG,false\n");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> ReplyScoreFiles.readHumanScores(csv))
                .withMessageContaining("dev.csv");
    }
}
