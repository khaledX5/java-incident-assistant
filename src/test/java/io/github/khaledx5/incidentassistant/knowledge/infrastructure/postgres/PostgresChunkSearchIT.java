package io.github.khaledx5.incidentassistant.knowledge.infrastructure.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.knowledge.application.EmbeddedChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.Chunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.DocumentType;
import io.github.khaledx5.incidentassistant.knowledge.domain.FoundChunk;
import io.github.khaledx5.incidentassistant.knowledge.domain.KnowledgeDocument;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, PostgresKnowledgeStore.class, PostgresChunkSearch.class})
class PostgresChunkSearchIT {

    private static final Instant NOW = Instant.parse("2026-07-15T12:00:00Z");
    private static final int DIMENSIONS = 384;
    private static final Optional<String> ANY_SERVICE = Optional.empty();

    @Autowired
    private PostgresKnowledgeStore store;

    @Autowired
    private PostgresChunkSearch search;

    @Test
    void ordersChunksByMeaning() {
        store("checkout-db", "checkout", chunk(0, "far", 0, 1), chunk(1, "near", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "between", 1, 1));

        List<FoundChunk> found = search.byMeaning(vector(1, 0), ANY_SERVICE, 10, NOW);

        assertThat(found).extracting(FoundChunk::text).containsExactly("near", "between", "far");
        assertThat(found.getFirst().score()).isCloseTo(1, within(1e-6));
        assertThat(found.getLast().score()).isCloseTo(0, within(1e-6));
    }

    @Test
    void returnsWhatIsNeededToCiteAChunk() {
        store("checkout-db", "checkout", chunk(0, "Delete old files.", 1, 0));

        FoundChunk found = search.byMeaning(vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(found.id()).isPositive();
        assertThat(found.documentId()).isEqualTo("checkout-db");
        assertThat(found.title()).isEqualTo("Title of checkout-db");
        assertThat(found.section()).isEqualTo("Mitigation > Fix");
    }

    @Test
    void looksOnlyAtTheRequestedService() {
        store("checkout-db", "checkout", chunk(0, "near", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "far", 0, 1));

        assertThat(search.byMeaning(vector(1, 0), Optional.of("gateway"), 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("far");
        assertThat(search.byMeaning(vector(1, 0), Optional.of("unknown"), 10, NOW))
                .isEmpty();
    }

    @Test
    void returnsNoMoreThanTheLimit() {
        store("checkout-db", "checkout", chunk(0, "near", 1, 0), chunk(1, "far", 0, 1));

        assertThat(search.byMeaning(vector(1, 0), ANY_SERVICE, 1, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("near");
    }

    @Test
    void findsAnExactTokenInsideALongAlert() {
        store("checkout-db", "checkout", chunk(0, "SQLSTATE 53100 means the disk is full.", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "Renew the certificate.", 0, 1));

        assertThat(search.byWords(
                        "checkout-7f9 failed at 03:12 with SQLSTATE 53100 (attempt 3)",
                        vector(1, 0),
                        ANY_SERVICE,
                        10,
                        NOW))
                .extracting(FoundChunk::text)
                .containsExactly("SQLSTATE 53100 means the disk is full.");
    }

    @Test
    void ranksAChunkWithMoreOfTheWordsHigher() {
        store(
                "checkout-db",
                "checkout",
                chunk(0, "The disk is slow.", 1, 0),
                chunk(1, "The disk is full of old WAL segments.", 1, 0));

        assertThat(search.byWords("disk full WAL", vector(1, 0), ANY_SERVICE, 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("The disk is full of old WAL segments.", "The disk is slow.");
    }

    @Test
    void alsoFindsTheWordsOfTheTitleAndTheSection() {
        store("checkout-db", "checkout", chunk(0, "Restart it.", 1, 0));

        assertThat(search.byWords("title", vector(1, 0), ANY_SERVICE, 10, NOW)).hasSize(1);
        assertThat(search.byWords("mitigations", vector(1, 0), ANY_SERVICE, 10, NOW))
                .hasSize(1);
    }

    @Test
    void appliesTheServiceAndTheLimitToWordsToo() {
        store("checkout-db", "checkout", chunk(0, "disk one", 1, 0), chunk(1, "disk two", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "disk three", 0, 1));

        assertThat(search.byWords("disk", vector(1, 0), Optional.of("gateway"), 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("disk three");
        assertThat(search.byWords("disk", vector(1, 0), ANY_SERVICE, 2, NOW)).hasSize(2);
    }

    @Test
    void tellsHowSimilarAChunkIsNoMatterHowItWasFound() {
        store("checkout-db", "checkout", chunk(0, "disk", 1, 1));

        double similarity = Math.sqrt(0.5);
        assertThat(search.byMeaning(vector(1, 0), ANY_SERVICE, 1, NOW)
                        .getFirst()
                        .similarity())
                .isCloseTo(similarity, within(1e-6));
        assertThat(search.byWords("disk", vector(1, 0), ANY_SERVICE, 1, NOW)
                        .getFirst()
                        .similarity())
                .isCloseTo(similarity, within(1e-6));
    }

    @Test
    void returnsTheDocumentOfAChunkInReadingOrder() {
        store(
                "checkout-db",
                "checkout",
                chunk(0, "symptoms", 0, 1),
                chunk(1, "diagnosis", 1, 1),
                chunk(2, "fix", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "other document", 1, 0));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "diagnosis", "fix");
    }

    @Test
    void keepsTheChunkItselfAndTheClosestOnesOfALongDocument() {
        store(
                "checkout-db",
                "checkout",
                chunk(0, "symptoms", 0, 1),
                chunk(1, "diagnosis", 1, 1),
                chunk(2, "fix", 1, 0));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 2, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "fix");
    }

    @Test
    void returnsADocumentWithItsAmendmentsWhicheverWasFound() {
        store("base", "checkout", chunk(0, "symptoms", 0, 1), chunk(1, "fix", 1, 1));
        storeAmendment("a-first", "base", chunkIn("Change", 0, "new fix", 1, 0));
        storeAmendment("b-second", "base", chunkIn("Change", 0, "newer fix", 1, 0));
        store("other", "checkout", chunk(0, "other document", 1, 0));
        storeAmendment("c-other", "other", chunkIn("Change", 0, "other fix", 1, 0));

        for (String found : List.of("symptoms", "newer")) {
            FoundChunk chunk =
                    search.byWords(found, vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();
            assertThat(search.documentOf(chunk, vector(1, 0), 10, NOW))
                    .extracting(FoundChunk::text, FoundChunk::amendment)
                    .containsExactly(
                            tuple("symptoms", false),
                            tuple("fix", false),
                            tuple("new fix", true),
                            tuple("newer fix", true));
        }
    }

    /** Leaving it out would present the text it corrects as valid. */
    @Test
    void keepsAPassageOfTheAmendmentWhenThereIsNoRoomForAll() {
        store("base", "checkout", chunk(0, "symptoms", 1, 0), chunk(1, "diagnosis", 1, 0), chunk(2, "fix", 1, 0));
        storeAmendment("amendment", "base", chunkIn("Change", 0, "new fix", 0, 1), chunkIn("Change", 1, "note", -1, 0));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 3, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "diagnosis", "new fix");
    }

    /** In the answer evaluation the model repeated the old fix, also when it was told that it is replaced. */
    @Test
    void leavesOutTheSectionsThatAnAmendmentWritesAnew() {
        store(
                "base",
                "checkout",
                chunkIn("Symptoms", 0, "symptoms", 1, 0),
                chunkIn("Mitigation", 1, "old fix", 1, 0),
                chunkIn("Mitigation > Later", 2, "old step", 1, 0),
                chunkIn("Mitigations", 3, "similar name", 1, 0));
        storeAmendment("amendment", "base", chunkIn("mitigation", 0, "new fix", 0, 1));
        storeAmendment("later", "base", chunkIn("Mitigation", 0, "newer fix", 0, 1));

        for (String found : List.of("symptoms", "old", "newer")) {
            FoundChunk chunk =
                    search.byWords(found, vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();
            assertThat(search.documentOf(chunk, vector(1, 0), 4, NOW))
                    .extracting(FoundChunk::text)
                    .containsExactly("symptoms", "similar name", "new fix", "newer fix");
        }
    }

    /** The old fix is gone by then, so the engineer would get none at all. */
    @Test
    void keepsTheNewSectionWhenThereIsNoRoomForAll() {
        store(
                "base",
                "checkout",
                chunkIn("Symptoms", 0, "symptoms", 1, 0),
                chunkIn("Diagnosis", 1, "diagnosis", 1, 0),
                chunkIn("Mitigation", 2, "old fix", 0, 1));
        storeAmendment(
                "amendment", "base", chunkIn("Why", 0, "reason", 1, 0), chunkIn("Mitigation", 1, "new fix", 0, 1));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 3, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "reason", "new fix");
    }

    @Test
    void doesNotTakeTheTitleOfTheDocumentForASectionThatIsWrittenAnew() {
        store(
                "base",
                "checkout",
                chunkIn("Disk full > Symptoms", 0, "symptoms", 1, 0),
                chunkIn("Disk full > Mitigation", 1, "old fix", 1, 0));
        storeAmendment(
                "amendment",
                "base",
                chunkIn("Disk full", 0, "Changed in June.", 1, 0),
                chunkIn("Disk full > Mitigation", 1, "new fix", 1, 0));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "Changed in June.", "new fix");
    }

    /** Otherwise an alert that only resembled the old section would be refused from then on. */
    @Test
    void countsANewSectionAsSimilarAsTheOneItReplaces() {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 0, 1), chunkIn("Mitigation", 1, "old fix", 1, 0));
        storeAmendment("amendment", "base", chunkIn("Mitigation", 0, "new fix", 0, 1));
        FoundChunk oldFix =
                search.byWords("old", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        FoundChunk newFix = search.documentOf(oldFix, vector(1, 0), 10, NOW).getLast();

        assertThat(newFix.text()).isEqualTo("new fix");
        assertThat(newFix.similarity()).isCloseTo(1, within(1e-6));
    }

    /** Text above the first heading has no name that could say what it replaces. */
    @Test
    void replacesNothingWithTextThatHasNoHeading() {
        store("base", "checkout", chunkIn("", 0, "introduction", 1, 0));
        storeAmendment("amendment", "base", chunkIn("", 0, "new fix", 0, 1));
        FoundChunk introduction = search.byWords("introduction", vector(1, 0), ANY_SERVICE, 1, NOW)
                .getFirst();

        assertThat(search.documentOf(introduction, vector(1, 0), 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("introduction", "new fix");
    }

    @Test
    void findsAnAmendmentWhoseBaseDocumentIsNotIndexedYet() {
        storeAmendment("amendment", "base", chunkIn("Change", 0, "new fix", 1, 0));
        FoundChunk fix = search.byMeaning(vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(fix, vector(1, 0), 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("new fix");
    }

    /** The ids are in the opposite order of the dates, so that sorting by id cannot pass. */
    @Test
    void keepsOnlyTheNewestVersionOfASection() {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 1, 0), chunkIn("Mitigation", 1, "old fix", 1, 0));
        storeAmendment("d-undated", "base", chunkIn("Mitigation", 0, "undated fix", 0, 1));
        storeAmendment(
                "c-may",
                "base",
                "2026-05-01T00:00:00Z",
                chunkIn("Mitigation", 0, "may fix", 0, 1),
                chunkIn("Prevention", 1, "may alarm", 0, 1));
        storeAmendment("b-june", "base", "2026-06-01T00:00:00Z", chunkIn("Mitigation", 0, "june fix", 0, 1));

        for (String found : List.of("symptoms", "old", "may", "june")) {
            List<FoundChunk> document = documentWith(found, NOW);
            assertThat(document).extracting(FoundChunk::text).containsExactly("symptoms", "may alarm", "june fix");
            assertThat(document).noneMatch(FoundChunk::contested);
            assertThat(document.getLast().similarity()).isCloseTo(1, within(1e-6));
        }
    }

    @Test
    void usesTheAmendmentThatWasValidAtThatTime() {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 1, 0), chunkIn("Mitigation", 1, "old fix", 1, 0));
        storeAmendment("may", "base", "2026-05-01T00:00:00Z", chunkIn("Mitigation", 0, "may fix", 0, 1));
        storeAmendment("june", "base", "2026-06-01T00:00:00Z", chunkIn("Mitigation", 0, "june fix", 0, 1));

        assertThat(documentWith("symptoms", Instant.parse("2026-04-30T23:59:59Z")))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "old fix");
        assertThat(documentWith("symptoms", Instant.parse("2026-05-31T23:59:59Z")))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "may fix");
        assertThat(documentWith("symptoms", Instant.parse("2026-06-01T00:00:00Z")))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "june fix");
    }

    @Test
    void findsNoAmendmentThatIsNotValidYet() {
        store("base", "checkout", chunk(0, "old fix", 0, 1));
        storeAmendment("next", "base", "2026-08-01T00:00:00Z", chunk(0, "next fix", 1, 0));

        assertThat(search.byMeaning(vector(1, 0), ANY_SERVICE, 10, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("old fix");
        assertThat(search.byWords("next", vector(1, 0), ANY_SERVICE, 10, NOW)).isEmpty();
        assertThat(search.closestElsewhere("other", vector(1, 0), NOW))
                .hasValueSatisfying(found -> assertThat(found.text()).isEqualTo("old fix"));
    }

    /** The part of an older change that the newer one does not write stays valid. */
    @Test
    void replacesOnlyThePartOfAnOlderAmendmentThatANewerOneWrites() {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 1, 0));
        storeAmendment(
                "may",
                "base",
                "2026-05-01T00:00:00Z",
                chunkIn("Mitigation", 0, "may fix", 1, 0),
                chunkIn("Mitigation > Later", 1, "may step", 1, 0));
        storeAmendment("june", "base", "2026-06-01T00:00:00Z", chunkIn("Mitigation > Later", 0, "june step", 1, 0));

        assertThat(documentWith("symptoms", NOW))
                .extracting(FoundChunk::text, FoundChunk::contested)
                .containsExactly(tuple("symptoms", false), tuple("may fix", false), tuple("june step", false));
    }

    @ParameterizedTest
    @CsvSource({"Mitigation, Mitigation", "Mitigation, Mitigation > Later", "Mitigation > Later, Mitigation"})
    void marksChangesOfTheSameDateThatWriteTheSameSection(String first, String second) {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 1, 0), chunkIn("Mitigation", 1, "old fix", 1, 0));
        storeAmendment(
                "a",
                "base",
                "2026-06-01T00:00:00Z",
                chunkIn(first, 0, "one fix", 1, 0),
                chunkIn("Prevention", 1, "alarm", 1, 0));
        storeAmendment("b", "base", "2026-06-01T00:00:00Z", chunkIn(second, 0, "other fix", 1, 0));

        assertThat(documentWith("symptoms", NOW))
                .filteredOn(FoundChunk::contested)
                .extracting(FoundChunk::text)
                .containsExactly("one fix", "other fix");
    }

    /** A warning about two changes that names one of them, or none, would be worse than a missing passage. */
    @Test
    void keepsBothSidesOfAContradictionWhenThereIsNoRoomForAll() {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 1, 0), chunkIn("Diagnosis", 1, "diagnosis", 1, 0));
        storeAmendment("a", "base", chunkIn("Why", 0, "reason a", 1, 0), chunkIn("Rollback", 1, "roll back", 0, 1));
        storeAmendment("b", "base", chunkIn("Who", 0, "reason b", 1, 0), chunkIn("Rollback", 1, "roll on", 0, 1));
        FoundChunk symptoms =
                search.byWords("symptoms", vector(1, 0), ANY_SERVICE, 1, NOW).getFirst();

        assertThat(search.documentOf(symptoms, vector(1, 0), 5, NOW))
                .extracting(FoundChunk::text)
                .containsExactly("symptoms", "reason a", "roll back", "reason b", "roll on");
    }

    /** The original may arrive last, or never. Until then the changes themselves show what the title is. */
    @Test
    void recognizesTheTitleWithoutTheOriginal() {
        storeAmendment(
                "may",
                "base",
                "2026-05-01T00:00:00Z",
                chunkIn("Disk full > Mitigation", 0, "may fix", 1, 0),
                chunkIn("Disk full > Prevention", 1, "alarm", 1, 0));
        storeAmendment(
                "june",
                "base",
                "2026-06-01T00:00:00Z",
                chunkIn("Disk full", 0, "Changed in June.", 1, 0),
                chunkIn("Disk full > Mitigation", 1, "june fix", 1, 0));

        assertThat(documentWith("alarm", NOW))
                .extracting(FoundChunk::text)
                .containsExactly("alarm", "Changed in June.", "june fix");
    }

    @Test
    void marksNothingOnceANewerChangeSettlesIt() {
        store("base", "checkout", chunkIn("Symptoms", 0, "symptoms", 1, 0));
        storeAmendment("a", "base", chunkIn("Mitigation", 0, "one fix", 1, 0));
        storeAmendment("b", "base", chunkIn("Mitigation", 0, "other fix", 1, 0));
        storeAmendment("c", "base", "2026-06-01T00:00:00Z", chunkIn("Mitigation", 0, "final fix", 1, 0));

        assertThat(documentWith("symptoms", NOW))
                .extracting(FoundChunk::text, FoundChunk::contested)
                .containsExactly(tuple("symptoms", false), tuple("final fix", false));
    }

    /** Both repeat the title of the document, but they change different sections of it. */
    @Test
    void doesNotTakeACommonTitleForAContradiction() {
        store(
                "base",
                "checkout",
                chunkIn("Disk full > Symptoms", 0, "symptoms", 1, 0),
                chunkIn("Disk full > Mitigation", 1, "old fix", 1, 0));
        storeAmendment(
                "a",
                "base",
                chunkIn("Disk full", 0, "Changed by Ann.", 1, 0),
                chunkIn("Disk full > Mitigation", 1, "new fix", 1, 0));
        storeAmendment(
                "b",
                "base",
                chunkIn("Disk full", 0, "Changed by Bob.", 1, 0),
                chunkIn("Disk full > Prevention", 1, "alarm", 1, 0));

        assertThat(documentWith("symptoms", NOW)).hasSize(5).noneMatch(FoundChunk::contested);
    }

    /** What the model already gets is not worth pointing to, from whichever of the documents one looks. */
    @ParameterizedTest
    @ValueSource(strings = {"base", "amendment"})
    void looksElsewhereOutsideOfADocumentAndItsAmendments(String documentId) {
        store("base", "checkout", chunk(0, "old fix", 1, 0));
        storeAmendment("amendment", "base", chunk(0, "new fix", 1, 0));
        storeAmendment("second-amendment", "base", chunk(0, "newest fix", 1, 0));
        store("gateway-tls", "gateway", chunk(0, "far", 0, 1), chunk(1, "near", 1, 1));

        assertThat(search.closestElsewhere(documentId, vector(1, 0), NOW)).hasValueSatisfying(found -> {
            assertThat(found.text()).isEqualTo("near");
            assertThat(found.title()).isEqualTo("Title of gateway-tls");
            assertThat(found.similarity()).isCloseTo(Math.sqrt(0.5), within(1e-6));
        });
    }

    @Test
    void findsNothingElsewhereWhenThereIsOnlyOneDocument() {
        store("base", "checkout", chunk(0, "fix", 1, 0));

        assertThat(search.closestElsewhere("base", vector(1, 0), NOW)).isEmpty();
    }

    /** None of these may reach PostgreSQL as search operators. */
    @ParameterizedTest
    @ValueSource(strings = {"the and of", "!!! & | ()", "'; DROP TABLE knowledge_chunk; --", "a:* <-> 'b", "C:\\tmp"})
    void survivesTextWithoutUsefulWords(String text) {
        store("checkout-db", "checkout", chunk(0, "Restart it.", 1, 0));

        assertThat(search.byWords(text, vector(1, 0), ANY_SERVICE, 10, NOW)).isEmpty();
    }

    /** The document that is found with the word, whichever of its chunks that is, also one that is replaced. */
    private List<FoundChunk> documentWith(String word, Instant at) {
        FoundChunk chunk =
                search.byWords(word, vector(1, 0), ANY_SERVICE, 1, at).getFirst();
        return search.documentOf(chunk, vector(1, 0), 10, at);
    }

    private void store(String id, String service, EmbeddedChunk... chunks) {
        store.replace(
                new KnowledgeDocument(id, DocumentType.RUNBOOK, "Title of " + id, service, "content"),
                Instant.EPOCH,
                List.of(chunks));
    }

    private void storeAmendment(String id, String amends, EmbeddedChunk... chunks) {
        storeAmendment(id, amends, Optional.empty(), chunks);
    }

    private void storeAmendment(String id, String amends, String effectiveFrom, EmbeddedChunk... chunks) {
        storeAmendment(id, amends, Optional.of(Instant.parse(effectiveFrom)), chunks);
    }

    private void storeAmendment(String id, String amends, Optional<Instant> effectiveFrom, EmbeddedChunk... chunks) {
        store.replace(
                new KnowledgeDocument(
                        id,
                        DocumentType.RUNBOOK,
                        "Title of " + id,
                        "checkout",
                        "content",
                        Optional.of(amends),
                        effectiveFrom),
                Instant.EPOCH,
                List.of(chunks));
    }

    private static EmbeddedChunk chunk(int position, String text, float x, float y) {
        return chunkIn("Mitigation > Fix", position, text, x, y);
    }

    private static EmbeddedChunk chunkIn(String section, int position, String text, float x, float y) {
        List<String> headings = section.isEmpty() ? List.of() : List.of(section.split(" > "));
        return new EmbeddedChunk(new Chunk(position, headings, text), vector(x, y));
    }

    private static float[] vector(float x, float y) {
        float[] vector = new float[DIMENSIONS];
        vector[0] = x;
        vector[1] = y;
        return vector;
    }
}
