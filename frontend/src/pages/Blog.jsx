import { useEffect, useState } from 'react'
import api from '../api.js'

/** 后端 blog.content 是 HTML 片段（含 <br/>），转成纯文本换行后渲染 */
function clean(html) {
  return String(html || '')
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/?[^>]+>/g, '')
    .replace(/\n{3,}/g, '\n\n')
    .trim()
}

export default function Blog() {
  const [blogs, setBlogs] = useState([])
  const [expanded, setExpanded] = useState({})
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    setLoading(true)
    api.get('/blog/hot', { params: { current: 1 } })
      .then((list) => setBlogs(list || []))
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false))
  }, [])

  const like = async (b) => {
    try {
      await api.put(`/blog/like/${b.id}`)
      setBlogs((prev) => prev.map((x) => (
        x.id === b.id
          ? { ...x, isLike: !x.isLike, liked: (x.liked || 0) + (x.isLike ? -1 : 1) }
          : x
      )))
    } catch (e) {
      alert(e.message)
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <h1 className="page-title">探店笔记</h1>
        <span className="page-sub">热门</span>
      </div>
      {loading && <div className="loading">加载中…</div>}
      {error && <div className="error">{error}</div>}
      {!loading && blogs.length === 0 && <div className="empty">还没有笔记</div>}
      {blogs.map((b) => {
        const text = clean(b.content)
        const open = !!expanded[b.id]
        const longText = text.length > 120
        return (
          <div key={b.id} className="card blog-card">
            <div className="blog-head">
              <div className="avatar">{(b.name || '匿').slice(0, 1)}</div>
              <div>
                <div style={{ fontWeight: 700, fontSize: 14 }}>{b.name || '匿名用户'}</div>
                <div className="muted" style={{ fontSize: 11 }}>探店笔记 #{b.id}</div>
              </div>
            </div>
            {b.title && <p className="blog-title">{b.title}</p>}
            <p className={`blog-content ${longText && !open ? 'clamp' : ''}`}>{text}</p>
            {longText && (
              <button className="blog-expand" onClick={() => setExpanded((e) => ({ ...e, [b.id]: !open }))}>
                {open ? '收起' : '展开全文'}
              </button>
            )}
            <div className="blog-foot">
              <button className={`like-btn ${b.isLike ? 'liked' : ''}`} onClick={() => like(b)}>
                {b.isLike ? '❤️' : '🤍'} {b.liked ?? 0}
              </button>
              <span>💬 {b.comments ?? 0}</span>
              <span style={{ marginLeft: 'auto' }}>{String(b.createTime || '').replace('T', ' ').slice(0, 16)}</span>
            </div>
          </div>
        )
      })}
    </div>
  )
}
