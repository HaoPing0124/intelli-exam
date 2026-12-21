package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.security.Actor;
import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/exams/{id}")
public class MonitorController {
    private final Proctor service;
    private final StringRedisTemplate redis;
    public MonitorController(Proctor service,StringRedisTemplate redis){this.service=service;this.redis=redis;}
    @GetMapping("/monitor")
    Api<Row> monitor(@PathVariable long id,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        return Api.ok(service.snapshot(id,q,page,size));
    }
    @GetMapping("/monitor/{attempt}/events")
    Api<Page<Row>> events(@PathVariable long id,@PathVariable long attempt,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        return Api.ok(service.history(id,attempt,page,size));
    }
    @GetMapping("/notices")
    Api<Row> notices(@PathVariable long id){return Api.ok(service.notices(id));}
    @PostMapping("/notices")
    Api<Void> announce(@PathVariable long id,@RequestBody Proctor.Notice body){service.announce(id,body);return Api.done();}
    @PostMapping("/force")
    Api<Row> force(@PathVariable long id,@RequestBody Proctor.Force body){return Api.ok(service.force(id,body));}
    @PostMapping("/extension-preview")
    Api<Row> preview(@PathVariable long id,@RequestBody Proctor.Extension body){return Api.ok(service.extend(id,body,false));}
    @PostMapping("/extension")
    Api<Row> extend(@PathVariable long id,@RequestBody Proctor.Extension body){return Api.ok(service.extend(id,body,true));}
    @PostMapping("/live/ticket")
    Api<String> ticket(@PathVariable long id){
        var actor=Actor.current();
        service.authorize(actor,id);
        String token=Crypto.token(32);
        redis.opsForValue().set("ie:v2:live:"+Crypto.digest(token),actor.uid()+":"+actor.sid()+":"+id,Duration.ofSeconds(30));
        return Api.ok(token);
    }
}
