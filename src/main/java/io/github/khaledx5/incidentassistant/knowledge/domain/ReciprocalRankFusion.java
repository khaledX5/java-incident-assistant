package io.github.khaledx5.incidentassistant.knowledge.domain;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Merges several rankings of the same chunks into one.
 *
 * <p>Each ranking gives a chunk {@code 1 / (60 + rank)} points. Only positions count, because the
 * scores of a vector search and a text search are on scales that cannot be compared.
 */
public final class ReciprocalRankFusion {

    /**
     * Softens the lead of the first places, so that a chunk both searches like can beat one that only
     * a single search puts first. 60 is the value from the paper that introduced the method.
     */
    private static final int RANK_CONSTANT = 60;

    private ReciprocalRankFusion() {}

    /** All chunks of the rankings, best first. On a tie the chunk of the earlier ranking wins. */
    public static List<FoundChunk> fuse(List<List<FoundChunk>> rankings) {
        Map<Long, FoundChunk> chunks = new LinkedHashMap<>();
        Map<Long, Double> points = new LinkedHashMap<>();
        for (List<FoundChunk> ranking : rankings) {
            for (int index = 0; index < ranking.size(); index++) {
                FoundChunk chunk = ranking.get(index);
                chunks.putIfAbsent(chunk.id(), chunk);
                points.merge(chunk.id(), 1.0 / (RANK_CONSTANT + index + 1), Double::sum);
            }
        }
        return chunks.values().stream()
                .map(chunk -> chunk.withScore(points.get(chunk.id())))
                .sorted(Comparator.comparingDouble(FoundChunk::score).reversed())
                .toList();
    }
}
