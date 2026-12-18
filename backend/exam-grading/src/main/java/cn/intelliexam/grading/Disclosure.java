package cn.intelliexam.grading;

/** 成绩、错题及学习报告共同使用的开放条件。仅传入开发时固定的 SQL 列名。 */
public final class Disclosure {
    private Disclosure(){}
    public static final String VISIBLE="""
         e.status in ('PUBLISHED','ARCHIVED') and e.results_at is not null
         and (e.scores_at is null or e.scores_at<=utc_timestamp(3))
        """;

    /** 本人其他未开放场次若复用同一冻结题版，不允许从旧成绩反推出答案。 */
    public static String unshared(String user,String version){
        if(!user.matches("[a-z]+[.]user_id")||!version.matches("[a-z]+[.]question_version_id"))
            throw new IllegalArgumentException("只接受固定的用户和题目版本列");
        return """
            not exists(
              select 1 from exam_candidate ec join exam other on other.id=ec.exam_id
              join paper_question other_item on other_item.paper_version_id=other.paper_version_id
              where ec.user_id=%s and ec.enabled=1 and other_item.question_version_id=%s
                and other.status not in ('DRAFT','CANCELLED') and
                (other.status not in ('PUBLISHED','ARCHIVED') or other.results_at is null or
                 other.scores_at>utc_timestamp(3) or other.answers_at is null or other.answers_at>utc_timestamp(3)))
            """.formatted(user,version);
    }
}
