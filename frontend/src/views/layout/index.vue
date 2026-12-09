<script setup>
import { ref, reactive, computed, watch, nextTick, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus';
import { useRouter, useRoute } from 'vue-router'
import { updatePasswordApi, logoutApi } from '@/api/login'
import { unreadCountApi, listMessagesApi, markAllReadApi } from '@/api/message'
import { getLoginUser } from '@/utils/auth'
import { fmtDateTime } from '@/utils/format'

const router = useRouter()
const route = useRoute()

const loginName = ref('')
const role = ref('')

// ===== 菜单分组 =====
// element-plus 2.4.4 的 el-menu 没有受控 opened 属性，且 unique-opened 与
// default-openeds 同用时「手动展开新分组不会收起旧分组」（库缺陷）。
// 因此完全自管状态：openedMenus 恒为「0 或 1 个分组」，变化即通过 key 重建菜单，
// default-openeds 重新生效 → 天然满足「同时只展开一个大模块」。
const MENU_TREE = {
  STUDENT: {
    '/my-study': ['/student/program', '/student/scores', '/student/attendance', '/student/schedule',
      '/student/leave', '/student/evaluation', '/student/warning']
  },
  TEACHER: {
    '/teach': ['/course', '/teacher-timetable', '/attendance', '/leave', '/warning',
      '/evaluation-analysis', '/study-report'],
    '/grade': ['/score', '/score/ledger']
  },
  ADMIN: {
    '/edu': ['/program', '/clazz', '/room', '/schedule-plan', '/teacher-timetable'],
    '/system': ['/emp', '/stu'],
    '/ai-config': ['/knowledge', '/ai-models', '/ai-stats', '/ai-logs'],
    '/report': ['/stats', '/evaluation-analysis', '/log']
  }
}

/** 当前路径属于哪个分组（取最长匹配，兼容 /score 与 /score/ledger 这类前缀关系） */
const groupOfPath = (path) => {
  const tree = MENU_TREE[role.value] || {}
  let group = ''
  let best = -1
  Object.entries(tree).forEach(([g, paths]) => {
    paths.forEach(p => {
      if ((path === p || path.startsWith(p + '/')) && p.length > best) {
        group = g
        best = p.length
      }
    })
  })
  return group
}

const currentGroup = computed(() => groupOfPath(route.path))
/** 已展开的分组集合：允许多个分组同时展开，互不收起 */
const openedMenus = ref([])
const menuRef = ref(null)

// 路由进入某分组页面时，若该分组未展开则编程式展开（带动画，不影响其他分组）
watch(currentGroup, (g) => {
  if (!g || openedMenus.value.includes(g)) return
  openedMenus.value.push(g)
  nextTick(() => menuRef.value?.open(g))
})

// 与菜单实际状态保持同步（default-openeds 仅首次挂载生效，后续以实例 open/close 为准）
const onMenuOpen = (idx) => {
  if (!openedMenus.value.includes(idx)) openedMenus.value.push(idx)
}
const onMenuClose = (idx) => {
  openedMenus.value = openedMenus.value.filter(i => i !== idx)
}

// 站内信
const unread = ref(0)
const messages = ref([])
const fmtTime = (t) => fmtDateTime(t)
const loadUnread = async () => {
  try {
    const r = await unreadCountApi()
    if (r.code === 1) unread.value = r.data || 0
  } catch (e) { /* 静默 */ }
}
const loadMessages = async () => {
  try {
    const r = await listMessagesApi()
    if (r.code === 1) messages.value = r.data || []
  } catch (e) { /* 静默 */ }
}
const markAllRead = async () => {
  await markAllReadApi()
  unread.value = 0
  loadMessages()
}

/**
 * 菜单点击的显式跳转。
 * Element Plus 的 router 模式在菜单索引重复或组件重挂载时会漏跳，
 * 这里统一兜底：索引即路由，重复 push 同一路由会被 Vue Router 判定为重复导航并忽略。
 */
const onMenuSelect = (index) => {
  if (!index || index === route.path) return
  router.push(index).catch(() => {})
}

onMounted(() => {
  const loginUser = getLoginUser()
  if (loginUser) {
    loginName.value = loginUser.name
    role.value = loginUser.role || ''
  }
  openedMenus.value = currentGroup.value ? [currentGroup.value] : []
  loadUnread()
})

const logout = () => {
  ElMessageBox.confirm('确认退出登录吗?', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    const loginUser = getLoginUser()
    try {
      // 撤销 refresh token，避免退出后仍能换新 access token
      if (loginUser && loginUser.refreshToken) {
        await logoutApi(loginUser.refreshToken)
      }
    } catch (e) {
      // 网络异常也要让本地退出成功
    }
    ElMessage.success('退出登录成功')
    localStorage.removeItem('loginUser')
    router.push('/login')
  })
}

// 修改密码
const pwdDialogVisible = ref(false)
const pwdFormRef = ref(null)
const pwdSubmitting = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const pwdRules = {
  oldPassword: [
    { required: true, message: '请输入旧密码', trigger: 'blur' }
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const openPwdDialog = () => {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdDialogVisible.value = true
}

const submitPassword = async () => {
  const valid = await pwdFormRef.value.validate().catch(() => false)
  if (!valid) return
  pwdSubmitting.value = true
  try {
    const res = await updatePasswordApi({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    if (res.code === 1) {
      ElMessage.success('密码修改成功，请重新登录')
      pwdDialogVisible.value = false
      localStorage.removeItem('loginUser')
      router.push('/login')
    } else {
      ElMessage.error(res.msg || '修改失败')
    }
  } catch (e) {
    ElMessage.error('网络异常，请稍后重试')
  } finally {
    pwdSubmitting.value = false
  }
}
</script>

<template>
  <div class="common-layout">
    <el-container>
      <!-- Header 区域 -->
      <el-header class="header">
        <div class="header-left">
          <div class="logo">
            <el-icon :size="22"><Monitor /></el-icon>
          </div>
          <span class="title">慧学<span>通</span> · 智能教学管理平台</span>
        </div>
        <div class="header-right">
          <el-popover placement="bottom-end" :width="360" trigger="click" @show="loadMessages">
            <template #reference>
              <a href="javascript:void(0)" class="header-link bell">
                <el-badge :value="unread" :hidden="unread === 0" :max="99">
                  <el-icon :size="18"><Bell /></el-icon>
                </el-badge>
              </a>
            </template>
            <div class="msg-panel">
              <div class="msg-head">
                <span>消息通知<span class="msg-count" v-if="unread > 0">{{ unread }} 条未读</span></span>
                <el-button link type="primary" size="small" @click="markAllRead">全部已读</el-button>
              </div>
              <div class="msg-list">
                <div v-for="m in messages" :key="m.id" class="msg-item" :class="{ unread: m.isRead === 0 }">
                  <div class="msg-title">{{ m.title }}</div>
                  <div class="msg-content">{{ m.content }}</div>
                  <div class="msg-time">{{ fmtTime(m.createTime) }}</div>
                </div>
                <el-empty v-if="!messages.length" description="暂无消息" :image-size="60" />
              </div>
            </div>
          </el-popover>
          <a href="javascript:void(0)" @click="openPwdDialog" class="header-link">
            <el-icon><EditPen /></el-icon> 修改密码
          </a>
          <span class="divider">|</span>
          <a href="javascript:void(0)" @click="logout" class="header-link">
            <el-icon><SwitchButton /></el-icon> 退出登录
            <span class="username">{{ loginName }}</span>
          </a>
        </div>
      </el-header>

      <el-container>
        <!-- 左侧菜单 -->
        <el-aside width="220px" class="aside">
          <!-- 抽屉式菜单：当前大模块默认展开，点标题可展开/收起（同时只开一个） -->
          <el-menu
            v-if="role"
            ref="menuRef"
            router
            :default-active="route.path"
            :default-openeds="openedMenus"
            class="side-menu"
            @select="onMenuSelect"
            @open="onMenuOpen"
            @close="onMenuClose"
          >
            <el-menu-item index="/index">
              <el-icon><HomeFilled /></el-icon>
              <span>首页</span>
            </el-menu-item>

            <el-menu-item index="/ai">
              <el-icon><ChatLineRound /></el-icon>
              <span>AI 智能助手</span>
            </el-menu-item>

            <!-- ===== 学生 ===== -->
            <el-sub-menu v-if="role === 'STUDENT'" index="/my-study">
              <template #title>
                <el-icon><UserFilled /></el-icon>
                <span>我的学业</span>
              </template>
              <el-menu-item index="/student/program">
                <el-icon><Document /></el-icon>
                <span>我的培养方案</span>
              </el-menu-item>
              <el-menu-item index="/student/scores">
                <el-icon><TrendCharts /></el-icon>
                <span>成绩查询</span>
              </el-menu-item>
              <el-menu-item index="/student/attendance">
                <el-icon><Calendar /></el-icon>
                <span>考勤查询</span>
              </el-menu-item>
              <el-menu-item index="/student/schedule">
                <el-icon><Timer /></el-icon>
                <span>我的课表</span>
              </el-menu-item>
              <el-menu-item index="/student/leave">
                <el-icon><EditPen /></el-icon>
                <span>请假申请</span>
              </el-menu-item>
              <el-menu-item index="/student/evaluation">
                <el-icon><Star /></el-icon>
                <span>教学评价</span>
              </el-menu-item>
              <el-menu-item index="/student/warning">
                <el-icon><Warning /></el-icon>
                <span>学业预警</span>
              </el-menu-item>
            </el-sub-menu>

            <!-- ===== 教师：教学管理 + 成绩管理 ===== -->
            <el-sub-menu v-if="role === 'TEACHER'" index="/teach">
              <template #title>
                <el-icon><Reading /></el-icon>
                <span>教学管理</span>
              </template>
              <el-menu-item index="/course">
                <el-icon><Collection /></el-icon>
                <span>课程管理</span>
              </el-menu-item>
              <el-menu-item index="/teacher-timetable">
                <el-icon><Timer /></el-icon>
                <span>我的课表</span>
              </el-menu-item>
              <el-menu-item index="/attendance">
                <el-icon><Calendar /></el-icon>
                <span>考勤管理</span>
              </el-menu-item>
              <el-menu-item index="/leave">
                <el-icon><EditPen /></el-icon>
                <span>请假审批</span>
              </el-menu-item>
              <el-menu-item index="/warning">
                <el-icon><Warning /></el-icon>
                <span>学业预警</span>
              </el-menu-item>
              <el-menu-item index="/evaluation-analysis">
                <el-icon><TrendCharts /></el-icon>
                <span>评教分析</span>
              </el-menu-item>
              <el-menu-item index="/study-report">
                <el-icon><Document /></el-icon>
                <span>学情报告</span>
              </el-menu-item>
            </el-sub-menu>

            <el-sub-menu v-if="role === 'TEACHER'" index="/grade">
              <template #title>
                <el-icon><TrendCharts /></el-icon>
                <span>成绩管理</span>
              </template>
              <el-menu-item index="/score">
                <el-icon><EditPen /></el-icon>
                <span>成绩录入</span>
              </el-menu-item>
              <el-menu-item index="/score/ledger">
                <el-icon><DataBoard /></el-icon>
                <span>成绩台账</span>
              </el-menu-item>
            </el-sub-menu>

            <!-- ===== 管理员：教务管理（培养方案 → 班级/教室 → 排课 → 课表，一条业务链） ===== -->
            <el-sub-menu v-if="role === 'ADMIN'" index="/edu">
              <template #title>
                <el-icon><Reading /></el-icon>
                <span>教务管理</span>
              </template>
              <el-menu-item index="/program">
                <el-icon><Notebook /></el-icon>
                <span>培养方案</span>
              </el-menu-item>
              <el-menu-item index="/clazz">
                <el-icon><HomeFilled /></el-icon>
                <span>班级管理</span>
              </el-menu-item>
              <el-menu-item index="/room">
                <el-icon><OfficeBuilding /></el-icon>
                <span>教室管理</span>
              </el-menu-item>
              <el-menu-item index="/schedule-plan">
                <el-icon><Timer /></el-icon>
                <span>一键排课</span>
              </el-menu-item>
              <el-menu-item index="/teacher-timetable">
                <el-icon><User /></el-icon>
                <span>教师课表</span>
              </el-menu-item>
            </el-sub-menu>

            <!-- ===== 管理员：系统管理（账号与基础数据） ===== -->
            <el-sub-menu v-if="role === 'ADMIN'" index="/system">
              <template #title>
                <el-icon><Tools /></el-icon>
                <span>系统管理</span>
              </template>
              <el-menu-item index="/emp">
                <el-icon><Avatar /></el-icon>
                <span>账号管理</span>
              </el-menu-item>
              <el-menu-item index="/stu">
                <el-icon><UserFilled /></el-icon>
                <span>师生班级信息</span>
              </el-menu-item>
            </el-sub-menu>

            <!-- ===== 管理员：AI 配置管理 ===== -->
            <el-sub-menu v-if="role === 'ADMIN'" index="/ai-config">
              <template #title>
                <el-icon><DataBoard /></el-icon>
                <span>AI 配置管理</span>
              </template>
              <el-menu-item index="/knowledge">
                <el-icon><Document /></el-icon>
                <span>文档管理</span>
              </el-menu-item>
              <el-menu-item index="/ai-models">
                <el-icon><Setting /></el-icon>
                <span>模型接入配置</span>
              </el-menu-item>
              <el-menu-item index="/ai-stats">
                <el-icon><Histogram /></el-icon>
                <span>用量统计</span>
              </el-menu-item>
              <el-menu-item index="/ai-logs">
                <el-icon><Tickets /></el-icon>
                <span>调用日志</span>
              </el-menu-item>
            </el-sub-menu>

            <!-- ===== 管理员：数据统计 ===== -->
            <el-sub-menu v-if="role === 'ADMIN'" index="/report">
              <template #title>
                <el-icon><Histogram /></el-icon>
                <span>数据统计</span>
              </template>
              <el-menu-item index="/stats">
                <el-icon><DataBoard /></el-icon>
                <span>数据看板</span>
              </el-menu-item>
              <el-menu-item index="/evaluation-analysis">
                <el-icon><TrendCharts /></el-icon>
                <span>评教分析</span>
              </el-menu-item>
              <el-menu-item index="/log">
                <el-icon><Document /></el-icon>
                <span>操作日志</span>
              </el-menu-item>
            </el-sub-menu>
          </el-menu>
        </el-aside>

        <!-- 主展示区域 -->
        <el-main class="main-content">
          <router-view v-slot="{ Component }">
            <keep-alive>
              <component :is="Component" />
            </keep-alive>
          </router-view>
        </el-main>
      </el-container>
    </el-container>

    <!-- 修改密码弹窗 -->
    <el-dialog v-model="pwdDialogVisible" title="修改密码" width="420px" :close-on-click-modal="false">
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="80px">
        <el-form-item label="旧密码" prop="oldPassword">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入旧密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="请输入新密码（至少6位）" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="submitPassword">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.common-layout {
  height: 100vh;
  overflow: hidden;
}

/* 顶部导航：灰色毛玻璃 */
.header {
  background: rgba(230, 230, 235, 0.6);
  backdrop-filter: blur(32px);
  -webkit-backdrop-filter: blur(32px);
  border-bottom: 1px solid rgba(0, 0, 0, 0.08);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 28px;
  height: 64px !important;
  z-index: 100;
  position: relative;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.logo {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: linear-gradient(135deg, #E60012 0%, #FF6D00 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
  box-shadow: 0 4px 12px rgba(230, 0, 18, 0.25);
}

.title {
  color: #1a1a1a;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 1px;
  font-family: 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

.title span {
  color: #E60012;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.header-link {
  color: #555;
  text-decoration: none;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  height: 32px;
  transition: color 0.2s;
}

.header-link:hover {
  color: #E60012;
}

.divider {
  color: #ddd;
}

/* 铃铛：el-badge 默认 inline-block 会导致图标下沉，改为 flex 对齐 */
.bell { padding: 0 4px; }
.bell :deep(.el-badge) {
  display: inline-flex;
  align-items: center;
  vertical-align: top;
  line-height: 1;
}

/* ===== 通知面板 ===== */
.msg-panel { display: flex; flex-direction: column; margin: -6px -4px -2px; }
.msg-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 4px 6px 10px; border-bottom: 1px solid #f0f0f0; font-weight: 600; color: #1a1a1a; font-size: 14px;
}
.msg-head .msg-count {
  font-size: 12px; font-weight: 400; color: var(--brand-red);
  background: #fdeaea; border-radius: 10px; padding: 1px 8px; margin-left: 6px;
}
.msg-list { max-height: 360px; overflow-y: auto; padding: 6px 0 2px; }
.msg-item {
  position: relative; padding: 10px 10px 10px 14px; border-radius: 10px;
  transition: background 0.2s ease;
}
.msg-item + .msg-item { margin-top: 2px; }
.msg-item:hover { background: #f7f8fa; }
.msg-item.unread { background: #fff7f0; }
.msg-item.unread:hover { background: #fdf0e6; }
.msg-item.unread::before {
  content: ''; position: absolute; left: 4px; top: 16px;
  width: 6px; height: 6px; border-radius: 50%; background: var(--brand-red);
}
.msg-title { font-size: 13.5px; color: #1a1a1a; font-weight: 600; line-height: 1.4; }
.msg-item:not(.unread) .msg-title { font-weight: 500; color: #444; }
.msg-content {
  font-size: 12px; color: #8a8f99; margin-top: 3px; line-height: 1.5;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.msg-time { font-size: 11px; color: #c0c4cc; margin-top: 4px; }

.username {
  background: var(--bg-page-alt);
  padding: 4px 12px;
  border-radius: 20px;
  font-size: 13px;
  color: var(--brand-red);
  font-weight: 500;
  margin-left: 4px;
}

/* 左侧菜单 */
.aside {
  background: #ffffff;
  border-right: 1px solid #f0f0f0;
  overflow-y: auto;
  height: calc(100vh - 64px);
}

.aside::-webkit-scrollbar {
  width: 6px;
}

.aside::-webkit-scrollbar-thumb {
  background: #d0d0d0;
  border-radius: 3px;
}

.aside::-webkit-scrollbar-thumb:hover {
  background: #aaa;
}

.el-menu {
  border-right: none;
  padding: 8px 0;
}

/* ===== 分组标题可点击展开/收起，箭头保留作为提示 ===== */
.side-menu :deep(.el-sub-menu__title) {
  cursor: pointer;
}

/* ===== 统一缩进：图标放进固定宽度盒子，图标中心与文字起点严格对齐 ===== */
.side-menu :deep(.el-menu-item .el-icon),
.side-menu :deep(.el-sub-menu__title .el-icon) {
  width: 20px;
  min-width: 20px;
  flex: 0 0 20px;
  margin-right: 8px;
  justify-content: center;
}

/* 一级菜单（首页 / AI 智能助手） */
.side-menu > .el-menu-item {
  padding-left: 16px !important;
}

/* 分组标题与二级菜单同一缩进基线 */
.side-menu :deep(.el-sub-menu__title) {
  padding-left: 16px !important;
}

/* 二级菜单：所有模块下的子项缩进完全一致 */
.side-menu :deep(.el-sub-menu .el-menu-item) {
  padding-left: 42px !important;
}

/* 分组之间留出呼吸感 */
.side-menu :deep(.el-sub-menu) {
  margin-top: 10px;
}

.el-menu-item {
  height: 46px;
  line-height: 46px;
  margin: 2px 8px;
  border-radius: 8px;
  transition: all 0.2s ease;
  color: #333;
}

.el-menu-item:hover {
  background: #f3f4f6;
  color: #374151;
}

.el-menu-item.is-active {
  background: linear-gradient(135deg, #4b5563 0%, #6b7280 100%);
  color: white;
  font-weight: 500;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.el-menu-item.is-active .el-icon {
  color: white;
}

:deep(.el-sub-menu__title) {
  height: 46px;
  line-height: 46px;
  margin: 2px 8px;
  border-radius: 8px;
  color: #333;
  font-weight: 600;
}

:deep(.el-sub-menu__title:hover) {
  background: #f3f4f6;
  color: #374151;
}

/* 主内容区：子页面自行控制滚动 */
.main-content {
  background: #f8f9fa;
  padding: 0;
  overflow: hidden;
  height: calc(100vh - 64px);
}
</style>
