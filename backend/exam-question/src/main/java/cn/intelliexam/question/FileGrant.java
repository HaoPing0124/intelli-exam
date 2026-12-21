package cn.intelliexam.question;

import cn.intelliexam.security.Actor;

/** 考试与复习模块只授权个人有权查看的卷题图片，课件始终单独鉴权。 */
public interface FileGrant {
    boolean permits(Actor actor,long fileId);
}
