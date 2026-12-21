package cn.intelliexam.question;

import cn.intelliexam.common.Problem;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DocumentReaderTest {

    @Test
    void extractsTextFromValidDocxAndRejectsUnsupportedFormats() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XWPFDocument doc = new XWPFDocument()) {
            var p1 = doc.createParagraph();
            p1.createRun().setText("操作系统死锁的四个必要条件是互斥、请求与保持、不可剥夺和循环等待。");
            var p2 = doc.createParagraph();
            p2.createRun().setText("银行家算法用于避免系统进入不安全状态。");
            doc.write(out);
        }
        byte[] docx = out.toByteArray();
        assertEquals("DOCX", DocumentReader.format("lecture01.docx", docx).toUpperCase());
        var parts = DocumentReader.extract("lecture01.docx", docx);
        assertFalse(parts.isEmpty());
        String joined = parts.stream().map(DocumentReader.Part::text).collect(Collectors.joining("\n"));
        assertTrue(joined.contains("死锁的四个必要条件"));
        assertTrue(joined.contains("银行家算法"));

        assertThrows(Problem.class, () -> DocumentReader.format("evil.exe", "MZ".getBytes(StandardCharsets.UTF_8)));
        assertThrows(Problem.class, () -> DocumentReader.format("empty.pdf", new byte[0]));
    }
}
