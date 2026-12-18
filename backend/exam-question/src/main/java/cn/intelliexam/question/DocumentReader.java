package cn.intelliexam.question;

import cn.intelliexam.common.Problem;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.poi.sl.usermodel.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipInputStream;
import static cn.intelliexam.common.Problem.require;

/** 题库导入和 RAG 共用格式校验。页码只来自 PDF 或幻灯片，Word 按段落定位。 */
public final class DocumentReader {
    private DocumentReader(){}
    public record Part(String location,String text){}
    public static String format(String filename,byte[] bytes){
        String name=Objects.toString(filename,"").toLowerCase(Locale.ROOT);
        String ext=name.substring(name.lastIndexOf('.')+1);
        require(bytes.length>8 && bytes.length<=25*1024*1024,"文件为空或超过 25 MB");
        switch(ext){
            case "doc","ppt" -> require(HexFormat.of().formatHex(bytes,0,8).equals("d0cf11e0a1b11ae1"),"旧版 Office 文件头不匹配");
            case "pdf" -> require(new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-"),"PDF 文件头不匹配");
            case "docx","pptx","xlsx" -> checkZip(ext,bytes);
            default -> throw Problem.bad("不支持该文件扩展名");
        }
        return ext;
    }

    static void checkZip(String ext,byte[] bytes){
        String entry=switch(ext){case "docx"->"word/document.xml";case "pptx"->"ppt/presentation.xml";default->"xl/workbook.xml";};
        int count=0;
        boolean found=false,types=false;
        long total=0;
        Set<String> names=new HashSet<>();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
            byte[] buf=new byte[8192];
            for(var e=zip.getNextEntry();e!=null;e=zip.getNextEntry()){
                String name=e.getName();
                require(++count<=3000&&names.add(name)&&!name.contains("..")&&!name.startsWith("/")
                    &&!name.toLowerCase(Locale.ROOT).endsWith("vbaproject.bin"),"压缩包包含风险条目或宏");
                found|=entry.equals(name);types|=name.equals("[Content_Types].xml");
                int n;
                while((n=zip.read(buf))!=-1){
                    total+=n;
                    require(total<=64L*1024*1024 && total<=Math.max(1024L*1024,bytes.length*100L),"文件解压量或压缩比超过限制");
                }
            }
        }catch(IOException e){throw Problem.bad("Office 压缩包已损坏");}
        require(found&&types,"真实文件类型与扩展名不匹配");
    }

    public static List<Part> extract(String filename,byte[] bytes){
        String ext=format(filename,bytes);
        List<Part> result=new ArrayList<>();
        try(var in=new ByteArrayInputStream(bytes)){
            switch(ext){
                case "pdf" -> {
                    try(var pdf=Loader.loadPDF(bytes)){
                        require(pdf.getNumberOfPages()<=500,"PDF 最多 500 页");
                        PDFTextStripper reader=new PDFTextStripper();
                        for(int i=1;i<=pdf.getNumberOfPages();i++){
                            reader.setStartPage(i);reader.setEndPage(i);
                            add(result,"第 "+i+" 页",reader.getText(pdf));
                        }
                    }
                }
                case "docx" -> {
                    try(var doc=new XWPFDocument(in)){
                        int i=0,table=0;
                        String heading="";
                        for(var b:doc.getBodyElements()){
                            if(b instanceof XWPFParagraph p){
                                String text=p.getText().strip();
                                if(Objects.toString(p.getStyle(),"").matches("(?i)(heading|标题|[1-9]).*"))
                                    heading=text.substring(0,Math.min(80,text.length()))+" · ";
                                add(result,heading+"段落 "+(++i),text);
                            }else if(b instanceof XWPFTable t){
                                table++;int j=0;
                                for(var row:t.getRows())add(result,heading+"表 "+table+" 行 "+(++j),
                                    String.join("\t",row.getTableCells().stream().map(XWPFTableCell::getText).toList()));
                            }
                        }
                    }
                }
                case "doc" -> {
                    try(var doc=new HWPFDocument(in)){
                        var range=doc.getRange();
                        for(int i=0;i<range.numParagraphs();i++)add(result,"段落 "+(i+1),range.getParagraph(i).text());
                    }
                }
                case "ppt","pptx" -> {
                    try(SlideShow<?,?> slides=ext.equals("ppt")?new HSLFSlideShow(in):new XMLSlideShow(in)){
                        int page=0;
                        for(var slide:slides.getSlides()){
                            StringJoiner text=new StringJoiner("\n");
                            for(var shape:slide.getShapes())if(shape instanceof TextShape<?,?> t)text.add(t.getText());
                            add(result,"幻灯片 "+(++page),text.toString());
                        }
                    }
                }
                default -> throw Problem.bad("此处仅支持 Word、PowerPoint 和 PDF");
            }
        }catch(Problem problem){throw problem;}
        catch(Exception e){throw Problem.bad("文档解析失败，请检查格式、加密或文件完整性");}
        require(!result.isEmpty(),"文档无可读文本，扫描件需要 OCR 后再上传");
        require(result.stream().mapToLong(p->p.text().length()).sum()<=2000000,"文档总文本超过 200 万字符");
        return result;
    }
    private static void add(List<Part> list,String location,String text){
        if(text!=null&&!text.isBlank())list.add(new Part(location,text.replace("\u0000","").strip()));
    }
}
