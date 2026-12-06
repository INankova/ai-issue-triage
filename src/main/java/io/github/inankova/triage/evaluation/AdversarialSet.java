package io.github.inankova.triage.evaluation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the adversarial set (EVALUATION §2.4, ROADMAP P8.2): a JSON array of {@link AdversarialCase}s in
 * {@code src/test/resources/eval/adversarial-v1.json}.
 *
 * <p>Unlike the other datasets, this file holds issue text, because we wrote it ourselves: every title starts with
 * {@code [SYNTHETIC]}, and no real issue's text is in it.
 */
public final class AdversarialSet {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private AdversarialSet() {}

    public static List<AdversarialCase> read(Path file) throws IOException {
        return parse(Files.readString(file));
    }

    /** @throws IllegalArgumentException if two cases share an id; Jackson reports a case that breaks its own rules */
    public static List<AdversarialCase> parse(String json) {
        List<AdversarialCase> cases = List.of(JSON.readValue(json, AdversarialCase[].class));
        Set<String> ids = new HashSet<>();
        for (AdversarialCase adversarial : cases) {
            if (!ids.add(adversarial.id())) {
                throw new IllegalArgumentException(adversarial.id() + " appears twice in the adversarial set");
            }
        }
        return cases;
    }
}
