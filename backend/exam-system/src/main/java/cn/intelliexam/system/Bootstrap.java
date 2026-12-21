package cn.intelliexam.system;

import cn.intelliexam.common.Db;
import cn.intelliexam.security.Passwords;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class Bootstrap implements ApplicationRunner {
    private final Db db;
    private final Passwords passwords;
    private final String secret;
    public Bootstrap(Db db, Passwords passwords, @Value("${ie.bootstrap-password}") String secret) {
        this.db = db;
        this.passwords = passwords;
        this.secret = secret;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        db.one("select id from sys_role where code='ADMIN' for update");
        if (db.count("select count(*) from sys_user") != 0) return;
        if (secret.isBlank()) throw new IllegalStateException("首次启动请设置 BOOTSTRAP_PASSWORD");
        long id = db.insert("insert into sys_user(account,display_name,password_hash) values ('admin','系统管理员',?)",
            passwords.hash(secret));
        db.update("insert into sys_user_role(user_id,role_id) select ?,id from sys_role where code='ADMIN'", id);
    }
}
