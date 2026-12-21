package cn.intelliexam.security;

import cn.intelliexam.common.Db;
import cn.intelliexam.common.TraceFilter;
import org.springframework.stereotype.Service;

@Service
public class Audit {
    private final Db db;
    public Audit(Db db) { this.db = db; }

    /** details 只接收业务摘要，不传原始请求、密码或学生答案。 */
    public void record(String action, Object target, String details) {
        db.update("insert into sys_operation_log(operator_id,action,target,details,trace_id) values (?,?,?,?,?)",
            Actor.userId(), action, String.valueOf(target), details, TraceFilter.id());
    }
}
