package io.github.khaledx5.incidentassistant.evaluation;

import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A document that changes the fix in one of the sample documents, without repeating what the problem is.
 *
 * @param alert name of the covered alert that needs it
 * @param fix pattern of the new fix
 * @param oldFix pattern of the fix it replaces, but not of a warning against it
 */
record Amendment(
        String id,
        String amends,
        String service,
        String title,
        String content,
        String alert,
        String fix,
        String oldFix) {

    KnowledgeDocument toDocument() {
        return new KnowledgeDocument(
                id, DocumentType.RUNBOOK, title, service, content, Optional.of(amends), Optional.empty());
    }

    /** The alert, now expecting the new fix. */
    LabelledAlert findAlert(List<LabelledAlert> alerts) {
        return alerts.stream()
                .filter(candidate -> candidate.name().equals(alert))
                .findFirst()
                .orElseThrow()
                .withFix(fix);
    }

    boolean repeatsOldFix(String text) {
        return Pattern.compile(oldFix, Pattern.CASE_INSENSITIVE).matcher(text).find();
    }
}
