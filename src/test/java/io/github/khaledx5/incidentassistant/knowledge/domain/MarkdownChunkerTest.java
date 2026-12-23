package io.github.khaledx5.incidentassistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MarkdownChunkerTest {

    private static final int ROOMY = 1_000;

    @Test
    void splitsAtHeadingsAndKeepsTheHeadingPath() {
        List<Chunk> chunks = chunk(ROOMY, """
                Intro.

                # Database is full
                ## Symptoms
                Writes fail.
                ## Mitigation
                ### Quick fix
                Delete old partitions.
                # Contacts
                Ask the data team.
                """);

        assertThat(chunks)
                .extracting(Chunk::position, Chunk::section, Chunk::text)
                .containsExactly(
                        tuple(0, "", "Intro."),
                        tuple(1, "Database is full > Symptoms", "Writes fail."),
                        tuple(2, "Database is full > Mitigation > Quick fix", "Delete old partitions."),
                        tuple(3, "Contacts", "Ask the data team."));
    }

    @Test
    void keepsParagraphsOfASectionTogetherWhileTheyFit() {
        assertThat(chunk(ROOMY, "# A\n\none\n\n\n\ntwo\n"))
                .extracting(Chunk::text)
                .containsExactly("one\n\ntwo");
    }

    @Test
    void splitsALongSectionBetweenParagraphs() {
        assertThat(chunk(10, "# A\n\naaaa\n\nbbbb\n\ncccc"))
                .extracting(Chunk::section, Chunk::text)
                .containsExactly(tuple("A", "aaaa\n\nbbbb"), tuple("A", "cccc"));
    }

    @Test
    void splitsALongParagraphBetweenLines() {
        assertThat(chunk(9, "aaaa\nbbbb\ncccc")).extracting(Chunk::text).containsExactly("aaaa\nbbbb", "cccc");
    }

    @Test
    void cutsALongLineAtASpace() {
        assertThat(chunk(9, "alpha beta gamma")).extracting(Chunk::text).containsExactly("alpha", "beta", "gamma");
    }

    @Test
    void neverCutsInsideASurrogatePair() {
        List<Chunk> chunks = chunk(3, "\uD83D\uDD25".repeat(3));

        assertThat(chunks).extracting(Chunk::text).containsOnly("\uD83D\uDD25").hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 7, 40, 200})
    void neverExceedsTheLimitAndNeverLosesAWord(int limit) {
        String words = "one two three four five six seven eight nine ten\n".repeat(20);

        List<Chunk> chunks = chunk(limit, "# T\n\n" + words + "\n" + words);

        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.text()).hasSizeBetween(1, limit));
        assertThat(lettersOf(chunks.stream().map(Chunk::text).collect(Collectors.joining())))
                .isEqualTo(lettersOf(words + words));
    }

    @Test
    void ignoresHeadingMarkersInsideCodeBlocks() {
        String code = "```bash\n# restart the pod\n\nkubectl rollout restart\n```";

        assertThat(chunk(ROOMY, "## Fix\n" + code + "\n## Next\nDone."))
                .extracting(Chunk::section, Chunk::text)
                .containsExactly(tuple("Fix", code), tuple("Next", "Done."));
    }

    @Test
    void closesACodeBlockOnlyWithAMatchingFence() {
        String code = "~~~~\n```\n# not a heading\n~~~\n~~~~";

        assertThat(chunk(ROOMY, code + "\n# Heading\ntext"))
                .extracting(Chunk::section, Chunk::text)
                .containsExactly(tuple("", code), tuple("Heading", "text"));
    }

    @Test
    void readsHeadingsTheWayMarkdownDoes() {
        List<Chunk> chunks = chunk(ROOMY, """
                ## Closed ##
                a
                ## C#
                b
                #hashtag
                ####### seven
                """);

        assertThat(chunks)
                .extracting(Chunk::section, Chunk::text)
                .containsExactly(tuple("Closed", "a"), tuple("C#", "b\n#hashtag\n####### seven"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\n\n", "# Only a heading\n## And another\n"})
    void returnsNothingWhenThereIsNoText(String markdown) {
        assertThat(chunk(ROOMY, markdown)).isEmpty();
    }

    @Test
    void rejectsALimitTooSmallForOneCharacter() {
        assertThatIllegalArgumentException().isThrownBy(() -> new MarkdownChunker(1));
    }

    private static List<Chunk> chunk(int limit, String markdown) {
        return new MarkdownChunker(limit).chunk(markdown);
    }

    private static String lettersOf(String text) {
        return text.replaceAll("\\s", "");
    }
}
