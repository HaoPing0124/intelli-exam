<script setup lang="ts">
import { when, type Exam } from '../api/exams'
defineProps<{ exam: Exam }>()
</script>
<template>
  <div class="terms">
    <div class="opening">
      <small>考试时间 · {{ exam.timezone }}</small>
      <div>
        {{ when(exam.startsAt, exam.timezone) }} <span>至</span>
        {{ when(exam.endsAt, exam.timezone) }}
      </div>
      <p>
        时长 {{ exam.minutes }} 分钟 · 满分 {{ exam.fullScore }} 分 · 及格 {{ exam.passScore }} 分
      </p>
    </div>
    <p v-if="exam.instructions" class="text">{{ exam.instructions }}</p>
    <dl>
      <dt>入场与截止</dt>
      <dd>
        {{
          exam.lateMinutes ? '开考后 ' + exam.lateMinutes + ' 分钟内可入场。' : '结束前可入场。'
        }}从首次入场开始计时，刷新或离线不停表。到达个人时限或统一结束时间即收卷，取较早者。
      </dd>
      <dt>作答次数</dt>
      <dd>
        最多 {{ exam.maxAttempts }} 次<span v-if="exam.maxAttempts > 1"
          >，计入{{ exam.selection === 'HIGHEST' ? '最高分' : '最后一次分数' }}</span
        >。{{
          exam.minSubmitMinutes
            ? '至少作答 ' + exam.minSubmitMinutes + ' 分钟后方可交卷。'
            : '可提前交卷。'
        }}{{ exam.shuffleQuestions ? '分区内随机题序。' : ''
        }}{{ exam.shuffleOptions ? '随机选项顺序。' : '' }}
      </dd>
      <dt>考场规则</dt>
      <dd>
        切出页面、失去焦点、退出全屏及多标签冲突会被记录。<strong
          v-if="exam.switchPolicy === 'FORCE'"
          class="error"
          >累计 {{ exam.switchLimit }} 次将强制交卷。</strong
        ><span v-else>异常仅作提示和记录。</span
        ><strong v-if="exam.allowForce">授权监考教师可说明理由后强制收卷。</strong>
      </dd>
      <dt>成绩与答案</dt>
      <dd>
        教师公布后{{
          exam.scoresAt ? '最早于 ' + when(exam.scoresAt, exam.timezone) : ''
        }}可查分。{{
          exam.answersAt
            ? '答案最早于 ' + when(exam.answersAt, exam.timezone) + ' 开放。'
            : '不开放参考答案。'
        }}
      </dd>
    </dl>
  </div>
</template>
<style scoped>
.terms {
  font-size: 14px;
  color: var(--ink);
  line-height: 1.75;
}
.opening {
  background: #eef6f7;
  padding: 16px 18px;
  border-radius: 12px;
}
.opening div {
  font-weight: 700;
  font-size: 16px;
  margin: 4px 0;
}
.opening span,
.opening small {
  color: var(--muted);
  font-weight: 400;
}
.text {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  padding: 18px 0 0;
}
dl {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 14px 18px;
  margin: 18px 0;
}
dd {
  margin: 0;
}
dt {
  color: var(--muted);
}
</style>
