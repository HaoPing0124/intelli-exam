package cn.intelliexam.security;

import cn.intelliexam.common.Problem;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;

@Component
public class Passwords {
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(11);
    private final String dummy = bcrypt.encode(cn.intelliexam.common.Crypto.token(24));
    public String hash(String password) {
        Problem.require(valid(password), "密码至少 10 个字符，UTF-8 编码最多 72 字节");
        return bcrypt.encode(password);
    }

    private boolean valid(String value) {
        return value != null && value.length() >= 10 && value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    public boolean matches(String password, String encoded) {
        if (!valid(password)) return false;
        return bcrypt.matches(password, encoded == null ? dummy : encoded) && encoded != null;
    }
}
