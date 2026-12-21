package cn.intelliexam.question;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Row;
import cn.intelliexam.security.Actor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ImportController {
    private final ImportService service;
    public ImportController(ImportService service){this.service=service;}

    @PostMapping(value="/questions/import-preview",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    Api<ImportService.Preview> preview(@RequestParam long bankId,@RequestParam MultipartFile file) throws IOException {
        return Api.ok(service.preview(bankId,file.getOriginalFilename(),file.getBytes()));
    }

    @PostMapping("/imports/{id}/confirm")
    Api<ImportService.Receipt> confirm(@PathVariable long id,@RequestBody(required=false) ImportService.Batch batch){
        return Api.ok(service.confirm(id,batch));
    }

    @GetMapping("/questions/template")
    ResponseEntity<byte[]> template(){
        Actor.require("question.manage");
        return download("template",WorkbookIO.write("题库模板",WorkbookIO.COLUMNS,List.of()));
    }

    @GetMapping("/questions/export-plan")
    Api<List<Row>> plan(@RequestParam long bankId){
        return Api.ok(service.plan(bankId));
    }

    @GetMapping("/questions/export")
    ResponseEntity<byte[]> export(@RequestParam long bankId,@RequestParam(defaultValue="0") long after,
                                  @RequestParam(required=false) Long through,@RequestParam(required=false) Integer expected){
        return download("questions",service.export(bankId,after,through,expected));
    }

    public static ResponseEntity<byte[]> download(String name,byte[] content){
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename="+name+".xlsx")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .cacheControl(CacheControl.noStore()).body(content);
    }
}
