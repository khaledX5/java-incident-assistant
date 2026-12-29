package io.github.khaledx5.incidentassistant.evaluation;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentIndexer;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** The sample runbooks, postmortems, questions and alerts in {@code src/test/resources/evaluation}. */
final class EvaluationData {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private EvaluationData() {}

    static List<KnowledgeDocument> documents() {
        return Arrays.stream(JSON.readValue(read("documents.json"), DocumentEntry[].class))
                .map(DocumentEntry::toDocument)
                .toList();
    }

    static void indexDocuments(DocumentIndexer indexer) {
        documents().forEach(document -> indexer.index(document, Instant.EPOCH));
    }

    static List<Question> questions() {
        return List.of(JSON.readValue(read("questions.json"), Question[].class));
    }

    static List<LabelledAlert> alerts() {
        return List.of(JSON.readValue(read("alerts.json"), LabelledAlert[].class));
    }

    /** Alerts that no document covers, although there are documents about the same technology. */
    static List<LabelledAlert> nearMisses() {
        return List.of(JSON.readValue(read("near-misses.json"), LabelledAlert[].class));
    }

    /** Alerts that need two documents. */
    static List<SplitAlert> splitAlerts() {
        return List.of(JSON.readValue(read("split-alerts.json"), SplitAlert[].class));
    }

    /** Not part of {@link #documents()}, so that the other results do not depend on them. */
    static List<Amendment> amendments() {
        return List.of(JSON.readValue(read("amendments.json"), Amendment[].class));
    }

    private static String read(String name) {
        try (InputStream file = EvaluationData.class.getResourceAsStream("/evaluation/" + name)) {
            if (file == null) {
                throw new IllegalStateException("Missing evaluation file " + name);
            }
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private record DocumentEntry(String id, DocumentType type, String service, String title) {

        KnowledgeDocument toDocument() {
            return new KnowledgeDocument(id, type, title, service, read("documents/" + id + ".md"));
        }
    }
}
