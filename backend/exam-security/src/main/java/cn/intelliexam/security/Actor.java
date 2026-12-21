package cn.intelliexam.security;

import cn.intelliexam.common.Problem;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Set;

/** 学生、教师和审计操作者一律从已验证身份取得，不能来自请求正文。 */
public record Actor(long uid, String sid, String role, String kind, Set<String> grants) {
    public static Actor current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Actor actor)) throw Problem.unauthenticated();
        return actor;
    }

    public static Actor require(String grant) {
        Actor actor = current();
        if (!actor.grants.contains(grant)) throw Problem.denied();
        return actor;
    }

    public boolean is(String category) { return kind.equals(category); }
    public static long userId() { return current().uid(); }
}
