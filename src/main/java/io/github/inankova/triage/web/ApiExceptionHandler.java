package io.github.inankova.triage.web;

import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Answers the JSON API's errors as Problem Details (RFC 9457, {@code application/problem+json}) (ROADMAP P8.9).
 *
 * <p>Spring's base class already turns a {@link org.springframework.web.server.ResponseStatusException} and a path
 * variable that isn't a number into one. This class only limits it to the API's controllers, so the HTML pages keep
 * their own error page.
 */
@RestControllerAdvice(assignableTypes = {IssuesApiController.class, EvalRunsApiController.class})
class ApiExceptionHandler extends ResponseEntityExceptionHandler {}
