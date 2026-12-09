<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { forceChangePasswordApi, logoutApi } from '@/api/login'
import { homePathOf } from '@/router'

const router = useRouter()
const user = ref({})
const form = ref({ newPassword: '', confirmPassword: '' })
const submitting = ref(false)

onMounted(() => {
  try {
    user.value = JSON.parse(localStorage.getItem('loginUser')) || {}
  } catch {
    user.value = {}
  }
  // 没登录直接回登录页
  if (!user.value.token) router.replace('/login')
})

const submit = async () => {
  const pwd = form.value.newPassword
  if (!pwd || pwd.length < 6) {
    ElMessage.warning('新密码长度不能少于 6 位')
    return
  }
  if (pwd !== form.value.confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  if (pwd === '123456') {
    ElMessage.warning('新密码不能与默认密码相同')
    return
  }
  submitting.value = true
  try {
    const res = await forceChangePasswordApi(pwd)
    if (res.code === 1) {
      const merged = { ...user.value, mustChangePassword: false }
      localStorage.setItem('loginUser', JSON.stringify(merged))
      ElMessage.success('密码修改成功')
      router.replace(homePathOf(merged.role))
    } else {
      ElMessage.error(res.msg || '修改失败')
    }
  } catch (e) {
    // 错误提示由 request 拦截器统一处理
  } finally {
    submitting.value = false
  }
}

const relogin = async () => {
  try {
    if (user.value.refreshToken) await logoutApi(user.value.refreshToken)
  } catch (e) {
    // 忽略
  }
  localStorage.removeItem('loginUser')
  router.replace('/login')
}
</script>

<template>
  <div class="force-page">
    <div class="card">
      <h2>请先修改初始密码</h2>
      <p class="hint">
        {{ user.name || '你的账号' }}（{{ user.username }}）的密码已被管理员重置为初始密码，修改后才能继续使用系统。
      </p>

      <el-form label-width="90px">
        <el-form-item label="新密码">
          <el-input
            v-model="form.newPassword"
            type="password"
            show-password
            placeholder="至少 6 位，不能是 123456"
          />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            show-password
            placeholder="请再次输入新密码"
            @keyup.enter="submit"
          />
        </el-form-item>
      </el-form>

      <el-button type="primary" class="submit" :loading="submitting" @click="submit">
        确认修改
      </el-button>
      <el-button link class="relogin" @click="relogin">退出登录</el-button>
    </div>
  </div>
</template>

<style scoped>
.force-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f5f6f8;
  font-family: 'PingFang SC', 'Microsoft YaHei', sans-serif;
}
.card {
  width: 460px;
  background: #fff;
  border-radius: 16px;
  padding: 36px 36px 28px;
  box-shadow: 0 12px 40px rgba(0, 0, 0, 0.08);
}
h2 {
  margin: 0 0 10px;
  font-size: 20px;
  color: #1a1a1a;
}
.hint {
  margin: 0 0 24px;
  font-size: 13px;
  line-height: 1.6;
  color: #8a8f99;
}
.submit {
  width: 100%;
  height: 44px;
  margin-top: 4px;
}
.relogin {
  margin-top: 10px;
  width: 100%;
  color: #8a8f99;
}
</style>
