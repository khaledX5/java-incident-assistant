package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Splits markdown into chunks along its own structure.
 *
 * <p>A chunk never crosses a heading, so "Symptoms" and "Mitigation" are found separately, and each
 * one remembers the headings above it. A section over the size limit is split between paragraphs; a
 * single paragraph or code block over the limit is split between lines, and only a line that is too
 * long by itself is cut.
 *
 * <p>Chunks do not overlap: the heading path carries the context that overlap is normally used for.
 */
public final class MarkdownChunker {

    private static final int MAX_HEADING_LEVEL = 6;
    private static final int MIN_FENCE_LENGTH = 3;
    /** Four or more leading spaces make an indented code block, where markers have no meaning. */
    private static final int MAX_MARKER_INDENT = 3;

    private static final int MIN_CHUNK_SIZE = 2;

    private final int maxChunkSize;

    /** @param maxChunkSize most characters in the text of one chunk */
    public MarkdownChunker(int maxChunkSize) {
        if (maxChunkSize < MIN_CHUNK_SIZE) {
            throw new IllegalArgumentException("maxChunkSize must be at least " + MIN_CHUNK_SIZE);
        }
        this.maxChunkSize = maxChunkSize;
    }

    public List<Chunk> chunk(String markdown) {
        List<Chunk> chunks = new ArrayList<>();
        for (Section section : sectionsOf(markdown)) {
            for (String text : pack(section.blocks(), "\n\n", this::splitBlock)) {
                chunks.add(new Chunk(chunks.size(), section.headings(), text));
            }
        }
        return List.copyOf(chunks);
    }

    private static List<Section> sectionsOf(String markdown) {
        List<Section> sections = new ArrayList<>();
        Map<Integer, String> headings = new TreeMap<>();
        SectionBody body = new SectionBody();
        for (String line : markdown.lines().toList()) {
            Heading heading = body.insideFence() ? null : Heading.parse(line);
            if (heading == null) {
                body.add(line);
                continue;
            }
            sections.add(new Section(List.copyOf(headings.values()), body.blocks()));
            body = new SectionBody();
            headings.keySet().removeIf(level -> level >= heading.level());
            if (!heading.text().isEmpty()) {
                headings.put(heading.level(), heading.text());
            }
        }
        sections.add(new Section(List.copyOf(headings.values()), body.blocks()));
        return sections;
    }

    private List<String> splitBlock(String block) {
        return pack(block.lines().toList(), "\n", this::splitLine);
    }

    private List<String> splitLine(String line) {
        List<String> parts = new ArrayList<>();
        String rest = line;
        while (rest.length() > maxChunkSize) {
            int cut = cutPosition(rest);
            parts.add(rest.substring(0, cut).strip());
            rest = rest.substring(cut).strip();
        }
        parts.add(rest);
        return parts;
    }

    /** The last space that fits, or the size limit when there is none. Never inside a surrogate pair. */
    private int cutPosition(String line) {
        int space = line.lastIndexOf(' ', maxChunkSize);
        if (space > 0) {
            return space;
        }
        return Character.isHighSurrogate(line.charAt(maxChunkSize - 1)) ? maxChunkSize - 1 : maxChunkSize;
    }

    /** Joins neighbouring parts while they fit; a part that is too big alone goes through {@code splitter}. */
    private List<String> pack(List<String> parts, String separator, Splitter splitter) {
        List<String> packed = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String part : parts) {
            if (!current.isEmpty() && current.length() + separator.length() + part.length() > maxChunkSize) {
                packed.add(current.toString());
                current.setLength(0);
            }
            if (part.length() > maxChunkSize) {
                packed.addAll(splitter.split(part));
                continue;
            }
            if (!current.isEmpty()) {
                current.append(separator);
            }
            current.append(part);
        }
        if (!current.isEmpty()) {
            packed.add(current.toString());
        }
        return packed.stream().filter(text -> !text.isBlank()).toList();
    }

    @FunctionalInterface
    private interface Splitter {
        List<String> split(String part);
    }

    private record Section(List<String> headings, List<String> blocks) {}

    private record Heading(int level, String text) {

        /** Reads an ATX heading such as {@code ## Mitigation ##}, or returns null for any other line. */
        static Heading parse(String line) {
            String text = line.strip();
            int level = leadingRun(text, '#');
            if (level == 0 || level > MAX_HEADING_LEVEL || indentOf(line) > MAX_MARKER_INDENT) {
                return null;
            }
            if (text.length() > level && !Character.isWhitespace(text.charAt(level))) {
                return null;
            }
            return new Heading(level, withoutClosingMarker(text.substring(level).strip()));
        }

        private static String withoutClosingMarker(String text) {
            int end = text.length();
            while (end > 0 && text.charAt(end - 1) == '#') {
                end--;
            }
            boolean closingMarker = end == 0 || Character.isWhitespace(text.charAt(end - 1));
            return closingMarker ? text.substring(0, end).strip() : text;
        }
    }

    /** Collects the lines of one section into paragraphs, keeping each fenced code block whole. */
    private static final class SectionBody {

        private final List<String> blocks = new ArrayList<>();
        private final List<String> block = new ArrayList<>();
        private String fence;

        boolean insideFence() {
            return fence != null;
        }

        void add(String line) {
            if (insideFence()) {
                block.add(line);
                if (closesFence(line)) {
                    fence = null;
                    endBlock();
                }
                return;
            }
            String opened = openingFence(line);
            if (opened != null) {
                endBlock();
                fence = opened;
                block.add(line);
            } else if (line.isBlank()) {
                endBlock();
            } else {
                block.add(line.stripTrailing());
            }
        }

        List<String> blocks() {
            endBlock();
            return List.copyOf(blocks);
        }

        private void endBlock() {
            if (!block.isEmpty()) {
                blocks.add(String.join("\n", block));
                block.clear();
            }
        }

        private boolean closesFence(String line) {
            String text = line.strip();
            int run = leadingRun(text, fence.charAt(0));
            return run >= fence.length() && run == text.length() && indentOf(line) <= MAX_MARKER_INDENT;
        }

        private static String openingFence(String line) {
            if (indentOf(line) > MAX_MARKER_INDENT) {
                return null;
            }
            String text = line.strip();
            int run = Math.max(leadingRun(text, '`'), leadingRun(text, '~'));
            boolean inlineCode = text.startsWith("`") && text.indexOf('`', run) >= 0;
            return run >= MIN_FENCE_LENGTH && !inlineCode ? text.substring(0, run) : null;
        }
    }

    private static int indentOf(String line) {
        return leadingRun(line, ' ');
    }

    private static int leadingRun(String text, char marker) {
        int length = 0;
        while (length < text.length() && text.charAt(length) == marker) {
            length++;
        }
        return length;
    }
}
