package io.github.inankova.triage.web;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * The title and description at the top of the OpenAPI description and Swagger UI (ROADMAP P8.9). springdoc builds the
 * rest from the controllers; {@code springdoc.paths-to-match} in {@code application.yml} says which of them it lists.
 *
 * <p>The server is relative, so Swagger UI's "Try it out" calls the address the page came from. springdoc would
 * otherwise write the address the app sees, and behind the demo host's proxy that is {@code http}, which a browser on
 * the {@code https} page refuses to call.
 */
@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(
        info =
                @Info(
                        title = "AI Issue Triage API",
                        version = "1",
                        description = "A read-only JSON API over what the pages show: the classified issues"
                                + " of spring-projects/spring-boot and the eval runs. It writes nothing:"
                                + " accepting or correcting a label stays on the pages, behind a reviewer's"
                                + " sign-in. It returns no issue text; each issue links to GitHub instead."),
        servers = @Server(url = "/", description = "This app"))
class ApiDocsConfiguration {}
