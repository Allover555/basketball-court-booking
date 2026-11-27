<template>
  <HoopsOpsFrame section="用户" title="用户与信用" description="查询账号、查看信用记录，处理账号启用、禁用及信用分调整。">
    <HoopsOpsFeed ref="feed" title="用户列表" unit="人" paged :load="adminApi.users" :params="applied" empty="没有找到用户" hint="试试其他用户名、昵称或手机号，或重置筛选。">
      <template #filters>
        <form class="ops-toolbar" aria-label="筛选用户" @submit.prevent="apply">
          <label class="ops-field grow-field"><span>关键词</span><input v-model.trim="draft.keyword" type="search" placeholder="用户名、昵称或手机号" /></label>
          <label class="ops-field"><span>角色</span><select aria-label="角色" v-model="draft.role"><option value="">全部角色</option><option value="USER">普通用户</option><option value="ADMIN">管理员</option></select></label>
          <div class="ops-actions"><button class="ops-btn is-primary" type="submit"><el-icon><Search /></el-icon>查询</button><button type="button" class="ops-btn is-quiet" @click="reset">重置</button></div>
        </form>
      </template>
      <template #default="{ rows }"><div class="ops-table-wrap"><table class="ops-table">
        <thead><tr><th>用户</th><th>角色</th><th>信用分</th><th>账号状态</th><th>余额</th><th><span class="sr-only">操作</span></th></tr></thead>
        <tbody><tr v-for="user in rows" :key="user.id">
          <td data-label="用户"><div class="ops-person"><UserAvatar :name="user.nickname || user.username" :color="user.avatarColor" :size="34" /><div class="ops-cell-stack"><strong>{{ user.nickname || user.username }}</strong><small>{{ user.username }}</small></div></div></td>
          <td data-label="角色">{{ user.role === 'ADMIN' ? '管理员' : '普通用户' }}</td>
          <td data-label="信用分"><div class="ops-cell-stack"><strong :style="{ color: creditColor(user.creditScore) }">{{ user.creditScore }} 分</strong><small>{{ creditLevel(user.creditScore) }}</small></div></td>
          <td data-label="账号状态"><span class="ops-badge" :class="user.status === 1 ? 'is-green' : 'is-red'">{{ user.status === 1 ? '正常' : '已禁用' }}</span></td>
          <td data-label="余额">¥{{ money(user.balance) }}</td>
          <td class="ops-td-action"><button type="button" class="ops-btn is-sm" @click="detailId = user.id">查看 / 调整</button></td>
        </tr></tbody>
      </table></div></template>
    </HoopsOpsFeed>
    <HoopsOpsUserSheet v-model="detailId" @changed="feed?.reload()" />
  </HoopsOpsFrame>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { adminApi } from '@/api'
import UserAvatar from '@/components/UserAvatar.vue'
import { creditColor, creditLevel, money } from '@/utils/format'
import HoopsOpsFrame from './HoopsOpsFrame.vue'
import HoopsOpsFeed from './HoopsOpsFeed.vue'
import HoopsOpsUserSheet from './HoopsOpsUserSheet.vue'

const feed = ref(null)
const detailId = ref(null)
const draft = reactive({ keyword: '', role: '' })
const applied = ref({})
function apply() { applied.value = Object.fromEntries(Object.entries(draft).filter(([, value]) => value)) }
function reset() { Object.assign(draft, { keyword: '', role: '' }); apply() }
</script>
