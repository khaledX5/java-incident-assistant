package io.github.khaledx5.incidentassistant.knowledge.domain;

/**
 * A chunk that matched a search, with what is needed to cite it.
 *
 * @param id identifies the chunk until its document is indexed again
 * @param section the headings above the text, see {@link Chunk#section()}
 * @param similarity how close its meaning is to the question, as cosine similarity: at most 1, and
 *     comparable between searches. Known for every chunk, also for one that was found by its words.
 * @param score how well it matched, higher is better. Only comparable with scores from the same kind
 *     of search.
 */
public record FoundChunk(
        long id, String documentId, String title, String section, String text, double similarity, double score) {
    FoundChunk withScore(double newScore) {
        return new FoundChunk(id, documentId, title, section, text, similarity, newScore);
    }
}
