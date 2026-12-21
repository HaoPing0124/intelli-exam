package cn.intelliexam.system;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;

@Service
public class AccountService {
    private final Db db;
    private final Passwords passwords;
    private final Sessions sessions;
    private final Audit audit;
    private final TransactionTemplate tx;

    public AccountService(Db db, Passwords passwords, Sessions sessions, Audit audit, TransactionTemplate tx) {
        this.db=db; this.passwords=passwords; this.sessions=sessions; this.audit=audit; this.tx=tx;
    }

    public record NewUser(@NotBlank @Pattern(regexp="[A-Za-z0-9_.@-]{2,60}") String account,
        @NotBlank @Size(max=60) String displayName, @Size(max=40) String studentNo,
        @NotBlank @Size(max=72) String password, @NotBlank String role) {}
    public record Edit(@NotBlank @Size(max=60) String displayName, @Size(max=40) String studentNo,
        @NotBlank String role, boolean enabled, @NotNull Integer version) {}

    private static String number(String s) { return s==null || s.isBlank() ? null : s.strip(); }

    private Row targetRole(String code) {
        Row target=db.one("select id,kind,code from sys_role where code=?",code);
        // 分权管理员不可通过给自己或他人创建高权限账号获得新权限。
        if (target.str("kind").equals("ADMIN") && !Actor.current().role().equals("ADMIN")) throw Problem.denied();
        return target;
    }

    private Row lockTarget(long id) {
        if(id==Actor.userId()) throw Problem.conflict("不能在管理端更改本人，请在个人中心操作");
        Row row=db.one("""
            select u.id,u.version,u.enabled,r.code,r.kind from sys_user u
            join sys_user_role ur on u.id=ur.user_id join sys_role r on ur.role_id=r.id
            where u.id=? for update
            """, id);
        if(row.str("kind").equals("ADMIN")&&!Actor.current().role().equals("ADMIN")) throw Problem.denied();
        return row;
    }

    public List<Row> create(List<NewUser> users) {
        Actor actor=Actor.require("user.manage");
        Problem.require(!users.isEmpty() && users.size()<=100,"每批 1 至 100 人");
        Set<String> accounts=new HashSet<>(), numbers=new HashSet<>();
        List<Row> roles=new ArrayList<>();
        for(int i=0;i<users.size();i++){
            NewUser u=users.get(i);
            String no=number(u.studentNo());
            Problem.require(accounts.add(u.account().toLowerCase(Locale.ROOT)) && (no==null||numbers.add(no)),
                "第 "+(i+1)+" 行账号或学号在批次内重复");
            if(db.count("select count(*) from sys_user where account=? or student_no=?",u.account(),no)>0)
                throw Problem.conflict("第 "+(i+1)+" 行账号或学号已存在");
            roles.add(targetRole(u.role()));
        }
        // 慢哈希在事务外完成，避免导入时长期占用数据库连接。
        var hashes=users.stream().map(u->passwords.hash(u.password())).toList();
        return tx.execute(status->{
            List<Row> result=new ArrayList<>();
            for(int i=0;i<users.size();i++){
                NewUser u=users.get(i);
                long id=db.insert("""
                    insert into sys_user(account,student_no,display_name,password_hash,created_by) values (?,?,?,?,?)
                    """,u.account(),number(u.studentNo()),u.displayName().strip(),hashes.get(i),actor.uid());
                db.update("insert into sys_user_role(user_id,role_id) values (?,?)",id,roles.get(i).id());
                audit.record("USER_CREATE",id,roles.get(i).str("code"));
                result.add(new Row().with("id",String.valueOf(id)).with("account",u.account()));
            }
            return result;
        });
    }

    public void edit(long id, Edit edit) {
        Actor.require("user.manage");
        tx.executeWithoutResult(status->{
            Row prior=lockTarget(id), role=targetRole(edit.role());
            if(prior.num("version")!=edit.version()) throw Problem.conflict("账号已变更，请刷新");
            db.update("update sys_user set display_name=?,student_no=?,enabled=?,version=version+1 where id=?",
                edit.displayName().strip(),number(edit.studentNo()),edit.enabled(),id);
            db.update("update sys_user_role set role_id=? where user_id=?",role.id(),id);
            if(!prior.str("code").equals(role.str("code")) || !edit.enabled()) sessions.revoke(id);
            audit.record("USER_UPDATE",id,prior.str("code")+" → "+role.str("code")+"，启用="+edit.enabled());
        });
    }

    public void revoke(long id, String password) {
        Actor.require("user.manage");
        String hash=password==null?null:passwords.hash(password);
        tx.executeWithoutResult(status->{
            lockTarget(id);
            if(hash!=null) db.update("update sys_user set password_hash=?,version=version+1 where id=?",hash,id);
            sessions.revoke(id);
            audit.record(hash==null?"SESSION_REVOKE":"PASSWORD_RESET",id,"撤销全部会话");
        });
    }
}
