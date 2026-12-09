<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getDeletedSharesAPI, restoreShareAPI } from '@/api/share.js'

/**
 * 管理员的分享管理：查看被删除的分享，可恢复
 */
const list = ref([])
const total = ref(0)
const page = ref(1)
const hasMore = ref(false)
const loading = ref(false)
const restoringId = ref(null)

const isEmpty = computed(() => !loading.value && list.value.length === 0)

const load = async () => {
  if (loading.value) return
  loading.value = true
  try {
    const res = await getDeletedSharesAPI(page.value, 20)
    const data = res.data || {}
    list.value = page.value === 1 ? (data.list || []) : list.value.concat(data.list || [])
    total.value = data.total || 0
    hasMore.value = !!data.hasMore
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

const loadMore = () => {
  page.value += 1
  load()
}

const excerpt = (row) => row.title || row.url || (row.content || '').slice(0, 30) || '（无内容）'
const typeText = (row) => (row.type === 1 ? '链接' : '文字')

// 管理员看删除记录需要确切时间，"3 天前"不够明确
const formatDateTime = (input) => {
  const time = new Date(String(input || '').replace(' ', 'T'))
  if (Number.isNaN(time.getTime())) return ''
  const pad = (n) => String(n).padStart(2, '0')
  return `${time.getFullYear()}-${pad(time.getMonth() + 1)}-${pad(time.getDate())} ${pad(time.getHours())}:${pad(time.getMinutes())}`
}

const restore = async (row) => {
  try {
    await ElMessageBox.confirm(
      `恢复后这条分享会重新出现在时间流里。内容：${excerpt(row)}`,
      '恢复分享',
      { type: 'warning', confirmButtonText: '恢复', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  restoringId.value = row.id
  try {
    await restoreShareAPI(row.id)
    ElMessage.success('已恢复')
    list.value = list.value.filter((item) => item.id !== row.id)
    total.value = Math.max(0, total.value - 1)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    restoringId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="share-manage">
    <p class="desc">
      这里列出被作者或管理员删除的分享。删除只是标记，数据仍然保留，可以恢复。
    </p>

    <el-table
      v-loading="loading"
      :data="list"
      :header-cell-style="{ background: '#FFEFD5', color: '#606266', fontWeight: '600' }"
      :cell-style="{ padding: '12px 0' }"
      border
    >
      <el-table-column label="内容" min-width="260" show-overflow-tooltip>
        <template #default="{ row }">{{ excerpt(row) }}</template>
      </el-table-column>
      <el-table-column label="类型" width="80" align="center">
        <template #default="{ row }">{{ typeText(row) }}</template>
      </el-table-column>
      <el-table-column label="作者" min-width="120">
        <template #default="{ row }">{{ row.author?.nickname || row.author?.username || '未知' }}</template>
      </el-table-column>
      <el-table-column label="删除时间" min-width="160">
        <template #default="{ row }">{{ formatDateTime(row.deletedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="120" align="center">
        <template #default="{ row }">
          <el-button
            type="primary"
            size="small"
            plain
            :loading="restoringId === row.id"
            @click="restore(row)"
          >恢复</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <p class="empty">没有被删除的分享</p>
      </template>
    </el-table>

    <div v-if="hasMore" class="more">
      <el-button :loading="loading" @click="loadMore">加载更多</el-button>
    </div>
    <p v-else-if="total > 0" class="end">共 {{ total }} 条</p>
  </div>
</template>

<style scoped lang="less">
.share-manage {
  padding: 20px;
  .desc {
    margin-bottom: 14px;
    font-size: 14px;
    color: #777;
  }
  .empty {
    padding: 20px;
    color: #999;
  }
  .more,
  .end {
    margin-top: 14px;
    text-align: center;
    font-size: 13px;
    color: #999;
  }
  :deep(.el-button--primary) {
    background-color: #C3272B;
    border-color: #C3272B;
    &.is-plain {
      background: #fff;
      color: #C3272B;
    }
    &:hover {
      background-color: #D64A4F;
      border-color: #D64A4F;
      color: #fff;
    }
  }
}
</style>
