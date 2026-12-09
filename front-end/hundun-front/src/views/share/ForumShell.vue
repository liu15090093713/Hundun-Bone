<script setup>
import { useRouter } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import './forum.css'

/**
 * 论坛页面的外壳：内容区整块铺浅色底，盖住骨架的背景图；
 * 电脑端左侧为主栏、右侧为侧栏，窄屏自动变成单栏。
 */
defineProps({
  // 页面标题；不传则不显示标题行（首页由输入区开头）
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  // 传入则在左上角显示返回按钮
  backTo: { type: String, default: '' },
  backLabel: { type: String, default: '返回分享广场' }
})

const router = useRouter()
</script>

<template>
  <div class="forum">
    <div class="forum__page">
      <div v-if="backTo" class="forum__back">
        <button class="forum-btn forum-btn--ghost" type="button" @click="router.push(backTo)">
          <el-icon><ArrowLeft /></el-icon>{{ backLabel }}
        </button>
      </div>

      <header v-if="title" class="forum__head">
        <h1>{{ title }}</h1>
        <p v-if="subtitle">{{ subtitle }}</p>
      </header>

      <div class="forum__main">
        <slot></slot>
      </div>

      <aside v-if="$slots.aside" class="forum__aside">
        <slot name="aside"></slot>
      </aside>
    </div>
  </div>
</template>
