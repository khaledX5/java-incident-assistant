package io.github.khaledx5.incidentassistant.incident.web;

import io.github.khaledx5.incidentassistant.incident.application.AlertNotQueuedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Answers with a 5xx status when an alert was not queued, because Alertmanager only retries those. */
@RestControllerAdvice(assignableTypes = AlertController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class AlertExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AlertExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handleNotQueued(AlertNotQueuedException ex) {
        log.error("An alert could not be queued", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "The alerts could not be accepted right now. Send them again shortly.");
        problem.setTitle("Alerts not queued");
        return problem;
    }
}
