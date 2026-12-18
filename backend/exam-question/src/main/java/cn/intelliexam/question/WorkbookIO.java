package cn.intelliexam.question;

import cn.intelliexam.common.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.*;
import java.util.*;
import static cn.intelliexam.common.Problem.require;

/** 模板、成绩、题目导出共用。所有外部文本强制写为字符串单元格，禁止创建公式。 */
public final class WorkbookIO {
    public static final List<String> COLUMNS=List.of("外部题号","题型","题干","选项","答案","解析","难度","分值",
        "知识点路径","来源","采分点","少选比例","参考答案","附件ID");
    private WorkbookIO(){}

    public static byte[] write(String title,List<String> header,List<List<String>> rows){
        try(var book=new XSSFWorkbook();var bytes=new ByteArrayOutputStream()){
            var sheet=book.createSheet(title);
            var style=book.createCellStyle();
            style.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var font=book.createFont();font.setBold(true);font.setColor(IndexedColors.WHITE.getIndex());
            style.setFont(font);
            var first=sheet.createRow(0);
            first.setHeightInPoints(25);sheet.createFreezePane(0,1);
            for(int i=0;i<header.size();i++){
                var c=first.createCell(i);c.setCellValue(header.get(i));c.setCellStyle(style);
                sheet.setColumnWidth(i,256*(i==2||i==3||i==5?42:20));
            }
            int i=0;
            for(var values:rows){
                var row=sheet.createRow(++i);
                for(int j=0;j<values.size();j++){
                    String s=Objects.toString(values.get(j),"");
                    require(s.length()<=32767,"第 "+(i+1)+" 行字段超过 Excel 单元格容量");
                    row.createCell(j,CellType.STRING).setCellValue(s);
                }
            }
            book.write(bytes);return bytes.toByteArray();
        }catch(IOException ex){throw Problem.unavailable("表格生成失败");}
    }

    public record Source(int row,List<String> fields,String warning){}
    public static List<Source> read(String name,byte[] input){
        require(input.length<=10*1024*1024,"导入文件最大 10 MB");
        String type=DocumentReader.format(name,input);
        List<Source> result=new ArrayList<>();
        if(type.equals("xlsx")){
            try(var book=new XSSFWorkbook(new ByteArrayInputStream(input))){
                var sheet=book.getSheetAt(0);
                require(sheet.getLastRowNum()<=1000,"单批最多 1000 行");
                var format=new DataFormatter(Locale.ROOT);
                for(int i=0;i<=sheet.getLastRowNum();i++){
                    var row=sheet.getRow(i);
                    if(row==null&&i>0)continue;
                    require(row!=null,"模板缺少标题行");
                    List<String> fields=new ArrayList<>();
                    String warning="";
                    for(int j=0;j<COLUMNS.size();j++){
                        var cell=row.getCell(j);
                        if(cell!=null&&cell.getCellType()==CellType.FORMULA)warning="禁止公式列 "+COLUMNS.get(j);
                        fields.add(format.formatCellValue(cell).strip());
                    }
                    if(i==0){
                        require(fields.subList(0,9).equals(COLUMNS.subList(0,9)),"请使用题库模板，前九列标题与顺序必须一致");
                    }else if(fields.stream().anyMatch(s->!s.isBlank()))result.add(new Source(i+1,fields,warning));
                }
            }catch(Problem e){throw e;}
            catch(Exception ex){throw Problem.bad("无法读取 XLSX 工作表");}
        }else{
            require(Set.of("pdf","doc","docx").contains(type),"题库支持 XLSX、Word、PDF");
            int i=0;
            for(var part:DocumentReader.extract(name,input)){
                for(String line:part.text().split("\\R")){
                    if(line.isBlank())continue;
                    List<String> fields=new ArrayList<>(Arrays.asList(line.split("\\t|\\s*｜\\s*",-1)));
                    if(fields.getFirst().equals("外部题号"))continue;
                    if(fields.size()<9){
                        fields=new ArrayList<>(List.of("","简答",org.jsoup.nodes.Entities.escape(line),"","","","中等","5",""));
                    }
                    while(fields.size()<COLUMNS.size())fields.add("");
                    result.add(new Source(++i,fields,"人工核对："+part.location()));
                    require(i<=1000,"单批最多 1000 行");
                }
            }
        }
        require(!result.isEmpty(),"文档中没有数据行");
        return result;
    }
}
