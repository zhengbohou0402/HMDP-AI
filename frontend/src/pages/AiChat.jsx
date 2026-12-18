import { useEffect, useRef, useState } from 'react'
import api from '../api.js'

const QUICK = [
  '附近有什么评分高的美食店？',
  '帮我查 1 号店铺的详细信息和优惠券',
  '推荐几家适合约会的店',
  '我是用户 1，帮我抢 10 号秒杀券',
]

function uuid() {
  if (globalThis.crypto?.randomUUID) return crypto.randomUUID()
  return 's-' + Date.now() + '-' + Math.random().toString(16).slice(2)
}

/** 极简 Markdown 渲染：**粗体**、`行内代码`、- / 1. 列表 */
function Inline({ text }) {
  const parts = String(text).split(/(\*\*[^*]+\*\*|`[^`]+`)/g)
  return parts.map((p, i) => {
    if (p.startsWith('**') && p.endsWith('**')) return <strong key={i}>{p.slice(2, -2)}</strong>
    if (p.startsWith('`') && p.endsWith('`')) return <code key={i}>{p.slice(1, -1)}</code>
    return <span key={i}>{p}</span>
  })
}

function BubbleContent({ text }) {
  const lines = String(text || '').split('\n')
  const blocks = []
  let list = []
  const flush = (key) => {
    if (list.length) {
      blocks.push(
        <ul key={`ul-${key}`}>
          {list.map((item, i) => <li key={i}><Inline text={item} /></li>)}
        </ul>,
      )
      list = []
    }
  }
  lines.forEach((line, idx) => {
    const heading = line.match(/^\s*#{1,6}\s+(.*)$/)
    if (/^\s*-{3,}\s*$/.test(line)) {
      flush(idx)
      blocks.push(<div key={`hr-${idx}`} style={{ height: 1, background: 'var(--line)', margin: '8px 0' }} />)
      return
    }
    if (heading) {
      flush(idx)
      blocks.push(<div key={`h-${idx}`} style={{ fontWeight: 700, marginTop: 6 }}><Inline text={heading[1].replace(/\*\*/g, '')} /></div>)
      return
    }
    const m = line.match(/^\s*(?:[-*•]|\d+[.、])\s+(.*)$/)
    if (m) {
      list.push(m[1])
    } else {
      flush(idx)
      if (line.trim() === '') {
        blocks.push(<div key={`br-${idx}`} style={{ height: 4 }} />)
      } else {
        blocks.push(<div key={idx}><Inline text={line} /></div>)
      }
    }
  })
  flush('end')
  return <>{blocks}</>
}

export default function AiChat() {
  const [sessionId, setSessionId] = useState(() => {
    let sid = localStorage.getItem('ai_session')
    if (!sid) { sid = uuid(); localStorage.setItem('ai_session', sid) }
    return sid
  })
  const [messages, setMessages] = useState([
    { role: 'ai', content: '你好，我是黑马点评 AI 助手 ✦\n可以帮你找店、查优惠券、抢秒杀券，商家也可以找我创建秒杀券。' },
  ])
  const [input, setInput] = useState('')
  const [loading, setLoading] = useState(false)
  const [userId, setUserId] = useState(null)
  const listRef = useRef(null)

  useEffect(() => {
    if (localStorage.getItem('token')) {
      api.get('/user/me').then((u) => setUserId(u?.id ?? null)).catch(() => {})
    }
  }, [])

  useEffect(() => {
    window.scrollTo({ top: document.documentElement.scrollHeight, behavior: 'smooth' })
  }, [messages, loading])

  const send = async (raw) => {
    const text = (raw ?? input).trim()
    if (!text || loading) return
    setInput('')
    setMessages((m) => [...m, { role: 'user', content: text }])
    setLoading(true)
    try {
      const res = await api.post('/ai/chat', { message: text, sessionId, userId })
      if (res?.sessionId && res.sessionId !== sessionId) {
        setSessionId(res.sessionId)
        localStorage.setItem('ai_session', res.sessionId)
      }
      setMessages((m) => [...m, { role: 'ai', content: res?.reply || '（空回复）', cached: res?.cached }])
    } catch (e) {
      setMessages((m) => [...m, { role: 'ai', content: `出错了：${e.message}` }])
    } finally {
      setLoading(false)
    }
  }

  const newChat = () => {
    const sid = uuid()
    setSessionId(sid)
    localStorage.setItem('ai_session', sid)
    setMessages([{ role: 'ai', content: '新对话已开始，想找点什么？' }])
  }

  return (
    <div className="page ai-page">
      <div className="ai-head">
        <div className="ai-brand">
          <div className="ai-logo">✦</div>
          <div>
            <h1>AI 导购助手</h1>
            <p>Vertex AI · Gemini 4 hydrogen · Tool Calling</p>
          </div>
        </div>
        <button className="btn ghost sm" onClick={newChat}>新对话</button>
      </div>

      <div className="ai-messages" ref={listRef}>
        {messages.map((m, i) => (
          <div key={i} className={`msg ${m.role}`}>
            <div className="bubble">
              <BubbleContent text={m.content} />
              {m.role === 'ai' && m.cached && <div className="cached-tag">⚡ 命中回答缓存（未消耗 token）</div>}
            </div>
          </div>
        ))}
        {loading && (
          <div className="msg ai">
            <div className="bubble">
              <span className="ai-typing"><i /><i /><i /></span>
              <span className="muted" style={{ marginLeft: 6, fontSize: 12 }}>正在思考并调用工具…</span>
            </div>
          </div>
        )}
      </div>

      <div className="ai-quick">
        {QUICK.map((q) => <button key={q} onClick={() => send(q)} disabled={loading}>{q}</button>)}
      </div>

      <div className="ai-composer">
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') send() }}
          placeholder="问点什么，比如：附近有什么好吃的？"
        />
        <button onClick={() => send()} disabled={loading || !input.trim()}>➤</button>
      </div>
    </div>
  )
}
