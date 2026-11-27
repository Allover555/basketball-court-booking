<template>
  <HoopsOpsFrame section="公告" title="公告管理" description="发布场馆消息，将需要球员先看到的公告置顶。">
    <template #actions><button type="button" class="ops-btn is-primary" :disabled="working" @click="openEditor()"><el-icon><Plus /></el-icon>新建公告</button></template>
    <p v-if="actionError" class="ops-alert" role="alert">{{ actionError }}</p>
    <HoopsOpsFeed ref="feed" title="已发布公告" :load="adminApi.notices" empty="尚未发布公告" hint="新建一条公告，让球员了解场馆安排。">
      <template #default="{ rows }">
        <article v-for="notice in rows" :key="notice.id" class="notice-row" :class="{ pinned: notice.pinned === 1 }">
          <div class="notice-meta"><span v-if="notice.pinned === 1" class="ops-badge is-orange">置顶</span><time v-if="notice.createdAt" :datetime="notice.createdAt">{{ dayjs(notice.createdAt).format('YYYY-MM-DD HH:mm') }}</time></div>
          <h4>{{ notice.title }}</h4><p class="ops-preserve">{{ notice.content }}</p>
          <div class="ops-actions">
            <button type="button" class="ops-btn is-sm" :disabled="working" @click="openEditor(notice)"><el-icon><EditPen /></el-icon>编辑</button>
            <button type="button" class="ops-btn is-sm" :disabled="working" @click="togglePin(notice)">{{ notice.pinned === 1 ? '取消置顶' : '置顶公告' }}</button>
            <button type="button" class="ops-btn is-sm is-danger" :disabled="working" @click="removeNotice(notice)">删除</button>
          </div>
        </article>
      </template>
    </HoopsOpsFeed>
    <el-dialog v-model="editor" :title="editingId == null ? '新建公告' : '编辑公告'" class="ops-overlay" append-to-body width="min(590px, calc(100vw - 24px))" destroy-on-close
      :show-close="!working" :close-on-click-modal="false" :close-on-press-escape="!working">
      <form class="ops-form" @submit.prevent="save">
        <fieldset class="ops-form-grid" :disabled="working">
          <label class="wide">公告标题<input v-model="form.title" maxlength="100" required placeholder="例如：周末主馆开放时间调整" /></label>
          <label class="wide">公告内容<textarea v-model="form.content" rows="7" maxlength="2000" required placeholder="写明时间、影响场地和安排。" /><small>{{ form.content.length }} / 2000</small></label>
          <label class="wide ops-check"><input v-model="form.pinned" type="checkbox" />置顶展示</label>
        </fieldset>
        <p v-if="formError" class="ops-alert" role="alert">{{ formError }}</p>
        <div class="ops-form-actions"><button type="button" class="ops-btn" :disabled="working" @click="editor = false">放弃编辑</button><button type="submit" class="ops-btn is-primary" :disabled="working">{{ working ? '正在保存…' : editingId == null ? '发布公告' : '保存公告' }}</button></div>
      </form>
    </el-dialog>
  </HoopsOpsFrame>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { dayjs } from '@/utils/format'
import HoopsOpsFrame from './HoopsOpsFrame.vue'
import HoopsOpsFeed from './HoopsOpsFeed.vue'

const feed = ref(null)
const editor = ref(false)
const editingId = ref(null)
const working = ref(false)
const actionError = ref('')
const formError = ref('')
const form = reactive({ title: '', content: '', pinned: false })
function openEditor(notice) {
  if (working.value) return
  editingId.value = notice?.id ?? null
  Object.assign(form, { title: notice?.title ?? '', content: notice?.content ?? '', pinned: notice?.pinned === 1 })
  formError.value = ''; actionError.value = ''; editor.value = true
}
async function save() {
  if (working.value) return
  const payload = { title: form.title.trim(), content: form.content.trim(), pinned: form.pinned ? 1 : 0 }
  formError.value = ''
  if (!payload.title || !payload.content) { formError.value = '标题和正文不能为空。'; return }
  working.value = true
  try {
    if (editingId.value == null) await adminApi.addNotice(payload)
    else await adminApi.updateNotice(editingId.value, payload)
    editor.value = false
    ElMessage.success('公告已发布')
    await feed.value?.reload()
  } catch (e) { formError.value = e?.message || '保存失败，请重试。' }
  finally { working.value = false }
}
async function togglePin(notice) {
  if (working.value) return
  working.value = true; actionError.value = ''
  const pinned = notice.pinned === 1 ? 0 : 1
  try {
    // The notice endpoint is a full update; pinning must preserve the title and body.
    await adminApi.updateNotice(notice.id, { title: notice.title, content: notice.content, pinned })
    ElMessage.success(pinned ? '公告已置顶' : '已取消置顶')
    await feed.value?.reload()
  } catch (e) { actionError.value = e?.message || '置顶状态未更新，请重试。' }
  finally { working.value = false }
}
async function removeNotice(notice) {
  if (working.value) return
  working.value = true; actionError.value = ''
  try {
    await ElMessageBox.confirm(`删除《${notice.title}》后，球员将无法查看，且不能恢复。`, '删除公告？', {
      type: 'warning', confirmButtonText: '确认删除公告', cancelButtonText: '保留公告', closeOnClickModal: false
    })
    await adminApi.deleteNotice(notice.id)
    ElMessage.success('公告已删除')
    await feed.value?.reload()
  } catch (e) { if (e !== 'cancel' && e !== 'close') actionError.value = e?.message || '删除失败，请重试。' }
  finally { working.value = false }
}
</script>

<style scoped>
.notice-row { padding: 18px 22px; border-bottom: var(--line); overflow-wrap: anywhere; }
.notice-row:last-child { border-bottom: 0; }
.notice-row.pinned { box-shadow: inset 3px 0 var(--amber); background: linear-gradient(90deg, rgba(255,176,32,.06), transparent 65%); }
.notice-meta { display: flex; align-items: center; gap: 9px; color: var(--chalk-300); font-size: 12px; }
.notice-row h4 { margin: 8px 0; font-size: 18px; }
.notice-row p { margin-bottom: 15px; color: var(--chalk-100); }
</style>
