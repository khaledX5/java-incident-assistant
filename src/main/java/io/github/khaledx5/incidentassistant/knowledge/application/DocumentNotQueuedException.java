package io.github.khaledx5.incidentassistant.knowledge.application;

/** The document was not accepted for indexing because the queue could not be reached in time. */
public class DocumentNotQueuedException extends RuntimeException {

    public DocumentNotQueuedException(String documentId, Throwable cause) {
        super("Could not queue document " + documentId, cause);
    }
}
