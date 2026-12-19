package cn.intelliexam.ai.material;

import java.util.*;

/**
 * R18 独立向量检索抽象。
 * 默认实现采用小规模精确余弦相似度检索（按课程/有效版本/权限/知识点预过滤后执行），
 * 与考试 Redis 缓存完全隔离；后续部署支持向量的 Redis Stack / 专用向量库时可实现同一接口无缝替换。
 */
public interface VectorIndex {
    record IndexedChunk(long chunkId, long materialId, long versionId, String location,
                        String content, String embeddingModel, double[] vector) {}

    record ScoredChunk(long chunkId, long materialId, long versionId, String location,
                       String content, double score) {}

    List<ScoredChunk> search(double[] queryVector, String embeddingModel, List<IndexedChunk> candidates, int topK);

    /** 默认精确余弦实现，严格校验向量空间模型名与维度一致，禁止混用向量空间。 */
    final class ExactCosine implements VectorIndex {
        @Override
        public List<ScoredChunk> search(double[] queryVector, String embeddingModel,
                                        List<IndexedChunk> candidates, int topK) {
            if (queryVector == null || queryVector.length == 0 || candidates == null || candidates.isEmpty() || topK <= 0) {
                return List.of();
            }
            double qNorm = norm(queryVector);
            if (qNorm == 0.0) return List.of();
            List<ScoredChunk> scored = new ArrayList<>();
            for (var c : candidates) {
                if (c.vector() == null || c.vector().length != queryVector.length) continue;
                if (embeddingModel != null && c.embeddingModel() != null && !embeddingModel.equals(c.embeddingModel())) {
                    continue; // 禁止跨向量空间混用
                }
                double cNorm = norm(c.vector());
                if (cNorm == 0.0) continue;
                double dot = 0.0;
                for (int i = 0; i < queryVector.length; i++) dot += queryVector[i] * c.vector()[i];
                double sim = dot / (qNorm * cNorm);
                if (Double.isFinite(sim)) {
                    scored.add(new ScoredChunk(c.chunkId(), c.materialId(), c.versionId(), c.location(), c.content(), sim));
                }
            }
            scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed()
                    .thenComparingLong(ScoredChunk::chunkId));
            return scored.size() <= topK ? scored : scored.subList(0, topK);
        }

        private static double norm(double[] v) {
            double s = 0.0;
            for (double x : v) s += x * x;
            return Math.sqrt(s);
        }
    }

    /** 无向量模型时的降级词项重叠检索（仅在显式降级检索或无向量模型时用于辅助预览，不伪造向量分数）。 */
    static List<ScoredChunk> lexicalFallback(String query, List<IndexedChunk> candidates, int topK) {
        if (query == null || query.isBlank() || candidates == null || candidates.isEmpty() || topK <= 0) return List.of();
        String q = query.trim().toLowerCase(Locale.ROOT);
        Set<String> grams = bigrams(q);
        List<ScoredChunk> scored = new ArrayList<>();
        for (var c : candidates) {
            String text = c.content().toLowerCase(Locale.ROOT);
            double hits = 0;
            if (text.contains(q)) hits += 2.0;
            for (String g : grams) {
                if (text.contains(g)) hits += 1.0;
            }
            if (hits > 0) {
                double score = hits / Math.max(1.0, grams.size() + 2.0);
                scored.add(new ScoredChunk(c.chunkId(), c.materialId(), c.versionId(), c.location(), c.content(), score));
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed()
                .thenComparingLong(ScoredChunk::chunkId));
        return scored.size() <= topK ? scored : scored.subList(0, topK);
    }

    private static Set<String> bigrams(String s) {
        String clean = s.replaceAll("\\s+", "");
        Set<String> set = new LinkedHashSet<>();
        if (clean.length() < 2) {
            if (!clean.isEmpty()) set.add(clean);
            return set;
        }
        for (int i = 0; i < clean.length() - 1; i++) set.add(clean.substring(i, i + 2));
        return set;
    }
}
