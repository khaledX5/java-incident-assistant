package io.github.khaledx5.incidentassistant.knowledge.web;

import io.github.khaledx5.incidentassistant.knowledge.application.DocumentPublisher;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Takes in runbooks and postmortems. */
@RestController
@RequestMapping("/api/v1/documents")
class DocumentController {

    private final DocumentPublisher documents;

    DocumentController(DocumentPublisher documents) {
        this.documents = documents;
    }

    /** Creates or replaces a document. Answers before it is searchable: indexing happens in the background. */
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void submit(
            @PathVariable
                    @Size(max = 100)
                    @Pattern(regexp = KnowledgeDocument.SLUG, message = SubmitDocumentRequest.SLUG_MESSAGE)
                    String id,
            @Valid @RequestBody SubmitDocumentRequest request) {
        if (id.equals(request.amends())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A document cannot amend itself.");
        }
        if (request.effectiveFrom() != null && request.amends() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "effectiveFrom is only possible together with amends.");
        }
        documents.publish(request.toDocument(id));
    }
}
