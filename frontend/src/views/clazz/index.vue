<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, ref, watch } from 'vue'
import { queryPageApi , addApi, queryInfoApi, updateApi, deleteApi, deleteBatchApi} from '@/api/clazz'
import { queryAllApi as queryAllEmpApi } from '@/api/emp'
import { queryAllApi as queryAllProgramApi } from '@/api/program'
import { queryAvailableApi as queryAvailableRoomApi } from '@/api/room'
import { ElMessage, ElMessageBox } from 'element-plus'

//学科列表数据
const subjects = ref([{ name: 'Java', value: 1 },{ name: '前端', value: 2 },{ name: '大数据', value: 3 },{ name: 'Python', value: 4 },{ name: 'Go', value: 5 },{ name: '嵌入式', value: 6 }])
//搜索表单对象
let searchClazz = ref({begin:'', end:'', date:[], name:''})
//列表展示数据
let tableData = ref([])

//复选框 - 选中的ID
let selectIds = ref([])
const handleSelectionChange = (selection) => {
  selectIds.value = selection.map(item => item.id)
}

//批量删除
const deleteByIds = () => {
  if (selectIds.value.length === 0) {
    ElMessage.warning('请选择要删除的班级')
    return
  }
  ElMessageBox.confirm('确定删除选中的班级吗?', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    const result = await deleteBatchApi(selectIds.value)
    if (result.code) {
      ElMessage.success('删除成功')
      queryPage()
    } else {
      ElMessage.error(result.msg)
    }
  })
}

//钩子函数 - 页面加载时触发
onMounted(() => {
  queryPage()
  queryAllEmp()
  queryAllProgram()
  queryAllRoom()
})

// 教室下拉（固定教室，可空）
let rooms = ref([])
const queryAllRoom = async () => {
  const r = await queryAvailableRoomApi()
  if (r.code) rooms.value = r.data
}

// 培养方案下拉
let programs = ref([])
const queryAllProgram = async () => {
  const r = await queryAllProgramApi()
  if (r.code) programs.value = r.data
}

//所有的员工数据
let emps = ref([])
//加载所有的员工数据
const queryAllEmp = async () => {
  let result = await queryAllEmpApi()
  if(result.code) {
    emps.value = result.data
  }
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
      searchClazz.value.begin,
      searchClazz.value.end,
      searchClazz.value.name,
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
  searchClazz.value = {begin:'', end:'', date:[], name:''}
  queryPage()
}

//监听searchEmp的date属性
watch(() => searchClazz.value.date, (newVal, oldVal) => {
  console.log(`newVal : ${newVal} ; oldVal: ${oldVal} `)
  if(newVal.length > 0) {
    console.log('-----------');
    searchClazz.value.begin = newVal[0]
    searchClazz.value.end = newVal[1]
  }else {
    console.log('==========');
    searchClazz.value.begin = ''
    searchClazz.value.end = ''
  }
})



//----------- 新增 / 修改 ---------------------------
let dialogFormVisible = ref(false) //控制新增/修改的对话框的显示与隐藏
let labelWidth = ref(80) //form表单label的宽度
let formTitle = ref('') //表单的标题
//员工对象-表单数据绑定
let clazz = ref({
  id: '',
  name: '',
  room: '',
  beginDate: '',
  endDate: '',
  subject: '',
  masterId: '',
  roomId: null,
  programId: null,
  currentTermNo: 1
})

//清空表单
const clearClazz = () => {
  clazz.value = {
    id: '',
    name: '',
    room: '',
    beginDate: '',
    endDate: '',
    subject: '',
    masterId: '',
    roomId: null,
    programId: null,
    currentTermNo: 1
  }
}

//新增班级
const addClazz = () => {
  dialogFormVisible.value = true
  formTitle.value = '新增班级'
  clearClazz()
}

//修改班级
const updateClazz = async (id) => {
  clearClazz()
  let result = await queryInfoApi(id)
  if(result.code){
    clazz.value = result.data
    dialogFormVisible.value = true
  }
}

//表单校验规则
const clazzFormRef = ref()
const rules = ref({
  name: [
    { required: true, message: '班级名称为必填项', trigger: 'blur' },
    { min: 4, max: 30, message: '用户名长度为4-30个字', trigger: 'blur' }
  ],
  room: [
    { min: 1, max: 20, message: '班级教室长度为1-20个字', trigger: 'blur' }
  ],
  beginDate: [{ required: true, message: '开课时间为必填项', trigger: 'change' }],
  endDate: [{ required: true, message: '结课时间为必填项', trigger: 'change' }],
  subject: [{ required: true, message: '学科为必填项', trigger: 'change' }]
})

//重置表单
const resetForm = (clazzForm) => {
  if (!clazzForm) return
  clazzForm.resetFields()
}

//-------------保存班级信息 
const save = (clazzForm) => {
  console.log('clazzForm: ' + clazz);
  // debugger;
  //表单校验
  if(!clazzForm) return
  clazzForm.validate(async (valid) => {
    if(valid) {
      let api 
      if(clazz.value.id) {
        api = updateApi(clazz.value)
      }else {
        api = addApi(clazz.value)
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
      console.log('valid: '+ valid);
      
      return false
    }
  })
}


//------- 删除班级
//根据ID删除单个班级
const delById = async (id) => {
  ElMessageBox.confirm('您确认删除此数据吗?' , '删除班级', {confirmButtonText:'确认', cancelButtonText:'取消',type:'warning'})
    .then(async () => {
      let result =  await deleteApi(id)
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
    <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>班级管理</h2>
      </div>
      <div>
        <el-button class="btn-add" @click="addClazz();resetForm(clazzFormRef)">+ 新增班级</el-button>
        <el-button type="danger" @click="deleteByIds"> - 批量删除</el-button>
      </div>
    </div>

    <!-- 条件搜索表单 -->
    <div class="filter-card">
      <el-form :inline="true" :model="searchClazz">
        <el-form-item label="班级名称">
          <el-input v-model="searchClazz.name" placeholder="请输入班级名称"/>
        </el-form-item>

        <el-form-item label="结课时间">
          <el-date-picker
            v-model="searchClazz.date"
            type="daterange"
            range-separator=" 至 "
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="YYYY-MM-DD"
          />
        </el-form-item>

        <el-form-item>
          <el-button type="primary" @click="queryPage()">查询</el-button>
          <el-button type="danger" @click="clear()">清空</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 列表展示 -->
    <div class="table-card">
      <el-table :data="tableData" border style="width: 100%" fit @selection-change="handleSelectionChange" @header-dragend="onHeaderDragend">
        <el-table-column type="selection" width="55" align="center"/>
        <el-table-column type="index" label="序号" width="55" align="center"/>
        <el-table-column prop="name" label="班级名称" align="center" width="170px" show-overflow-tooltip />
        <el-table-column label="固定教室" align="center" width="110px">
          <template #default="{ row }">{{ row.roomName || row.room || '—' }}</template>
        </el-table-column>
        <el-table-column prop="masterName" label="班主任" align="center" width="90px"/>
        <el-table-column prop="programName" label="培养方案" align="center" min-width="160px" show-overflow-tooltip>
          <template #default="{ row }">
            <el-tag v-if="row.programName" size="small" effect="plain">{{ row.programName }}</el-tag>
            <el-tag v-else size="small" type="info" effect="plain">未绑定</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="currentTermNo" label="学期" align="center" width="70px"/>
        <el-table-column prop="beginDate" label="开课时间" align="center" width="110px"/>
        <el-table-column prop="endDate" label="结课时间" align="center" width="110px"/>
        <el-table-column prop="status" label="状态" align="center" width="100px" />
        <el-table-column prop="updateTime" label="最后修改时间" align="center" width="130px" />
        <el-table-column label="操作" align="center" width="150" fixed="right">
          <template #default="scope">
            <el-button class="btn-edit" size="small" @click="updateClazz(scope.row.id); resetForm(clazzFormRef)">编辑</el-button>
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

    <!-- 新增/修改员工对话框 -->
    <el-dialog v-model="dialogFormVisible" :title="formTitle" width="35%">
      <el-form :model="clazz" ref="clazzFormRef" :rules="rules">
        <el-form-item label="班级名称" :label-width="labelWidth" prop="name">
          <el-input v-model="clazz.name" placeholder="请输入班级名称" />
        </el-form-item>

        <el-form-item label="固定教室" :label-width="labelWidth">
          <el-select v-model="clazz.roomId" placeholder="可选，班级平时上课的教室" clearable filterable style="width: 100%;">
            <el-option v-for="r in rooms" :key="r.id" :label="`${r.code}（${r.capacity}座）`" :value="r.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="开课时间" :label-width="labelWidth" prop="beginDate">
          <el-date-picker v-model="clazz.beginDate" type="date" placeholder="请选择开课时间" value-format="YYYY-MM-DD" style="width: 100%;"/>
        </el-form-item>

        <el-form-item label="结课时间" :label-width="labelWidth" prop="endDate">
          <el-date-picker v-model="clazz.endDate" type="date" placeholder="请选择结课时间" value-format="YYYY-MM-DD" style="width: 100%;"/>
        </el-form-item>

        <el-form-item label="班主任" :label-width="labelWidth">
          <el-select v-model="clazz.masterId" placeholder="请选择班主任" style="width: 100%;">
            <el-option v-for="emp in emps" :label="emp.name" :value="emp.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="学科" :label-width="labelWidth" prop="subject">
          <el-select v-model="clazz.subject" placeholder="请选择学科" style="width: 100%;">
            <el-option v-for="sub in subjects" :label="sub.name" :value="sub.value" />
          </el-select>
        </el-form-item>

        <el-form-item label="培养方案" :label-width="labelWidth">
          <el-select v-model="clazz.programId" placeholder="绑定培养方案（决定要修哪些课）" clearable filterable style="width: 100%;">
            <el-option v-for="p in programs" :key="p.id" :label="`${p.name}（${p.courseCount || 0} 门课）`" :value="p.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="当前学期" :label-width="labelWidth">
          <el-input-number v-model="clazz.currentTermNo" :min="1" :max="12" controls-position="right" />
          <span style="font-size: 12px; color: #909399; margin-left: 8px">排课按此学期取方案课程</span>
        </el-form-item>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogFormVisible = false; resetForm(clazzFormRef)">取消</el-button>
          <el-button type="primary" @click="save(clazzFormRef)">保存</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>


<style scoped>
</style>