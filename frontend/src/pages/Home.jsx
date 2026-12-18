import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api from '../api.js'
import { shopEmoji } from '../format.js'

const PAGE_SIZE = 5

export default function Home() {
  const nav = useNavigate()
  const [types, setTypes] = useState([])
  const [activeType, setActiveType] = useState(null)
  const [shops, setShops] = useState([])
  const [page, setPage] = useState(1)
  const [hasMore, setHasMore] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [keyword, setKeyword] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    api.get('/shop-type/list')
      .then((list) => {
        setTypes(list || [])
        if (list?.length) setActiveType(list[0].id)
      })
      .catch((e) => setError(e.message))
  }, [])

  useEffect(() => {
    if (activeType == null) return
    setLoading(true)
    setError('')
    setPage(1)
    api.get('/shop/of/type', { params: { typeId: activeType, current: 1 } })
      .then((list) => { setShops(list || []); setHasMore((list || []).length >= PAGE_SIZE) })
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false))
  }, [activeType])

  const loadMore = async () => {
    if (activeType == null || loadingMore) return
    setLoadingMore(true)
    try {
      const next = page + 1
      const list = await api.get('/shop/of/type', { params: { typeId: activeType, current: next } })
      setShops((prev) => [...prev, ...(list || [])])
      setPage(next)
      setHasMore((list || []).length >= PAGE_SIZE)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoadingMore(false)
    }
  }

  const doSearch = async (e) => {
    e?.preventDefault()
    const kw = keyword.trim()
    if (!kw) return
    setLoading(true)
    setError('')
    try {
      const list = await api.get('/shop/of/name', { params: { name: kw, current: 1 } })
      setShops(list || [])
      setHasMore(false)
      setActiveType(null)
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  const typeName = (typeId) => types.find((t) => t.id === typeId)?.name || ''

  return (
    <div className="page">
      <div className="page-head">
        <h1 className="page-title">发现好店</h1>
        <span className="page-sub">AI 导购 · 本地生活</span>
      </div>

      <form onSubmit={doSearch} style={{ display: 'flex', gap: 8, marginBottom: 10 }}>
        <input
          className="input"
          placeholder="搜索店名，如：茶餐厅 / 火锅"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <button className="btn" type="submit">搜索</button>
      </form>

      <div className="chip-row">
        {types.map((t) => (
          <button
            key={t.id}
            className={`chip ${activeType === t.id ? 'active' : ''}`}
            onClick={() => { setKeyword(''); setActiveType(t.id) }}
          >
            {shopEmoji(t.name)} {t.name}
          </button>
        ))}
      </div>

      {loading && <div className="loading">加载中…</div>}
      {error && <div className="error">{error}</div>}
      {!loading && !error && shops.length === 0 && <div className="empty">暂无店铺</div>}

      {!loading && !error && shops.map((s, i) => (
        <div key={s.id} className="card shop-card" onClick={() => nav(`/shop/${s.id}`)}>
          <div className={`shop-emoji c${(i % 3) + 1}`}>{shopEmoji(s.name + typeName(s.typeId))}</div>
          <div className="shop-info">
            <p className="shop-name">{s.name}</p>
            <div className="shop-meta">
              <span className="score">★ {s.score != null ? (Number(s.score) / 10).toFixed(1) : '-'}</span>
              <span className="dot">·</span>
              <span>{s.area || '—'}</span>
              <span className="dot">·</span>
              <span>人均 ¥{s.avgPrice ?? '-'}</span>
              <span className="dot">·</span>
              <span>已售 {s.sold ?? 0}</span>
            </div>
            <div className="shop-addr">{s.address || '地址暂无'}</div>
          </div>
        </div>
      ))}
      {!loading && hasMore && (
        <button className="btn ghost block" onClick={loadMore} disabled={loadingMore}>
          {loadingMore ? '加载中…' : '加载更多'}
        </button>
      )}
    </div>
  )
}
