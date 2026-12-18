import { useEffect, useState } from 'react'
import api from '../api.js'

export default function Me() {
  const [me, setMe] = useState(null)
  const [phone, setPhone] = useState('13800138000')
  const [code, setCode] = useState('')
  const [countdown, setCountdown] = useState(0)
  const [msg, setMsg] = useState('')
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)

  const loadMe = () => {
    if (!localStorage.getItem('token')) { setMe(null); return }
    api.get('/user/me').then(setMe).catch(() => setMe(null))
  }
  useEffect(loadMe, [])

  useEffect(() => {
    if (countdown <= 0) return
    const t = setTimeout(() => setCountdown((c) => c - 1), 1000)
    return () => clearTimeout(t)
  }, [countdown])

  const sendCode = async () => {
    setErr(''); setMsg('')
    if (!/^1[3-9]\d{9}$/.test(phone)) { setErr('手机号格式不正确'); return }
    try {
      await api.post(`/user/code?phone=${encodeURIComponent(phone)}`)
      setCountdown(60)
      setMsg('验证码已发送（演示环境：验证码打印在后端日志里）')
    } catch (e) { setErr(e.message) }
  }

  const login = async () => {
    setErr(''); setMsg(''); setBusy(true)
    try {
      const token = await api.post('/user/login', { phone, code })
      localStorage.setItem('token', token)
      setCode('')
      setMsg('登录成功')
      loadMe()
    } catch (e) {
      setErr(e.message || '登录失败')
    } finally {
      setBusy(false)
    }
  }

  const sign = async () => {
    setErr(''); setMsg('')
    try {
      await api.post('/user/sign')
      const count = await api.get('/user/sign/count')
      setMsg(`签到成功！已连续签到 ${count} 天`)
    } catch (e) { setErr(e.message) }
  }

  const logout = async () => {
    try { await api.post('/user/logout') } catch { /* ignore */ }
    localStorage.removeItem('token')
    setMe(null)
    setMsg('已退出登录')
  }

  if (me) {
    return (
      <div className="page">
        <div className="page-head"><h1 className="page-title">我的</h1></div>
        <div className="card profile-card">
          <div className="profile-avatar">{(me.nickName || '用').slice(0, 1)}</div>
          <div>
            <div style={{ fontSize: 17, fontWeight: 700 }}>{me.nickName || '点评用户'}</div>
            <div className="muted">用户 ID：{me.id}</div>
          </div>
        </div>
        <div className="card" style={{ display: 'flex', gap: 10 }}>
          <button className="btn block" onClick={sign}>今日签到</button>
          <button className="btn ghost block" onClick={logout}>退出登录</button>
        </div>
        {msg && <div className="card" style={{ color: 'var(--ok)', fontSize: 14 }}>{msg}</div>}
        {err && <div className="card error">{err}</div>}
      </div>
    )
  }

  return (
    <div className="page">
      <div className="page-head">
        <h1 className="page-title">登录</h1>
        <span className="page-sub">手机验证码登录</span>
      </div>
      <div className="card">
        <div className="form-row">
          <input className="input" placeholder="手机号" value={phone} inputMode="numeric" onChange={(e) => setPhone(e.target.value)} />
        </div>
        <div className="form-row">
          <input className="input" placeholder="验证码" value={code} inputMode="numeric" maxLength={6} onChange={(e) => setCode(e.target.value)} />
          <button className="btn ghost" onClick={sendCode} disabled={countdown > 0}>
            {countdown > 0 ? `${countdown}s` : '获取验证码'}
          </button>
        </div>
        <button className="btn block" onClick={login} disabled={busy}>{busy ? '登录中…' : '登录'}</button>
        {msg && <p className="muted" style={{ marginBottom: 0 }}>{msg}</p>}
        {err && <p className="error" style={{ marginBottom: 0 }}>{err}</p>}
      </div>
      <div className="card muted" style={{ fontSize: 12 }}>
        登录后可点赞笔记、参与秒杀抢券。<br />
        AI 助手在未登录时也可使用（只读查询）；抢券时请在 AI 页面或本页先登录。
      </div>
    </div>
  )
}
