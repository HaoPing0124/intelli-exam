package cn.intelliexam.ai.assistant;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

import static cn.intelliexam.ai.assistant.AssistantController.AssistantReceipt;

/** 只在持有会话、动作行锁的事务中保存，业务审计与回执一起提交。 */
@Component
record AssistantStore(Db db, Json json, Audit audit) {
    AssistantReceipt save(AssistantReceipt receipt, String proposal, String hash) {
        int changed=db.update("""
            update assistant_action set status=?,receipt=?,proposal=?,plan_hash=coalesce(?,plan_hash),
              expires_at=coalesce(?,expires_at) where id=? and user_id=?
            """,receipt.status(),json.write(receipt),proposal,hash,
            receipt.plan()==null?null:receipt.plan().expiresAt(),receipt.actionId(),Actor.userId());
        if(changed!=1)throw Problem.missing();
        audit.record("ASSISTANT_"+receipt.status(),receipt.actionId(),hash==null?"操作助手":"计划摘要 "+hash);
        return receipt;
    }

    AssistantReceipt propose(Row action, AssistantReceipt receipt, AssistantPlanner.Draft draft, Object snapshot) {
        String proposal=json.write(draft);
        Instant until=receipt.plan()==null?action.time("expiresAt"):receipt.plan().expiresAt();
        String hash=fingerprint(action,proposal,json.write(receipt),until,snapshot);
        return save(receipt,proposal,hash);
    }

    boolean intact(Row action, Object snapshot) {
        String hash=action.str("planHash");
        Instant until=action.time("expiresAt");
        return hash!=null && db.now().isBefore(until) && Crypto.same(hash,
            fingerprint(action,action.str("proposal"),action.str("receipt"),until,snapshot));
    }

    private String fingerprint(Row action, String proposal, String receipt, Instant until, Object snapshot) {
        return Crypto.digest(json.write(List.of(Actor.userId(),action.str("sessionId"),action.str("id"),
            action.str("requestHash"),proposal,receipt,until,snapshot)));
    }

    AssistantReceipt expired(Row action) {
        if("CLARIFY".equals(action.str("status")))
            db.update("update assistant_session set awaiting_name=0 where id=?",action.str("sessionId"));
        return save(AssistantReceipt.note(action.str("id"),"EXPIRED",
            "卡片已过期，或授权、目标、人员及计划已变化。未写入，请重新发送并核对。"),null,null);
    }
}
