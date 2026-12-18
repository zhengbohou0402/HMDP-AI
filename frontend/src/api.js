import axios from 'axios'

const api = axios.create({ baseURL: '/api', timeout: 90000 })

api.interceptors.request.use((cfg) => {
  const token = localStorage.getItem('token')
  if (token) cfg.headers.authorization = token
  return cfg
})

// 后端统一返回 { success, errorMsg, data, total }，这里解包为 data；失败抛 Error(errorMsg)
api.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && body.success === false) {
      return Promise.reject(new Error(body.errorMsg || '请求失败'))
    }
    return body?.data ?? body
  },
  (err) => {
    if (err.response?.status === 401) {
      localStorage.removeItem('token')
      window.dispatchEvent(new Event('auth-expired'))
      return Promise.reject(new Error('请先登录'))
    }
    const msg = err.response?.data?.errorMsg || err.message || '网络异常，请稍后重试'
    return Promise.reject(new Error(msg))
  },
)

export default api
