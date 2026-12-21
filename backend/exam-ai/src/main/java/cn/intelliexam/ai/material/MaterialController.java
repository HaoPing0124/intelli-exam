package cn.intelliexam.ai.material;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Problem;
import cn.intelliexam.common.Row;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/** R18 课件版本管理、检索与引文片段复核接口。 */
@RestController
@RequestMapping("/api/v1/ai/materials")
public class MaterialController {
    private final MaterialService service;

    public MaterialController(MaterialService service) {
        this.service = service;
    }

    @GetMapping
    public Api<List<Row>> list(@RequestParam long courseId) {
        return Api.ok(service.list(courseId));
    }

    @PostMapping
    public Api<Row> upload(@RequestParam long courseId,
                           @RequestParam(required = false) Long materialId,
                           @RequestParam(required = false) Long pointId,
                           @RequestParam(required = false) String title,
                           @RequestParam("file") MultipartFile file) {
        Problem.require(file != null && !file.isEmpty(), "请选择要上传的课件文件");
        try {
            return Api.ok(service.upload(courseId, materialId, pointId, title,
                    file.getOriginalFilename(), file.getContentType(), file.getBytes()));
        } catch (IOException e) {
            throw Problem.bad("无法读取上传文件");
        }
    }

    @PostMapping("/search")
    public Api<MaterialService.SearchResult> search(@RequestBody MaterialService.SearchRequest body) {
        return Api.ok(service.search(body));
    }

    @DeleteMapping("/{id}")
    public Api<Void> revoke(@PathVariable long id) {
        service.revoke(id);
        return Api.done();
    }

    @GetMapping("/chunks/{chunkId}")
    public Api<Row> readChunk(@PathVariable long chunkId) {
        return Api.ok(service.readChunk(chunkId));
    }
}
