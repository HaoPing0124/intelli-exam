package cn.intelliexam.security;

import cn.intelliexam.common.Problem;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

final class BearerFilter extends OncePerRequestFilter {
    private final Sessions sessions;
    private final JsonMapper json;
    BearerFilter(Sessions sessions, JsonMapper json) {
        this.sessions = sessions;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Actor actor = sessions.authenticate(header.substring(7));
                var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (Problem problem) {
                SecurityConfig.error(res, problem, json);
                return;
            } catch (DataAccessException e) {
                SecurityConfig.error(res, Problem.unavailable("身份校验服务暂不可用"), json);
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
