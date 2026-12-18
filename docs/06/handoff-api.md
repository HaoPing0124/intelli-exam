# 2026-12-18 云电脑交接前接口回归

本机隔离实例，测试用合成数据。本次运行使用 python -X utf8 -m unittest discover -s tests/api -v。下列名称提取自 unittest 输出，已去除本机用户路径和依赖警告。openpyxl 报工作簿无默认样式，单元格相关断言通过。

|编号|测试函数与类|实际|
|---|---|---|
|1|test_empty_export_and_trends (test_analysis.AnalysisTest.test_empty_export_and_trends)|通过|
|2|test_practice_isolated_and_idempotent (test_analysis.AnalysisTest.test_practice_isolated_and_idempotent)|通过|
|3|test_statistics (test_analysis.AnalysisTest.test_statistics)|通过|
|4|test_wrong_filters_and_release (test_analysis.AnalysisTest.test_wrong_filters_and_release)|通过|
|5|test_enter_race_version_conflict_and_submit (test_attempts.AttemptsTest.test_enter_race_version_conflict_and_submit)|通过|
|6|test_expiry_and_absence (test_attempts.AttemptsTest.test_expiry_and_absence)|通过|
|7|test_explicit_retake_and_early_submission (test_attempts.AttemptsTest.test_explicit_retake_and_early_submission)|通过|
|8|test_takeover_and_switches (test_attempts.AttemptsTest.test_takeover_and_switches)|通过|
|9|test_class_join_and_roster (test_courses.CourseTest.test_class_join_and_roster)|通过|
|10|test_conflicting_create (test_courses.CourseTest.test_conflicting_create)|通过|
|11|test_invite_rotation_and_atomic_roster (test_courses.CourseTest.test_invite_rotation_and_atomic_roster)|通过|
|12|test_teacher_and_class_scope (test_courses.CourseTest.test_teacher_and_class_scope)|通过|
|13|test_tree_cycles_and_versions (test_courses.CourseTest.test_tree_cycles_and_versions)|通过|
|14|test_constraints (test_exam.ExamTest.test_constraints)|通过|
|15|test_draft_edit_and_publish_race (test_exam.ExamTest.test_draft_edit_and_publish_race)|通过|
|16|test_snapshot_and_cancellation (test_exam.ExamTest.test_snapshot_and_cancellation)|通过|
|17|test_correct_key_and_regrade (test_grading.GradingTest.test_correct_key_and_regrade)|通过|
|18|test_last_and_delay (test_grading.GradingTest.test_last_and_delay)|通过|
|19|test_manual_and_score_disclosure (test_grading.GradingTest.test_manual_and_score_disclosure)|通过|
|20|test_administration_denied (test_identity.IdentityTest.test_administration_denied)|通过|
|21|test_batch_rolls_back_on_duplicate (test_identity.IdentityTest.test_batch_rolls_back_on_duplicate)|通过|
|22|test_custom_role_is_scoped (test_identity.IdentityTest.test_custom_role_is_scoped)|通过|
|23|test_no_credentials_in_administration (test_identity.IdentityTest.test_no_credentials_in_administration)|通过|
|24|test_revocation_reset_and_disable (test_identity.IdentityTest.test_revocation_reset_and_disable)|通过|
|25|test_settings_require_current_version (test_identity.IdentityTest.test_settings_require_current_version)|通过|
|26|test_preview_edit_duplicate_confirm_export (test_import.ImportTest.test_preview_edit_duplicate_confirm_export)|通过|
|27|test_reject_wrong_file_or_header (test_import.ImportTest.test_reject_wrong_file_or_header)|通过|
|28|test_review_word_and_pdf (test_import.ImportTest.test_review_word_and_pdf)|通过|
|29|test_freeze_revision_and_race (test_papers.PaperTest.test_freeze_revision_and_race)|通过|
|30|test_illegal_and_duplicate (test_papers.PaperTest.test_illegal_and_duplicate)|通过|
|31|test_sample_and_pair (test_papers.PaperTest.test_sample_and_pair)|通过|
|32|test_bad_choices_rubric_and_file (test_questions.QuestionTest.test_bad_choices_rubric_and_file)|通过|
|33|test_four_kinds_and_no_cross_course (test_questions.QuestionTest.test_four_kinds_and_no_cross_course)|通过|
|34|test_history_and_sanitizing (test_questions.QuestionTest.test_history_and_sanitizing)|通过|
|35|test_private_storage (test_questions.QuestionTest.test_private_storage)|通过|
|36|test_missing_and_malformed (test_sessions.SessionTest.test_missing_and_malformed)|通过|
|37|test_rotate_once_and_logout (test_sessions.SessionTest.test_rotate_once_and_logout)|通过|
|38|test_wrong_password (test_sessions.SessionTest.test_wrong_password)|通过|

Ran 38 tests in 75.602s
OK
