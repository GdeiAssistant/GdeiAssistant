import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { clearLegacyAdminAccent } from './utils/theme'
import './style.css'

clearLegacyAdminAccent()
createApp(App).use(router).mount('#app')
