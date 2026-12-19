package cn.intelliexam.ai.material;

import cn.intelliexam.common.Crypto;
import cn.intelliexam.question.DocumentReader;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * R18 课件分块器。
 * 以真实段落/页/幻灯片边界为基础，默认目标约 800 字符、重叠 150 字符，
 * 保留真实页码/幻灯片/标题段落定位及原文字符偏移，禁止推测扫描件页码。
 */
public final class Chunker {
    private Chunker() {}

    public record Chunk(int seqNo, String location, int charOffset, int charLength, String content, String contentHash) {}

    public static List<Chunk> split(List<DocumentReader.Part> parts) {
        return split(parts, 800, 150);
    }

    public static List<Chunk> split(List<DocumentReader.Part> parts, int targetSize, int overlap) {
        if (parts == null || parts.isEmpty()) return List.of();
        int maxLen = Math.max(200, targetSize);
        int stepOverlap = Math.max(0, Math.min(overlap, maxLen / 2));
        List<Chunk> out = new ArrayList<>();
        int seq = 0;
        int globalOffset = 0;

        StringBuilder buf = new StringBuilder();
        String currentLocation = null;
        int bufStartOffset = 0;

        for (var part : parts) {
            String text = part.text() == null ? "" : part.text().strip();
            if (text.isEmpty()) continue;
            String loc = part.location() == null || part.location().isBlank() ? "正文" : part.location().strip();

            // 超长单段按窗口切分并保持精确偏移与重叠
            if (text.length() > maxLen) {
                if (!buf.isEmpty()) {
                    out.add(build(++seq, currentLocation, bufStartOffset, buf.toString()));
                    buf.setLength(0);
                }
                int pos = 0;
                while (pos < text.length()) {
                    int end = Math.min(text.length(), pos + maxLen);
                    String slice = text.substring(pos, end).strip();
                    if (!slice.isEmpty()) {
                        out.add(build(++seq, loc, globalOffset + pos, slice));
                    }
                    if (end >= text.length()) break;
                    pos = Math.max(pos + 1, end - stepOverlap);
                }
                globalOffset += text.length() + 1;
                currentLocation = null;
                continue;
            }

            if (buf.isEmpty()) {
                currentLocation = loc;
                bufStartOffset = globalOffset;
                buf.append(text);
            } else if (buf.length() + 1 + text.length() <= maxLen) {
                buf.append('\n').append(text);
            } else {
                String completed = buf.toString();
                out.add(build(++seq, currentLocation, bufStartOffset, completed));
                String tail = completed.length() > stepOverlap
                        ? completed.substring(completed.length() - stepOverlap).strip()
                        : "";
                buf.setLength(0);
                currentLocation = loc;
                bufStartOffset = globalOffset;
                if (!tail.isEmpty() && tail.length() + 1 + text.length() <= maxLen) {
                    buf.append(tail).append('\n').append(text);
                } else {
                    buf.append(text);
                }
            }
            globalOffset += text.length() + 1;
        }

        if (!buf.isEmpty()) {
            out.add(build(++seq, currentLocation, bufStartOffset, buf.toString()));
        }
        return out;
    }

    private static Chunk build(int seq, String location, int offset, String content) {
        String clean = content.strip();
        String hash = Crypto.digest(clean.getBytes(StandardCharsets.UTF_8));
        return new Chunk(seq, location, offset, clean.length(), clean, hash);
    }
}
