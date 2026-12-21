<template>
  <div class="personal-center">
    <div class="center-layout">
      <nav class="center-nav" aria-label="个人中心功能">
        <router-link v-for="item in items" :key="item.to" :to="item.to"
          :class="{ selected: isSelected(item) }"
          :aria-current="isSelected(item) ? 'page' : undefined">
          <span class="center-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path :d="item.icon" /></svg>
          </span>
          <span class="center-label"><strong>{{ item.label }}</strong><small>{{ item.description }}</small></span>
        </router-link>
      </nav>
      <section class="center-content" aria-label="个人中心内容">
        <router-view v-slot="{ Component }">
          <keep-alive include="ProfileView"><component :is="Component" :key="route.name === 'BookingDetail' ? route.fullPath : undefined" /></keep-alive>
        </router-view>
      </section>
    </div>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
const route = useRoute()
const items = [
  { to: '/profile', label: '个人资料', description: '维护基本信息', icon: 'M20 21v-2a7 7 0 0 0-14 0v2M13 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8' },
  { to: '/bookings', label: '我的预约', description: '预约记录与入场凭证', icon: 'M8 3v4M16 3v4M4 10h16M6 5h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2M9 15l2 2 4-4' },
  { to: '/favourites', label: '我的收藏', description: '常用场地与公告', icon: 'm12 3 2.8 5.7 6.2.9-4.5 4.4 1.1 6.2-5.6-3-5.6 3 1.1-6.2L3 9.6l6.2-.9L12 3Z' },
  { to: '/history', label: '浏览足迹', description: '最近浏览的内容', icon: 'M3 5v5h5M3.5 10a9 9 0 1 1 .5 6M12 7v5l3 2' },
  { to: '/password', label: '账户安全', description: '修改登录密码', icon: 'm12 3 8 3v6c0 5-8 9-8 9s-8-4-8-9V6l8-3ZM9 12l2 2 4-4' }
]
const isSelected = item => route.path === item.to || (item.to === '/bookings' && route.path === '/booking')
</script>

<style scoped>
.center-layout { display: grid; grid-template-columns: 220px minmax(0, 1fr); gap: 24px; align-items: start; }
.center-nav,
.center-content { border: 1px solid var(--line, #d5e2db); border-radius: 16px; background: #fff; box-shadow: 0 6px 20px rgba(23,60,52,.03); }
.center-nav { order: 0; display: flex; flex-direction: column; flex-wrap: nowrap; gap: 8px; position: sticky; top: 96px; padding: 12px; }
.center-nav a { display: flex; align-items: center; gap: 12px; min-height: 76px; padding: 12px 10px; border-radius: 10px; color: var(--muted, #536962); text-decoration: none; line-height: 1.5; }
.center-nav a:hover { background: #f0f7f3; }
.center-nav a.selected { background: #e8f2ec; color: #16775f; box-shadow: inset 3px 0 #16775f; }
.center-icon { display: grid; place-items: center; flex: 0 0 32px; width: 32px; height: 36px; }
.center-icon svg { width: 22px; height: 22px; }
.center-label { display: flex; flex-direction: column; gap: 4px; min-width: 0; }
.center-label strong { font-size: 15px; font-weight: 650; }
.center-label small { font-size: 12px; font-weight: 400; color: var(--muted); }
.center-nav a:focus-visible { outline: 3px solid #b77916; outline-offset: 2px; }
.center-content { min-width: 0; min-height: 450px; padding: 28px; overflow-wrap: anywhere; }
.center-content :deep(.panel) { padding: 0; margin: 20px 0; border: 0; border-radius: 0; background: transparent; box-shadow: none; overflow: visible; }
.center-content :deep(.panel.form) { width: 100%; max-width: none; margin: 0; }
.center-content :deep(.form.narrow form) { max-width: 520px; }
.center-content :deep(.eyebrow) { display: none; }
.center-content :deep(h1) { margin: 12px 0 20px; font-size: 26px; line-height: 1.35; }
.center-content :deep(.field) { gap: 6px; margin-bottom: 20px; }
.center-content :deep(.profile-fields .field) { margin: 0; }
.center-content :deep(input:not([type=checkbox])),
.center-content :deep(select) { min-height: 48px; border-radius: 8px; }
.center-content :deep(.record) { align-items: center; padding: 20px 0; }
.center-content :deep(.record > div) { min-width: 0; }
.center-content :deep(.pagination) { max-width: 100%; justify-content: flex-start; margin-bottom: 0; }
.center-content :deep(.reservation-inbox) { padding: 20px; border: 1px solid var(--line); border-radius: 12px; background: #f7faf8; }
@media (max-width: 900px) {
  .center-layout { grid-template-columns: 1fr; gap: 20px; }
  .center-nav { position: static; display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 8px; }
  .center-nav a { flex-direction: column; min-width: 0; min-height: 72px; gap: 4px; padding: 8px 4px; text-align: center; }
  .center-nav a.selected { box-shadow: inset 0 -3px #16775f; }
  .center-label small { display: none; }
  .center-content { min-height: 360px; }
}
@media (max-width: 520px) {
  .center-nav { gap: 2px; padding: 6px; border-radius: 14px; }
  .center-nav a { min-height: 66px; padding: 6px 2px; }
  .center-icon { height: 26px; }
  .center-label strong { font-size: 12px; white-space: nowrap; }
  .center-content { padding: 20px; border-radius: 14px; }
  .center-content :deep(h1) { margin-top: 4px; font-size: 24px; }
  .center-content :deep(.reservation-inbox) { padding: 16px; }
}
@media print { .center-nav { display: none; } .center-layout { display: block; } .center-content { min-height: 0; padding: 0; border: 0; box-shadow: none; } }
</style>
