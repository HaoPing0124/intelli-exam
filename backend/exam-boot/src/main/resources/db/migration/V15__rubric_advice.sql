-- 模型建议与正式评分完全分开。先提交唯一的 RUNNING 记录，再在事务外访问模型。
-- 同一卷题由多位任课教师复核时只调用一次，teacher_id 为发起调用的教师。
CREATE TABLE rubric_advice (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    item_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    grading_version INT NOT NULL,
    answer_version INT NOT NULL,
    question_version_id BIGINT NOT NULL,
    rubric_version CHAR(64) CHARACTER SET ascii NOT NULL,
    template_version VARCHAR(40) CHARACTER SET ascii NOT NULL,
    config_digest CHAR(64) CHARACTER SET ascii NOT NULL,
    model_trace CHAR(36) CHARACTER SET ascii,
    status ENUM('RUNNING','REVIEW','MANUAL') NOT NULL,
    review_signal VARCHAR(40) NOT NULL,
    needs_evidence BOOLEAN NOT NULL DEFAULT FALSE,
    total DECIMAL(10,2),
    confidence DECIMAL(7,6),
    items_json JSON NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    finished_at DATETIME(3),
    FOREIGN KEY (item_id) REFERENCES grading_record(item_id),
    FOREIGN KEY (teacher_id) REFERENCES sys_user(id),
    FOREIGN KEY (question_version_id) REFERENCES question_version(id),
    UNIQUE KEY uk_rubric_call (item_id,grading_version,answer_version,question_version_id,
                                rubric_version,template_version,config_digest),
    INDEX idx_rubric_trace (model_trace),
    CHECK (grading_version > 0 AND answer_version >= 0 AND JSON_TYPE(items_json) = 'ARRAY'),
    CHECK ((status='RUNNING' AND finished_at IS NULL) OR (status<>'RUNNING' AND finished_at IS NOT NULL)),
    CHECK ((status='REVIEW' AND model_trace IS NOT NULL AND total IS NOT NULL AND total>=0
            AND confidence IS NOT NULL AND confidence BETWEEN 0 AND 1 AND JSON_LENGTH(items_json) BETWEEN 1 AND 30)
           OR (status<>'REVIEW' AND total IS NULL AND confidence IS NULL AND JSON_LENGTH(items_json)=0))
) ENGINE=InnoDB;

-- 逐人记录成功取回建议或转人工的请求。并发等待者未取得建议，不计入复核或排序。
CREATE TABLE rubric_advice_access (
    advice_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    first_requested_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    last_requested_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (advice_id,teacher_id),
    FOREIGN KEY (advice_id) REFERENCES rubric_advice(id),
    FOREIGN KEY (teacher_id) REFERENCES sys_user(id),
    INDEX idx_rubric_teacher (teacher_id,advice_id)
) ENGINE=InnoDB;

-- 仅比较签认人本人签认前最后一次请求到的有效建议与首次签认值。
-- 请求记录不能证明阅读或采纳，签认分不能用作独立盲评金标准。后续改分不会改写此处的对照。
CREATE SQL SECURITY INVOKER VIEW rubric_advice_signoff AS
    SELECT advice_id,item_id,question_version_id,rubric_version,grading_version,graded_by,
           last_requested_at,signed_at,suggested_score,signed_score,signed_score<>suggested_score AS score_changed
    FROM (
        SELECT r.id AS advice_id,r.item_id,r.question_version_id,r.rubric_version,r.grading_version,h.graded_by,
               x.last_requested_at,h.created_at AS signed_at,r.total AS suggested_score,h.new_score AS signed_score,
               ROW_NUMBER() OVER (PARTITION BY h.id ORDER BY x.last_requested_at DESC,r.id DESC) AS recency
        FROM rubric_advice r
        JOIN rubric_advice_access x ON x.advice_id=r.id
        JOIN grading_history h ON h.item_id=r.item_id AND h.version=r.grading_version+1 AND h.graded_by=x.teacher_id
        WHERE r.status='REVIEW' AND h.old_score IS NULL AND h.correction_id IS NULL AND x.last_requested_at<=h.created_at
    ) signed_reviews WHERE recency=1;
