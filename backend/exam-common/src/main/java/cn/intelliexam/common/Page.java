package cn.intelliexam.common;

import java.util.List;

public record Page<T>(List<T> items, long total, int page, int size) {
    public static int offset(int page, int size) {
        Problem.require(page > 0 && page <= 10_000_000 && size > 0 && size <= 100, "分页参数超出范围");
        return (page - 1) * size;
    }
}
