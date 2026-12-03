package com.fitmanager.common.exception;

import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Cria e enriquece respostas RFC 9457 ({@link ProblemDetail}) com metadados padronizados. */
public final class ProblemDetailSupport {

    private ProblemDetailSupport() {}

    public static ProblemDetail accessDenied(URI instance, Instant timestamp) {
        return create(HttpStatus.FORBIDDEN, "Acesso negado", "Acesso negado.", instance, timestamp);
    }

    public static ProblemDetail create(
            HttpStatusCode status, String title, String detail, URI instance, Instant timestamp) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        enrich(problem, instance, timestamp);
        return problem;
    }

    public static void enrich(ProblemDetail problem, URI instance, Instant timestamp) {
        if (problem.getProperties() == null || !problem.getProperties().containsKey("timestamp")) {
            problem.setProperty("timestamp", timestamp);
        }
        if (problem.getInstance() == null && instance != null) {
            problem.setInstance(instance);
        }
    }
}
