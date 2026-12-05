package io.github.inankova.triage.replies.internal;

/**
 * The fixed reply to an issue classified as a {@code QUESTION} (DESIGN §10, ROADMAP P7.2). Spring Boot's maintainers
 * answer questions with a polite pointer to Stack Overflow, so no model is needed. Changing the text means a new version,
 * as with prompts, so every stored draft says which text it holds.
 */
final class StackOverflowReply {

    static final String VERSION = "stack-overflow-v1";

    static final String BODY = """
            Thanks for getting in touch. This looks like a question rather than a bug report or an enhancement request. \
            We use GitHub issues for bugs and enhancements only, so please ask it on \
            [Stack Overflow](https://stackoverflow.com/questions/tagged/spring-boot) with the `spring-boot` tag, where \
            many more people can help.

            If you post it there, a link to it here helps others who find this issue. If you think this is a bug after \
            all, please add the details that show it and we can take another look.""";

    private StackOverflowReply() {}
}
