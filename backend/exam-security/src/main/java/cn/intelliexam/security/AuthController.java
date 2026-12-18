package cn.intelliexam.security;

import cn.intelliexam.common.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final Db db;
    private final Sessions sessions;
    public AuthController(Db db, Sessions sessions) { this.db = db; this.sessions = sessions; }

    public record Credentials(@NotBlank @Size(max=60) String account, @NotBlank @Size(max=72) String password) {}
    public record Refresh(@NotBlank @Size(max=128) String refreshToken) {}
    public record Change(@NotBlank String oldPassword, @NotBlank String newPassword) {}

    @PostMapping("/auth/login")
    Api<Sessions.Ticket> login(@RequestBody @Valid Credentials data, HttpServletRequest request) {
        return Api.ok(sessions.login(data.account(), data.password(), request.getRemoteAddr()));
    }

    @PostMapping("/auth/refresh")
    Api<Sessions.Ticket> refresh(@RequestBody @Valid Refresh data) { return Api.ok(sessions.refresh(data.refreshToken())); }

    @PostMapping("/auth/logout")
    Api<Void> logout() { sessions.logout(); return Api.done(); }

    @PostMapping("/auth/password")
    Api<Void> password(@RequestBody @Valid Change data) {
        sessions.changePassword(data.oldPassword(), data.newPassword());
        return Api.done();
    }

    @GetMapping("/auth/me")
    Api<Row> me() {
        Actor user = Actor.current();
        var info = db.one("select id,account,display_name,student_no from sys_user where id=?", user.uid());
        var menus = db.list("""
            select p.code,p.name,p.route from sys_permission p join sys_role_permission rp on p.id=rp.permission_id
            join sys_role r on r.id=rp.role_id where r.code=? and p.kind=r.kind and p.route is not null and visible
            order by p.sort_no,p.id
            """, user.role());
        return Api.ok(info.with("role", user.role()).with("kind", user.kind()).with("grants", user.grants())
            .with("menus", menus).with("institution", db.one(
                "select config_value from sys_config where config_key='institution'").str("configValue")));
    }

    @GetMapping("/notifications")
    Api<Page<Row>> notifications(@RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return Api.ok(db.page("select id,title,content,read_at,created_at from notification where user_id=? order by id desc",
            page, size, Actor.userId()));
    }

    @PostMapping("/notifications/{id}/read")
    Api<Void> read(@PathVariable long id) {
        if (db.update("update notification set read_at=coalesce(read_at,utc_timestamp(3)) where id=? and user_id=?",
            id, Actor.userId()) == 0) throw Problem.missing();
        return Api.done();
    }
}
