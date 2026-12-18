import { createApp } from 'vue'
import { createPinia } from 'pinia'
import '@fontsource-variable/plus-jakarta-sans/index.css'
import 'element-plus/dist/index.css'
import './styles/base.css'
import './styles/work.css'
import App from './App.vue'
import { router } from './router'
createApp(App).use(createPinia()).use(router).mount('#app')
