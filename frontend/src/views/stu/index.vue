<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, ref } from 'vue'
import { queryPageApi , addApi, queryInfoApi, updateApi, deleteApi} from '@/api/stu'
import { queryAllApi as queryAllClazzApi } from '@/api/clazz'
import { resetPasswordApi } from '@/api/login'
import { ElMessage, ElMessageBox } from 'element-plus'


//性别列表数据
const genders = ref([{ name: '男', value: 1 }, { name: '女', value: 2 }])
// 入学年份（年级）选项：近 6 年
const thisYear = new Date().getFullYear()
const enrollYears = ref(Array.from({ length: 6 }, (_, i) => thisYear - i))
//搜索表单对象
let searchStu = ref({ clazzId: '', name: '' })
//列表展示数据
let tableData = ref([])

//钩子函数 - 页面加载时触发
onMounted(() => {
  queryPage()
  queryAllClazz()
})


//所有的班级数据
let clazzs = ref([])
//加载所有的班级数据
const queryAllClazz = async () => {
  let result = await queryAllClazzApi()
  if(result.code) {
    clazzs.value = result.data
  }
}


//复选框
let selectIds = ref([])
const handleSelectionChange = (selection) => {
  selectIds.value = selection.map(item => item.id)
}

//分页组件
const pagination = ref({currentPage: 1, pageSize: 10, total: 0})
//每页展示记录数发生变化时触发
const handleSizeChange = (pageSize) => {
  pagination.value.pageSize = pageSize
  queryPage()
}
//当前页码发生变化时触发
const handleCurrentChange = (page) => {
  pagination.value.currentPage = page
  queryPage()
}

//分页条件查询
const queryPage = async () => {
  const result = await queryPageApi(
      searchStu.value.clazzId,
      searchStu.value.name,
      pagination.value.currentPage,
      pagination.value.pageSize
  );

  if(result.code) {
    tableData.value = result.data.rows
    pagination.value.total = result.data.total
  }
}

//清空搜索栏
const clear = () => {
  searchStu.value = { clazzId: '', name: '' }
  queryPage()
}


// 时间显示：列表只到日期（列宽有限），完整时间在详情/员工页看
import { fmtDate } from '@/utils/format'

// 重置密码为默认密码（管理员）
const handleResetPassword = (row) => {
  ElMessageBox.confirm(
    `确定将「${row.name}（${row.no}）」的密码重置为默认密码 123456 吗？重置后该账号登录时必须先修改密码。`,
    '重置密码',
    { confirmButtonText: '确定重置', cancelButtonText: '取消', type: 'warning' }
  ).then(async () => {
    const result = await resetPasswordApi('student', row.id)
    if (result.code === 1) {
      ElMessage.success('已重置为 123456，该账号下次登录需修改密码')
    } else {
      ElMessage.error(result.msg || '重置失败')
    }
  }).catch(() => {})
}

//----------- 新增 / 修改 ---------------------------
let dialogFormVisible = ref(false) //控制新增/修改的对话框的显示与隐藏
let labelWidth = ref(100) //form表单label的宽度
let formTitle = ref('') //表单的标题
let stu = ref({ //学生对象-表单数据绑定
  name: '',
  no: '',
  gender: '',
  phone: '',
  clazzId: '',
  enrollYear: thisYear
})

//清空表单
const clearStu = () => {
  stu.value = {
    name: '',
    no: '',
    gender: '',
    phone: '',
    clazzId: '',
    enrollYear: thisYear
  }
}

//新增学生
const addStu = () => {
  dialogFormVisible.value = true
  formTitle.value = '新增学生'
  clearStu()
}

//修改学生
const updateStu = async (id) => {
  clearStu()
  dialogFormVisible.value = true
  formTitle.value = '修改学生'
  let result = await queryInfoApi(id)
  if(result.code){
    stu.value = result.data
  }
}

//表单校验规则
const stuFormRef = ref()
const rules = ref({
  name: [
    { required: true, message: '姓名为必填项', trigger: 'blur' },
    { min: 2, max: 50, message: '姓名长度为2-50个字', trigger: 'blur' }
  ],
  no: [
    { pattern: /^\d{4}1\d{5}$/, message: '格式：年份+1+5位序号，如 2026100001；留空自动生成', trigger: 'blur' }
  ],
  gender: [{ required: true, message: '性别为必填项', trigger: 'change' }],
  phone: [
    { required: true, message: '手机号为必填项', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/g, message: '请输入合法的手机号', trigger: 'blur' }
  ]
})

//重置表单
const resetForm = (stuForm) => {
  if (!stuForm) return
  stuForm.resetFields()
}

//-------------保存学生信息 
const save = (stuForm) => {
  //表单校验
  if(!stuForm) return
  stuForm.validate(async (valid) => {
    if(valid) {
      let api 
      if(stu.value.id) {
        api = updateApi(stu.value)
      }else {
        api = addApi(stu.value)
      }
      
      let result = await api
      if(result.code) {
        ElMessage.success('操作成功')
        dialogFormVisible.value = false
        queryPage()
      }else {
        ElMessage.error(result.msg)
      }
    }else {
      return false
    }
  })
}


//------- 删除学生
//根据ID删除单个学生
const delById = async (id) => {
  ElMessageBox.confirm('您确认删除此数据吗?' , '删除学生', {confirmButtonText:'确认', cancelButtonText:'取消', type:'warning'})
    .then(async () => {
      let result =  await deleteApi(`${id}`)
      if(result.code) {
        ElMessage.success('删除成功')
        queryPage()
      }else {
        ElMessage.error(result.msg)
      }
    }).catch(() => {
      ElMessage.info('取消删除')
    })
}

//批量删除员工
const delByIds = async () => {
  ElMessageBox.confirm('您确认删除此数据吗?' , '删除学生', {confirmButtonText:'确认', cancelButtonText:'取消',type:'warning'})
    .then(async () => {
      let result =  await deleteApi(selectIds.value.join(','))
      if(result.code) {
        ElMessage.success('删除成功')
        queryPage()
      }else {
        ElMessage.error(result.msg)
      }
    }).catch(() => {
      ElMessage.info('取消删除')
    })
}
</script>

<template>
  <div class="page-container">
    <!-- 页面标题栏 -->
    <div class="page-header-bar">
      <h2><span class="title-accent"></span>学生管理</h2>
      <div>
        <el-button class="btn-add" @click="addStu();resetForm(stuFormRef)">+ 新增学生</el-button>
        <el-button type="danger" @click="delByIds()">- 批量删除</el-button>
      </div>
    </div>

    <!-- 条件搜索表单 -->
    <div class="filter-card">
      <el-form :inline="true" :model="searchStu">
        <el-form-item label="姓名">
          <el-input v-model="searchStu.name" placeholder="请输入学生姓名"/>
        </el-form-item>

        <el-form-item label="所属班级">
          <el-select v-model="searchStu.clazzId" placeholder="请选择">
            <el-option v-for="clazz in clazzs" :label="clazz.name" :value="clazz.id" />
          </el-select>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" @click="queryPage()">查询</el-button>
          <el-button type="danger" @click="clear()">清空</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 表格容器 -->
    <div class="table-card">
      <el-table :data="tableData" border style="width: 100%" fit @selection-change="handleSelectionChange" @header-dragend="onHeaderDragend">
        <el-table-column type="selection" width="50" align="center"/>
        <el-table-column prop="name" label="姓名" align="center" width="84" />
        <el-table-column prop="no" label="学号" align="center" width="122" />
        <el-table-column prop="enrollYear" label="年级" align="center" width="74">
          <template #default="scope">{{ scope.row.enrollYear ? scope.row.enrollYear + '级' : '-' }}</template>
        </el-table-column>
        <el-table-column prop="clazzName" label="班级" align="center" min-width="152"/>
        <el-table-column prop="gender" label="性别" align="center" width="54" >
          <template #default="scope">{{ scope.row.gender == 1 ? '男': '女' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" align="center" width="110"/>
        <el-table-column label="最后修改" align="center" width="110">
          <template #default="scope">{{ fmtDate(scope.row.updateTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center" width="250" fixed="right">
          <template #default="scope">
            <el-button class="btn-edit" size="small" @click="updateStu(scope.row.id);resetForm(stuFormRef)">编辑</el-button>
            <el-button class="btn-reset" size="small" @click="handleResetPassword(scope.row)">重置密码</el-button>
            <el-button type="danger" size="small" @click="delById(scope.row.id)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 分页组件Pagination -->
    <el-pagination
      v-model:current-page="pagination.currentPage"
      v-model:page-size="pagination.pageSize"
      :page-sizes="[5, 10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next, jumper"
      :total="pagination.total"
      @size-change="handleSizeChange"
      @current-change="handleCurrentChange"
    />

  <!-- 新增/修改学生对话框 -->
  <el-dialog v-model="dialogFormVisible" :title="formTitle" width="50%">
    <el-form :model="stu" ref="stuFormRef" :rules="rules">
      <!-- 第一行 -->
      <el-row>
        <el-col :span="12">
          <el-form-item label="姓名" :label-width="labelWidth" prop="name">
            <el-input v-model="stu.name" placeholder="请输入学生姓名"/>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="学号" :label-width="labelWidth" prop="no">
            <el-input v-model="stu.no" placeholder="留空自动生成，如 2026100001"/>
          </el-form-item>
        </el-col>
      </el-row>

      <!-- 第二行 -->
      <el-row>
        <el-col :span="12">
          <el-form-item label="性别" :label-width="labelWidth"  prop="gender">
            <el-select v-model="stu.gender" placeholder="请选择" style="width: 100%;">
              <el-option v-for="gender in genders" :label="gender.name" :value="gender.value" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="手机号" :label-width="labelWidth"  prop="phone">
            <el-input v-model="stu.phone" placeholder="请输入手机号"/>
          </el-form-item>
        </el-col>
      </el-row>

      <!-- 第三行 -->
      <el-row>
        <el-col :span="12">
          <el-form-item label="所属班级" :label-width="labelWidth">
            <el-select v-model="stu.clazzId" placeholder="请选择" style="width: 100%;">
              <el-option v-for="clazz in clazzs" :label="clazz.name" :value="clazz.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="入学年份" :label-width="labelWidth">
            <el-select v-model="stu.enrollYear" placeholder="请选择年级" style="width: 100%;">
              <el-option v-for="y in enrollYears" :key="y" :label="y + ' 级'" :value="y" />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>

    <template #footer>
      <span class="dialog-footer">
        <el-button @click="dialogFormVisible = false; resetForm(stuFormRef)">取消</el-button>
        <el-button type="primary" @click="save(stuFormRef)">保存</el-button>
      </span>
    </template>
  </el-dialog>

  </div>
</template>


<style scoped>
</style>