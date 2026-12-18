package cn.intelliexam;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Db;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
public class HealthController {
    private final Db db;
    public HealthController(Db db) { this.db = db; }

    public record Status(Instant serverTime) {}

    @GetMapping("/api/v1/health")
    Api<Status> health() { return Api.ok(new Status(db.now())); }
}
