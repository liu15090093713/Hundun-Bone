<script setup>
import { computed, nextTick, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import { searchSharesAPI } from '@/api/share.js'
import ForumShell from '@/views/share/ForumShell.vue'
import ShareList from '@/views/share/ShareList.vue'

/**
 * 搜索页：按关键词找分享，或者按作者的用户名找他发的分享。
 * 关键词写在网址的 q 参数里（/user/search?q=项目），这样搜索结果可以刷新、可以转发；
 * 页面按网址重新创建，所以换关键词时列表会重新加载。
 */
const KEYWORD_MAX = 50

const route = useRoute()
const router = useRouter()

const inputRef = ref(null)
const draft = ref(String(route.query.q || ''))
// 当前正在搜索的关键词；为空表示还没有搜索
const keyword = ref(String(route.query.q || '').trim())

const subtitle = computed(() => (keyword.value ? `关键词：${keyword.value}` : ''))

// ShareList 要求 fetcher(page, size) 返回 { data: { list, total, hasMore } }
const fetchResults = (page, size) => searchSharesAPI(keyword.value, page, size)

const submit = () => {
  const text = draft.value.trim()
  if (!text) {
    keyword.value = ''
    draft.value = ''
    inputRef.value?.focus()
    return
  }
  if (text === keyword.value) return
  router.push({ path: '/user/search', query: { q: text } })
}

// 从别的页面进入搜索页时，输入框获得焦点，可以直接打字
const focusInput = () => nextTick(() => inputRef.value?.focus())
focusInput()
</script>

<template>
  <ForumShell title="搜索" :subtitle="subtitle" back-to="/user/feed">
    <form class="forum-search" role="search" @submit.prevent="submit">
      <label class="forum-visually-hidden" for="forum-search-input">搜索分享或作者</label>
      <div class="forum-search__box">
        <el-icon aria-hidden="true"><Search /></el-icon>
        <input
          id="forum-search-input"
          ref="inputRef"
          v-model="draft"
          type="search"
          :maxlength="KEYWORD_MAX"
          placeholder="搜索分享的标题、内容、链接，或作者的用户名"
          autocomplete="off"
        >
      </div>
      <button class="forum-btn forum-btn--primary" type="submit">搜索</button>
    </form>
    <p class="forum-search__hint">多个关键词用空格隔开，会找出同时包含它们的分享。</p>

    <ShareList v-if="keyword" :fetcher="fetchResults">
      <template #empty>
        <p class="forum-empty__title">没有找到相关的分享</p>
        <p class="forum-empty__text">换个说法试试，或者少用一个关键词。</p>
      </template>
    </ShareList>
    <div v-else class="forum-empty">
      <p class="forum-empty__title">想找什么？</p>
      <p class="forum-empty__text">输入分享里出现过的词语、网址的一部分，或者某个人的用户名。</p>
    </div>
  </ForumShell>
</template>
