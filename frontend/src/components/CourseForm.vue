<script setup lang="ts">
import { ref } from 'vue'
import { ElDialog } from 'element-plus'
import { get, post, put, normalizeError } from '../api/client'
import { type Course } from '../api/courses'
import { confirmAction, useAction } from '../api/actions'
const emit = defineEmits<{ saved: [course: Course] }>()
const model = ref({ name: '', description: '', timezone: 'Asia/Shanghai', term: '' })
const editing = ref<Course>(),
  visible = ref(false)
const { run, busy } = useAction()
function show(current?: Course, prefill = '', description = '') {
  return run(async () => {
    editing.value = current
    if (current)
      model.value = {
        name: current.name,
        description: current.description,
        term: current.term,
        timezone: current.timezone,
      }
    else
      model.value = {
        ...(await get<{ term: string; timezone: string }>('/courses/defaults')),
        name: prefill,
        description,
      }
    visible.value = true
  })
}
function save() {
  return run(async () => {
    const old = editing.value
    let result: Course
    if (old) {
      if (
        old.visibility !== 'PRIVATE' &&
        !(await confirmAction(
          '课程“' + old.name + '”的协作教师或已开放班级将看到这些改动。',
          '保存课程信息',
        ))
      )
        return
      result = await put<Course>('/courses/' + old.id, { ...model.value, version: old.version })
    } else {
      try {
        result = await post<Course>('/courses', model.value)
      } catch (e) {
        if (normalizeError(e).code !== 'COURSE_DUPLICATE') throw e
        if (
          !(await confirmAction(
            '本学期已有同名课程。确定再创建一个独立的课程草稿？',
            '同名课程',
            '另建一门',
          ))
        )
          return
        result = await post<Course>('/courses?separate=true', model.value)
      }
    }
    visible.value = false
    emit('saved', result)
  })
}
defineExpose({ show, visible })
</script>
<template>
  <ElDialog
    v-model="visible"
    :title="editing ? '编辑课程' : '创建课程'"
    width="520px"
    :close-on-click-modal="false"
  >
    <form class="form" @submit.prevent="save">
      <label
        >课程名称<input
          v-model.trim="model.name"
          placeholder="例如，C 语言程序设计"
          required
          maxlength="120"
      /></label>
      <div class="grid two">
        <label
          >学期<input v-model.trim="model.term" maxlength="60" placeholder="可稍后填写"
        /></label>
        <label>时区<input v-model.trim="model.timezone" required maxlength="64" /></label>
      </div>
      <label
        >课程简介<textarea
          v-model="model.description"
          rows="4"
          maxlength="2000"
          placeholder="课程目标、学习内容与安排"
        ></textarea>
      </label>
      <p class="help-text" v-if="!editing">新课程仅自己可见，开放班级前不会通知学生。</p>
      <button class="btn primary" :disabled="busy">
        {{ editing ? '保存修改' : '创建私有草稿' }}
      </button>
    </form></ElDialog
  >
</template>
