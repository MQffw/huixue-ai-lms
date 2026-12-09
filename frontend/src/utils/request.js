import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'

//创建axios实例对象
const request = axios.create({
  baseURL: '/api',
  timeout: 600000
})

// 同一条错误信息在极短时间内只弹一次，避免"页面自己提示 + 拦截器提示"重复弹两个
let lastErrorMsg = ''
let lastErrorAt = 0
const showErrorOnce = (msg) => {
  const now = Date.now()
  if (msg === lastErrorMsg && now - lastErrorAt < 1500) return
  lastErrorMsg = msg
  lastErrorAt = now
  ElMessage.error(msg)
}

const readLoginUser = () => {
  try {
    return JSON.parse(localStorage.getItem('loginUser'))
  } catch {
    return null
  }
}

const clearLoginUser = () => localStorage.removeItem('loginUser')

// access token 过期后，用 refresh token 换新的一对 token。
// 并发请求同时 401 时只发起一次刷新，其余请求复用同一个 Promise。
let refreshingPromise = null
const refreshTokens = () => {
  const loginUser = readLoginUser()
  if (!loginUser || !loginUser.refreshToken) return Promise.resolve(null)
  if (!refreshingPromise) {
    const p = axios
      .post('/api/auth/refresh', { refreshToken: loginUser.refreshToken })
      .then((res) => {
        const body = res.data
        if (body && body.code === 1 && body.data && body.data.accessToken) {
          const latest = readLoginUser() || loginUser
          const merged = {
            ...latest,
            ...body.data.user,
            token: body.data.accessToken,
            refreshToken: body.data.refreshToken
          }
          localStorage.setItem('loginUser', JSON.stringify(merged))
          return merged.token
        }
        return null
      })
      .catch(() => null)
    refreshingPromise = p
    p.finally(() => {
      refreshingPromise = null
    })
  }
  return refreshingPromise
}

// 请求拦截器：携带 access token
request.interceptors.request.use(
  (config) => {
    const loginUser = readLoginUser()
    if (loginUser && loginUser.token) {
      config.headers.token = loginUser.token
    }
    return config
  }
)

// 响应拦截器
request.interceptors.response.use(
  (response) => response.data,
  async (error) => {
    const status = error.response && error.response.status
    const url = (error.config && error.config.url) || ''
    const isAuthEndpoint = url.includes('/auth/login') || url.includes('/auth/refresh')

    // 401：先尝试用 refresh token 换新 token，成功则重放原请求（只重试一次）
    if (status === 401 && !isAuthEndpoint && error.config && !error.config.__retried) {
      error.config.__retried = true
      const newToken = await refreshTokens()
      if (newToken) {
        error.config.headers = error.config.headers || {}
        error.config.headers.token = newToken
        return request(error.config)
      }
      ElMessage.error('登录已过期，请重新登录')
      clearLoginUser()
      router.push('/login')
      return Promise.reject(error)
    }

    if (status === 401) {
      // 认证接口自身的 401（或刷新失败）：回到登录页
      clearLoginUser()
      if (router.currentRoute.value.path !== '/login') {
        ElMessage.error('登录已过期，请重新登录')
        router.push('/login')
      }
      return Promise.reject(error)
    }

    // 后端业务异常（400/403/500 等）都带 { code, msg }，必须提示出来。
    let msg = ''
    const data = error.response && error.response.data
    if (data && typeof data === 'object') {
      msg = data.msg || data.message || ''
    } else if (typeof data === 'string' && data && data.length < 200) {
      msg = data
    }
    if (!msg) {
      if (error.code === 'ECONNABORTED') {
        msg = '请求超时，请稍后重试'
      } else if (status === 404) {
        msg = '接口不存在：' + url
      } else if (error.response) {
        msg = `请求失败（HTTP ${status}）`
      } else {
        msg = '网络异常，请检查网络或服务是否已启动'
      }
    }
    showErrorOnce(msg)

    // 让调用方可以拿到统一后的提示语
    error.userMessage = msg
    return Promise.reject(error)
  }
)

export default request
