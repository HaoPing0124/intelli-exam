package cn.intelliexam.system;

import cn.intelliexam.common.*;
import cn.intelliexam.security.Actor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/users")
public class AccountController {
    private final AccountService users;
    private final Db db;
    public AccountController(AccountService users, Db db){this.users=users;this.db=db;}

    @GetMapping
    Api<Page<Row>> list(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page,
                       @RequestParam(defaultValue="20") int size){
        Actor.require("user.manage");
        String term="%"+q.strip()+"%";
        return Api.ok(db.page("""
            select u.id,u.account,u.student_no,u.display_name,u.enabled,u.version,u.created_at,
                   r.code as role,r.name as role_name,r.kind
            from sys_user u join sys_user_role ur on ur.user_id=u.id join sys_role r on r.id=ur.role_id
            where u.account like ? or u.display_name like ? or u.student_no like ? order by u.id desc
            """,page,size,term,term,term));
    }

    @PostMapping
    Api<Row> create(@Valid @RequestBody AccountService.NewUser data){
        return Api.ok(users.create(List.of(data)).getFirst());
    }

    public record Batch(@NotEmpty @Size(max=100) List<AccountService.@NotNull @Valid NewUser> users){}
    public record Reset(@NotBlank String password){}

    @PostMapping("/import")
    Api<List<Row>> batch(@Valid @RequestBody Batch data){return Api.ok(users.create(data.users()));}

    @PutMapping("/{id}")
    Api<Void> edit(@PathVariable long id,@Valid @RequestBody AccountService.Edit data){
        users.edit(id,data);return Api.done();
    }

    @PostMapping("/{id}/reset-password")
    Api<Void> reset(@PathVariable long id,@Valid @RequestBody Reset data){
        users.revoke(id,data.password());return Api.done();
    }

    @PostMapping("/{id}/revoke")
    Api<Void> revoke(@PathVariable long id){users.revoke(id,null);return Api.done();}
}
