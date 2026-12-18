package cn.intelliexam.paper;

import cn.intelliexam.common.*;
import org.springframework.web.bind.annotation.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.stream.Collectors;
import static cn.intelliexam.paper.PaperWriter.*;

@RestController
@RequestMapping("/api/v1/papers")
public class PaperController {
    private final PaperReader reader;
    private final PaperWriter writer;
    private final Inventory inventory;
    private final AssemblyExecutor worker;
    private final SecureRandom random=new SecureRandom();
    public PaperController(PaperReader reader,PaperWriter writer,Inventory inventory,AssemblyExecutor worker){
        this.reader=reader;this.writer=writer;this.inventory=inventory;this.worker=worker;
    }
    @GetMapping
    Api<Page<Row>> list(@RequestParam long courseId,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="false") boolean published,@RequestParam(defaultValue="1") int page,
        @RequestParam(defaultValue="20") int size){return Api.ok(reader.list(courseId,q,published,page,size));}

    @GetMapping("/inventory")
    Api<Inventory.Summary> stock(@RequestParam long courseId){return Api.ok(inventory.summary(courseId));}

    @GetMapping("/{id}")
    Api<Row> detail(@PathVariable long id,@RequestParam(required=false) Integer version){
        return Api.ok(reader.detail(id,version));
    }

    @PostMapping
    Api<Row> create(@RequestBody Manual paper){return Api.ok(writer.save(null,paper));}

    @PutMapping("/{id}")
    Api<Row> revision(@PathVariable long id,@RequestBody Manual paper){return Api.ok(writer.save(id,paper));}

    public record Publish(long versionId){}
    @PostMapping("/{id}/publish")
    Api<Void> publish(@PathVariable long id,@RequestBody Publish body){
        writer.publish(id,body.versionId());return Api.done();
    }
    @PostMapping("/generate")
    Api<Row> generate(@RequestBody Generate body){
        Problem.require(body.rule()!=null,"请先确认组卷规则");
        PaperWriter.title(body.title());
        long seed=body.seed()==null?random.nextLong():body.seed();
        var items=inventory.read(body.courseId(),body.rule());
        var options=body.optimization();
        options.validate(body.rule());
        var history=inventory.reference(body.courseId(),options);
        Solution first=solve(body,items,seed,history);
        Solution second=null;
        if(Boolean.TRUE.equals(body.pair())){
            var previous=first.seats().stream().map(s->s.item().questionId()).collect(Collectors.toSet());
            second=solve(body,items,seed+1,previous);
        }
        return Api.ok(writer.generated(body,items,first,second));
    }
    private Solution solve(Generate body,List<Blueprint.Item> items,long seed,Set<Long> avoid){
        return worker.call(until->Optimizer.solve(body.rule(),body.optimization(),items,seed,avoid,until));
    }
}
