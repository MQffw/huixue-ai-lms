<script setup>
import { useRouter } from 'vue-router'
const router = useRouter()
</script>

<template>
  <div class="forbidden">
    <div class="code">403</div>
    <p class="msg">你没有访问该页面的权限</p>
    <el-button type="primary" @click="router.push('/index')">返回首页</el-button>
  </div>
</template>

<style scoped>
.forbidden {
  height: calc(100vh - 64px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  background: #f8f9fa;
}
.code {
  font-size: 96px;
  font-weight: 800;
  color: #e6e6eb;
  line-height: 1;
}
.msg {
  font-size: 16px;
  color: #6b7280;
  margin: 0 0 8px;
}
</style>
