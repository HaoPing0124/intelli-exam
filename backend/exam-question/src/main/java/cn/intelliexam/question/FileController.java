package cn.intelliexam.question;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.security.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.*;
import java.time.Duration;
import java.util.*;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {
    private final ObjectStore store;
    private final CourseAccess access;
    private final Db db;
    private final StringRedisTemplate redis;
    private final List<FileGrant> additional;
    public FileController(ObjectStore store,CourseAccess access,Db db,StringRedisTemplate redis,List<FileGrant> additional){
        this.store=store;this.access=access;this.db=db;this.redis=redis;this.additional=additional;
    }

    @PostMapping(value="/images",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    Api<String> image(@RequestParam long courseId,@RequestParam MultipartFile file) throws IOException{
        Actor.require("question.manage");access.teacher(courseId);
        Problem.require(!file.isEmpty()&&file.getSize()<=5*1024*1024,"图片最大 5 MB");
        String name=Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        Problem.require(name.matches(".+\\.(png|jpe?g)"),"只接受 PNG 和 JPEG 图片");
        byte[] data=file.getBytes();
        String mime=name.endsWith(".png")?"image/png":"image/jpeg";
        try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(data))){
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw Problem.bad("无法识别图片格式");
            var reader=readers.next();
            try{
                String type=reader.getFormatName().toLowerCase(Locale.ROOT);
                Problem.require(mime.equals("image/"+type),"图片格式与扩展名不符");
                reader.setInput(input);
                Problem.require((long)reader.getWidth(0)*reader.getHeight(0)<=16000000,"图片像素过大");
                reader.read(0);
            }finally{reader.dispose();}
        }catch(IOException e){throw Problem.bad("图片已损坏");}
        return Api.ok(String.valueOf(store.save(courseId,"IMAGE",name,mime,data)));
    }

    private Row authorized(long id){
        var f=db.one("""
            select id,course_id,object_key,sha256,mime_type from file_resource
            where id=? and removed_at is null and purpose='IMAGE'
            """,id);
        Actor a=Actor.current();
        if(a.is("TEACHER")&&a.grants().stream().anyMatch(Set.of("question.manage","paper.manage","grading.manage")::contains))
            access.teacher(f.id("courseId"));
        else if(additional.stream().noneMatch(g->g.permits(a,id)))throw Problem.missing();
        return f;
    }

    @PostMapping("/{id}/ticket")
    Api<String> ticket(@PathVariable long id){
        authorized(id);
        String token=Crypto.token(24);
        redis.opsForValue().set("ie:v2:file:"+token,Actor.current().sid()+":"+id,Duration.ofSeconds(90));
        return Api.ok(token);
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> file(@PathVariable long id,@RequestHeader("X-File-Ticket") String token){
        if(!(Actor.current().sid()+":"+id).equals(redis.opsForValue().get("ie:v2:file:"+token))) throw Problem.denied();
        var f=authorized(id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(f.str("mimeType")))
            .header("X-Content-Type-Options","nosniff").body(store.read(f));
    }
}
