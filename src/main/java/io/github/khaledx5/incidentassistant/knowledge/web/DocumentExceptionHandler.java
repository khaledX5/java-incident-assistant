package io.github.khaledx5.incidentassistant.knowledge.web;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentNotQueuedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Problem documents for errors only this module has. Runs before the general handler's catch-all. */
@RestControllerAdvice(assignableTypes = DocumentController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class DocumentExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(DocumentExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handleNotQueued(DocumentNotQueuedException ex) {
        log.error("A document could not be queued", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "The document could not be accepted right now. Send it again shortly.");
        problem.setTitle("Document not queued");
        return problem;
    }
}
