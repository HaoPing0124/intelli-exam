package cn.intelliexam.security;

import cn.intelliexam.common.*;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class Sessions {
    private static final Duration LIFE = Duration.ofHours(12);
    private static final String SESSION = "ie:v2:session:";
    private final Db db;
    private final Passwords passwords;
    private final Tokens tokens;
    private final RateLimits limits;
    private final StringRedisTemplate redis;
    private final TransactionTemplate transaction;

    public Sessions(Db db, Passwords passwords, Tokens tokens, RateLimits limits,
                    StringRedisTemplate redis, TransactionTemplate transaction) {
        this.db = db;
        this.passwords = passwords;
        this.tokens = tokens;
        this.limits = limits;
        this.redis = redis;
        this.transaction = transaction;
    }

    public record Ticket(String accessToken, String refreshToken, Instant expiresAt) {}

    public Ticket login(String account, String password, String ip) {
        account = account.strip().toLowerCase(Locale.ROOT);
        String accountHash = Crypto.digest(account);
        String source = Crypto.digest(ip);
        limits.check(source, "login", 120, 60);
        limits.check(accountHash, "login-account", 12, 60);
        Row user = db.find("select id,password_hash,enabled,auth_version from sys_user where account=?", account)
            .orElseGet(Row::new);
        boolean ok = passwords.matches(password, user.str("passwordHash")) && user.yes("enabled");
        if (!ok) {
            log(user, accountHash, source, false);
            throw new Problem(401, "LOGIN_FAILED", "账号或密码错误，或账号已停用");
        }
        // BCrypt 在事务外完成。拿到行锁后再次核对登录版本，覆盖并发重置密码。
        return transaction.execute(status -> {
            Row locked = db.one("select auth_version,enabled from sys_user where id=? for update", user.id());
            if (!locked.yes("enabled") || locked.num("authVersion") != user.num("authVersion"))
                throw Problem.unauthenticated();
            String sid = UUID.randomUUID().toString();
            String refresh = Crypto.token(32);
            Instant now = db.now(), until = now.plus(LIFE);
            db.update("""
                insert into auth_session(sid,user_id,auth_version,refresh_hash,expires_at)
                values (?,?,?,?,?)
                """, sid, user.id(), user.num("authVersion"), Crypto.digest(refresh), until);
            log(user, accountHash, source, true);
            try {
                redis.opsForValue().set(SESSION + sid, user.id() + ":" + user.num("authVersion"),
                    Duration.between(Instant.now(), until));
            } catch (DataAccessException ex) {
                throw Problem.unavailable("暂时无法建立会话");
            }
            return ticket(user.id(), sid, refresh, now, until);
        });
    }

    private void log(Row user, String account, String ip, boolean success) {
        db.update("""
            insert into sys_login_log(user_id,account_hash,source_hash,success,trace_id) values (?,?,?,?,?)
            """, user.get("id"), account, ip, success, TraceFilter.id());
    }

    private Ticket ticket(long user, String sid, String refresh, Instant now, Instant until) {
        Instant expiry = now.plusSeconds(900);
        if (expiry.isAfter(until)) expiry = until;
        return new Ticket(tokens.issue(user, sid, now, expiry), sid + "." + refresh, expiry);
    }

    private void validateCache(String sid, Row record) {
        String state;
        try {
            state = redis.opsForValue().get(SESSION + sid);
        } catch (DataAccessException ex) {
            throw new Problem(503, "SESSION_UNAVAILABLE", "会话服务暂不可用，请保留页面稍后重试");
        }
        if (!(record.id("userId") + ":" + record.num("authVersion")).equals(state))
            throw Problem.unauthenticated();
    }

    /** 每次读取当前授权。缓存过期、账户被禁用、会话撤销或角色变更均不能沿用旧权限。 */
    public Actor authenticate(String raw) {
        var jwt = tokens.decode(raw);
        String sid = jwt.getClaimAsString("sid");
        return verify(sid, Long.parseLong(jwt.getSubject()));
    }

    public Actor verify(String sid, long uid) {
        var rows = db.list("""
            select s.user_id,s.auth_version,r.kind,r.code as role_code,p.code
            from auth_session s join sys_user u on u.id=s.user_id and u.auth_version=s.auth_version
            join sys_user_role ur on ur.user_id=u.id join sys_role r on r.id=ur.role_id
            left join sys_role_permission rp on rp.role_id=r.id
            left join sys_permission p on p.id=rp.permission_id and p.kind=r.kind
            where s.sid=? and s.user_id=? and u.enabled=1 and s.revoked_at is null
            and s.expires_at>utc_timestamp(3)
            """, sid, uid);
        if (rows.isEmpty()) throw Problem.unauthenticated();
        var first = rows.getFirst();
        validateCache(sid, first);
        return new Actor(uid, sid, first.str("roleCode"), first.str("kind"),
            rows.stream().map(r -> r.str("code")).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet()));
    }

    @Transactional
    public Ticket refresh(String refreshToken) {
        String[] parts = refreshToken.split("\\.", 2);
        if (parts.length != 2 || parts[0].length() != 36) throw Problem.unauthenticated();
        String sid = parts[0];
        Row session = db.find("""
            select s.user_id,s.auth_version,s.refresh_hash,s.expires_at from auth_session s
            join sys_user u on u.id=s.user_id and u.enabled=1 and u.auth_version=s.auth_version
            where sid=? and revoked_at is null for update
            """, sid).orElseThrow(Problem::unauthenticated);
        Instant now = db.now();
        if (!now.isBefore(session.time("expiresAt")) || !Crypto.same(Crypto.digest(parts[1]), session.str("refreshHash")))
            throw Problem.unauthenticated();
        validateCache(sid, session);
        String next = Crypto.token(32);
        db.update("update auth_session set refresh_hash=? where sid=?", Crypto.digest(next), sid);
        return ticket(session.id("userId"), sid, next, now, session.time("expiresAt"));
    }

    @Transactional
    public void logout() {
        Actor actor = Actor.current();
        db.update("update auth_session set revoked_at=utc_timestamp(3) where sid=? and user_id=?",
            actor.sid(), actor.uid());
        try { redis.delete(SESSION + actor.sid()); }
        catch (DataAccessException ignored) { /* MySQL 的撤销标记同样阻止旧令牌。 */ }
    }

    @Transactional
    public void revoke(long uid) {
        db.update("update sys_user set auth_version=auth_version+1 where id=?", uid);
        db.update("update auth_session set revoked_at=utc_timestamp(3) where user_id=? and revoked_at is null", uid);
    }

    public void verifyPassword(String password) {
        limits.check(String.valueOf(Actor.userId()), "verify", 6, 60);
        var hash = db.one("select password_hash from sys_user where id=?", Actor.userId()).str("passwordHash");
        if (!passwords.matches(password, hash)) throw new Problem(403, "PASSWORD_INVALID", "二次验证未通过");
    }

    public void changePassword(String oldPassword, String newPassword) {
        verifyPassword(oldPassword);
        String hash = passwords.hash(newPassword);
        Actor actor = Actor.current();
        transaction.executeWithoutResult(status -> {
            db.one("select id from sys_user where id=? for update", actor.uid());
            verify(actor.sid(), actor.uid());
            db.update("update sys_user set password_hash=?,version=version+1 where id=?", hash, actor.uid());
            revoke(actor.uid());
            new Audit(db).record("PASSWORD_CHANGED", actor.uid(), "本人修改，撤销全部会话");
        });
    }
}
