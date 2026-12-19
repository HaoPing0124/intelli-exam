package cn.intelliexam.ai.material;

import cn.intelliexam.question.DocumentReader;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class ChunkerAndVectorIndexTest {
    @Test void chunksPreserveLocationsAndOverlapForLongParagraphs() {
        String longPara = "操作系统进程调度算法包括先来先服务、短作业优先和时间片轮转。".repeat(40);
        var parts = List.of(
                new DocumentReader.Part("第 1 页", "引言：操作系统的基本概念与并发特性。"),
                new DocumentReader.Part("第 2 页", longPara),
                new DocumentReader.Part("幻灯片 3", "死锁的四个必要条件：互斥、请求与保持、不剥夺、循环等待。")
        );
        var chunks = Chunker.split(parts, 400, 80);
        assertThat(chunks.size()).isGreaterThanOrEqualTo(4);
        assertThat(chunks.getFirst().location()).isEqualTo("第 1 页");
        assertThat(chunks).anyMatch(c -> "第 2 页".equals(c.location()));
        assertThat(chunks.getLast().location()).isEqualTo("幻灯片 3");
        assertThat(chunks).allSatisfy(c -> {
            assertThat(c.contentHash()).hasSize(64);
            assertThat(c.charLength()).isEqualTo(c.content().length());
        });
    }

    @Test void exactCosineIsolatesEmbeddingModelSpacesAndRanksCorrectly() {
        var index = new VectorIndex.ExactCosine();
        var candidates = List.of(
                new VectorIndex.IndexedChunk(1, 10, 100, "第 1 页", "指针与内存地址", "emb@spaceA", new double[]{1.0, 0.0}),
                new VectorIndex.IndexedChunk(2, 10, 100, "第 2 页", "数组与循环", "emb@spaceA", new double[]{0.2, 0.98}),
                new VectorIndex.IndexedChunk(3, 11, 101, "第 1 页", "跨模型同维向量", "emb@spaceB", new double[]{1.0, 0.0})
        );
        var hits = index.search(new double[]{0.95, 0.05}, "emb@spaceA", candidates, 5);
        assertThat(hits).extracting(VectorIndex.ScoredChunk::chunkId).containsExactly(1L, 2L);
        assertThat(hits.getFirst().score()).isGreaterThan(hits.get(1).score());
    }

    @Test void lexicalFallbackFindsRelevantCoursewareChunks() {
        var candidates = List.of(
                new VectorIndex.IndexedChunk(1, 10, 100, "第 1 页", "TCP 采用三次握手建立可靠连接", null, null),
                new VectorIndex.IndexedChunk(2, 10, 100, "第 2 页", "UDP 是无连接的传输层协议", null, null)
        );
        var hits = VectorIndex.lexicalFallback("三次握手", candidates, 2);
        assertThat(hits).isNotEmpty();
        assertThat(hits.getFirst().chunkId()).isEqualTo(1L);
    }
}
