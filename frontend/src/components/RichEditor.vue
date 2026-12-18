<script setup lang="ts">
import { watch } from 'vue'
import { useEditor, EditorContent } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import {
  PhTextB,
  PhTextItalic,
  PhCodeBlock,
  PhListBullets,
  PhArrowCounterClockwise,
  PhTextT,
} from '@phosphor-icons/vue'
const html = defineModel<string>({ required: true })
const props = defineProps<{ label: string }>()
const editor = useEditor({
  content: html.value,
  extensions: [StarterKit.configure({ link: false })],
  editorProps: {
    attributes: { 'aria-label': props.label, role: 'textbox', 'aria-multiline': 'true' },
  },
  onUpdate: ({ editor }) => {
    html.value = editor.isEmpty ? '' : editor.getHTML()
  },
})
watch(html, (v) => {
  if (editor.value && v !== editor.value.getHTML() && !(v === '' && editor.value.isEmpty))
    editor.value.commands.setContent(v, { emitUpdate: false })
})
</script>
<template>
  <div class="rich-editor">
    <div class="toolbar" v-if="editor">
      <button
        type="button"
        class="icon"
        title="粗体"
        :class="{ on: editor.isActive('bold') }"
        @click="editor.chain().focus().toggleBold().run()"
      >
        <PhTextB />
      </button>
      <button
        type="button"
        class="icon"
        title="斜体"
        :class="{ on: editor.isActive('italic') }"
        @click="editor.chain().focus().toggleItalic().run()"
      >
        <PhTextItalic />
      </button>
      <button
        type="button"
        class="icon"
        title="代码块"
        :class="{ on: editor.isActive('codeBlock') }"
        @click="editor.chain().focus().toggleCodeBlock().run()"
      >
        <PhCodeBlock />
      </button>
      <button
        type="button"
        class="icon"
        title="列表"
        @click="editor.chain().focus().toggleBulletList().run()"
      >
        <PhListBullets />
      </button>
      <button
        type="button"
        class="icon"
        title="清除格式"
        @click="editor.chain().focus().clearNodes().unsetAllMarks().run()"
      >
        <PhTextT />
      </button>
      <button type="button" class="icon" title="撤销" @click="editor.chain().focus().undo().run()">
        <PhArrowCounterClockwise />
      </button>
    </div>
    <EditorContent :editor="editor" />
  </div>
</template>
<style>
.rich-editor {
  border: 1px solid #c8d6e1;
  border-radius: 9px;
  overflow: hidden;
  background: white;
}
.rich-editor:focus-within {
  box-shadow: 0 0 0 2px var(--accent);
}
.rich-editor .toolbar {
  background: #f4f7fa;
  padding: 4px;
  border-bottom: 1px solid var(--line);
}
.rich-editor .icon {
  height: 34px;
  width: 36px;
  font-size: 18px;
}
.rich-editor .on {
  color: var(--accent);
  background: #dbefe9;
}
.tiptap {
  padding: 12px;
  outline: none !important;
  min-height: 100px;
  font-weight: 400;
  max-height: 350px;
  overflow: auto;
}
</style>
