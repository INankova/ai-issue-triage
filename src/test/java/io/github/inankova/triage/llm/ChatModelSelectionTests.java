package io.github.inankova.triage.llm;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

/**
 * With both the Ollama and the Anthropic starters on the classpath (P3.9), a run without a provider profile, like the
 * import or datasets commands, must still get exactly one chat model. The made-up profile here stands for such a
 * command: it replaces the default {@code local} profile, so only {@code application.yml} decides.
 */
@SpringBootTest(properties = "spring.profiles.active=no-provider")
@Import(TestcontainersConfiguration.class)
class ChatModelSelectionTests {

    private final ApplicationContext context;

    ChatModelSelectionTests(@Autowired ApplicationContext context) {
        this.context = context;
    }

    @Test
    void startsOnlyTheOllamaChatModelWithoutAProviderProfile() {
        assertThat(context.getBeansOfType(ChatModel.class)).hasSize(1);
        assertThat(context.getBean(ChatModel.class)).isInstanceOf(OllamaChatModel.class);
    }
}
