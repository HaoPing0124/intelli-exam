package cn.intelliexam.analysis;

import cn.intelliexam.common.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/wrong-questions")
public class WrongController {
    private final WrongLibrary library;
    private final PracticeService practice;
    public WrongController(WrongLibrary library,PracticeService practice){this.library=library;this.practice=practice;}

    @GetMapping("/filters")
    Api<Row> filters(){return Api.ok(library.filters());}

    @GetMapping
    Api<Page<Row>> list(@RequestParam(required=false) Long courseId,@RequestParam(required=false) Long pointId,
        @RequestParam(defaultValue="ALL") String state,@RequestParam(defaultValue="1") int page,
        @RequestParam(defaultValue="20") int size){return Api.ok(library.list(courseId,pointId,state,page,size));}

    @GetMapping("/{id}")
    Api<Row> detail(@PathVariable long id){return Api.ok(library.detail(id));}

    @GetMapping("/{id}/variant")
    Api<Row> variant(@PathVariable long id){return Api.ok(library.variant(id));}

    @GetMapping("/{id}/explanation")
    Api<Row> explanation(@PathVariable long id){return Api.ok(library.explanation(id));}

    @PutMapping("/{id}")
    Api<Row> edit(@PathVariable long id,@RequestBody WrongLibrary.Edit edit){return Api.ok(library.edit(id,edit));}

    @PostMapping("/{id}/practice")
    Api<Row> practice(@PathVariable long id,@RequestBody PracticeService.Answer answer){return Api.ok(practice.submit(id,answer));}

    @PostMapping("/{id}/practice/{record}/rate")
    Api<Row> rate(@PathVariable long id,@PathVariable long record,@RequestBody PracticeService.SelfRating rating){
        return Api.ok(practice.rate(id,record,rating));
    }
}
