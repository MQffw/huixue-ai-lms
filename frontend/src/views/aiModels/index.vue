<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteModelApi, listModelsApi, saveModelApi } from '@/api/aiModel'

const loading = ref(false)
const saving = ref(false)
const rows = ref([])
const dialogVisible = ref(false)
const isEdit = ref(false)

const form = reactive({
  type: '',
  name: '',
  baseUrl: '',
  apiKey: '',
  model: '',
  temperature: 0.3,
  maxTokens: 1024,
  enabled: true
})

const load = async () => {
  loading.value = true
  try {
    const res = await listModelsApi()
    rows.value = res.code === 1 ? res.data || [] : []
  } finally {
    loading.value = false
  }
}

const openCreate = () => {
  isEdit.value = false
  Object.assign(form, {
    type: '', name: '', baseUrl: '', apiKey: '', model: '',
    temperature: 0.3, maxTokens: 1024, enabled: true
  })
  dialogVisible.value = true
}

const openEdit = (row) => {
  isEdit.value = true
  Object.assign(form, {
    type: row.type, name: row.name, baseUrl: row.baseUrl,
    apiKey: '', // 密钥不回显，留空表示不修改
    model: row.model,
    temperature: row.temperature ?? 0.3,
    maxTokens: row.maxTokens ?? 1024,
    enabled: row.enabled !== false
  })
  dialogVisible.value = true
}

const submit = async () => {
  if (!form.type || !form.name || !form.baseUrl || !form.model) {
    ElMessage.warning('type / 名称 / baseUrl / 模型名 均为必填')
    return
  }
  saving.value = true
  try {
    const payload = { ...form }
    if (isEdit.value && !payload.apiKey) delete payload.apiKey
    const res = await saveModelApi(payload)
    if (res.code === 1) {
      ElMessage.success('已保存')
      dialogVisible.value = false
      load()
    } else {
      ElMessage.error(res.msg || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

const remove = (row) => {
  ElMessageBox.confirm(`确定删除模型「${row.name}」吗？删除后该模型不可用。`, '删除模型', {
    type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
  }).then(async () => {
    const res = await deleteModelApi(row.type)
    if (res.code === 1) {
      ElMessage.success('已删除')
      load()
    } else {
      ElMessage.error(res.msg || '删除失败')
    }
  }).catch(() => {})
}

onMounted(load)
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>模型接入配置</h2>
      </div>
      <div class="head-actions"><el-button type="primary" @click="openCreate">+ 新增模型</el-button></div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column prop="type" label="标识" width="140" />
      <el-table-column prop="name" label="名称" width="160" />
      <el-table-column prop="baseUrl" label="接口地址" min-width="240" />
      <el-table-column prop="model" label="模型" width="180" />
      <el-table-column label="温度 / 上限" width="140" align="center">
        <template #default="scope">{{ scope.row.temperature }} / {{ scope.row.maxTokens }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="scope">
          <el-tag size="small" :type="scope.row.enabled === false ? 'info' : 'success'">
            {{ scope.row.enabled === false ? '停用' : '启用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" align="center">
        <template #default="scope">
          <el-button size="small" class="btn-edit" @click="openEdit(scope.row)">编辑</el-button>
          <el-button size="small" type="danger" @click="remove(scope.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    
    </div><el-dialog v-model="dialogVisible" :title="isEdit ? '编辑模型' : '新增模型'" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="标识" required>
          <el-input v-model="form.type" :disabled="isEdit" placeholder="如 deepseek / qwen，唯一" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="form.name" placeholder="展示名称" />
        </el-form-item>
        <el-form-item label="接口地址" required>
          <el-input v-model="form.baseUrl" placeholder="OpenAI 兼容地址，不含 /v1" />
        </el-form-item>
        <el-form-item label="API Key">
          <el-input v-model="form.apiKey" type="password" show-password
                    :placeholder="isEdit ? '留空表示不修改' : '可填 ${ENV_NAME} 引用环境变量'" />
        </el-form-item>
        <el-form-item label="模型名" required>
          <el-input v-model="form.model" placeholder="如 deepseek-chat" />
        </el-form-item>
        <el-form-item label="温度">
          <el-input-number v-model="form.temperature" :min="0" :max="2" :step="0.1" />
        </el-form-item>
        <el-form-item label="最大 token">
          <el-input-number v-model="form.maxTokens" :min="128" :max="32000" :step="128" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>



</style>
