package cn.intelliexam.system;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.ZoneId;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class SystemController {
    private final Db db;
    private final Audit audit;
    private final ConfigMapper config;
    public SystemController(Db db, Audit audit, ConfigMapper config){this.db=db;this.audit=audit;this.config=config;}

    @GetMapping("/system/overview")
    Api<Row> overview(){
        Actor.require("system.overview");
        return Api.ok(new Row().with("accounts",db.count("select count(*) from sys_user"))
            .with("active",db.count("select count(*) from sys_user where enabled=1"))
            .with("sessions",db.count("""
                select count(*) from auth_session s join sys_user u on s.user_id=u.id and s.auth_version=u.auth_version
                where s.expires_at>utc_timestamp(3) and s.revoked_at is null and u.enabled=1
                """))
            .with("loginTrend",db.list("""
                select date_format(created_at,'%Y-%m-%d') as day,sum(success) as success,count(*)-sum(success) as failure
                from sys_login_log where created_at>=utc_date()-interval 6 day group by day order by day
                """))
            .with("roles",db.list("""
                select r.name,count(ur.user_id) as total from sys_role r left join sys_user_role ur on ur.role_id=r.id
                group by r.id order by r.id
                """)).with("serverTime",db.now()));
    }

    @GetMapping("/roles")
    Api<List<Row>> roles(){
        Actor a=Actor.current();
        if(!a.grants().contains("role.manage")&&!a.grants().contains("user.manage"))throw Problem.denied();
        var list=db.list("select id,code,name,kind,builtin,version from sys_role order by id");
        if(a.grants().contains("role.manage")){
            var grants=db.list("select role_id,permission_id from sys_role_permission");
            for(Row r:list) r.with("permissions",grants.stream().filter(g->g.id("roleId")==r.id())
                .map(g->g.str("permissionId")).toList());
        }
        return Api.ok(list);
    }

    public record Role(@NotBlank @Pattern(regexp="[A-Z][A-Z0-9_]{1,39}") String code,
        @NotBlank @Size(max=60) String name,@NotBlank @Pattern(regexp="ADMIN|TEACHER|STUDENT") String kind,
        @NotEmpty @Size(max=50) Set<@NotNull Long> permissions,Integer version){}

    @Transactional
    @PostMapping("/roles")
    Api<String> saveRole(@Valid @RequestBody Role role){
        var actor=Actor.require("role.manage");
        if(!actor.role().equals("ADMIN") && role.kind().equals("ADMIN"))throw Problem.denied();
        var old=db.find("select id,kind,builtin,version from sys_role where code=? for update",role.code());
        long id;
        if(old.isPresent()){
            var prior=old.get();
            if(prior.yes("builtin")) throw Problem.conflict("内置角色只读，请创建自定义角色");
            if(!prior.str("kind").equals(role.kind())) throw Problem.denied();
            if(!Objects.equals(role.version(),prior.num("version")))throw Problem.conflict("角色版本已变化");
            id=prior.id();
            db.update("update sys_role set name=?,version=version+1 where id=?",role.name().strip(),id);
            db.update("delete from sys_role_permission where role_id=?",id);
        } else {
            id=db.insert("insert into sys_role(code,name,kind) values (?,?,?)",role.code(),role.name().strip(),role.kind());
        }
        for(long grant:role.permissions()){
            int n=db.update("""
                insert into sys_role_permission(role_id,permission_id)
                select ?,id from sys_permission where id=? and kind=?
                """,id,grant,role.kind());
            if(n!=1) throw Problem.denied();
        }
        audit.record("ROLE_GRANTS",id,role.code()+" "+role.permissions());
        return Api.ok(String.valueOf(id));
    }

    @GetMapping("/permissions")
    Api<List<Row>> permissions(){
        Actor.require("role.manage");
        return Api.ok(db.list("select id,code,kind,name,route,sort_no,visible from sys_permission order by kind,sort_no,id"));
    }

    public record Menu(@NotBlank @Size(max=40) String name,@Min(0) @Max(999) int sortNo,boolean visible){}
    @Transactional
    @PutMapping("/permissions/{id}")
    Api<Void> editMenu(@PathVariable long id,@Valid @RequestBody Menu data){
        Actor.require("role.manage");
        if(db.update("update sys_permission set name=?,sort_no=?,visible=? where id=? and route is not null",
            data.name().strip(),data.sortNo(),data.visible(),id)==0) throw Problem.missing();
        audit.record("MENU_UPDATE",id,"顺序="+data.sortNo()+"，可见="+data.visible());return Api.done();
    }

    @GetMapping("/system/settings")
    Api<List<ConfigMapper.Config>> settings(){
        Actor.require("config.manage");return Api.ok(config.settings());
    }

    public record Setting(@NotNull @Size(max=150) String value,@NotNull Integer version){}
    @Transactional
    @PutMapping("/system/settings/{key}")
    Api<Void> update(@PathVariable String key,@RequestBody @Valid Setting data){
        Actor actor=Actor.require("config.manage");
        String v=data.value().strip();
        switch(key){
            case "institution" -> Problem.require(!v.isBlank()&&v.length()<=40,"机构名称长度为 1 至 40");
            case "term" -> Problem.require(v.length()<=60,"学期最长 60 字");
            case "timezone" -> Problem.require(ZoneId.getAvailableZoneIds().contains(v),"请填写 IANA 时区");
            case "audit_retention_days" -> Problem.require(v.matches("[1-9][0-9]{0,3}"),"保留天数为 1 至 9999");
            default -> throw Problem.missing();
        }
        if(db.update("""
            update sys_config set config_value=?,version=version+1,updated_by=? where config_key=? and version=?
            """,v,actor.uid(),key,data.version())==0) throw Problem.conflict("配置已更新，请刷新");
        audit.record("SETTING_UPDATE",key,"版本 "+(data.version()+1));return Api.done();
    }

    @GetMapping("/system/logs")
    Api<Page<Row>> logs(@RequestParam(defaultValue="operation") String type,@RequestParam(defaultValue="1") int page,
                       @RequestParam(defaultValue="20") int size){
        Actor.require("log.read");
        String sql=switch(type){
            case "operation" -> """
                select l.id,l.operator_id,u.display_name,l.action,l.target,l.details,l.trace_id,l.created_at
                from sys_operation_log l left join sys_user u on l.operator_id=u.id order by l.id desc
                """;
            case "login" -> """
                select l.id,l.user_id,u.display_name,l.success,l.trace_id,l.created_at
                from sys_login_log l left join sys_user u on l.user_id=u.id order by l.id desc
                """;
            default -> throw Problem.bad("未知日志类型");
        };
        return Api.ok(db.page(sql,page,size));
    }
}
