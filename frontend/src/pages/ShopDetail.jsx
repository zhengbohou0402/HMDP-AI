import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import api from '../api.js'
import { fmtTime, shopEmoji, yuan } from '../format.js'

export default function ShopDetail() {
  const { id } = useParams()
  const nav = useNavigate()
  const [shop, setShop] = useState(null)
  const [vouchers, setVouchers] = useState([])
  const [msg, setMsg] = useState('')
  const [err, setErr] = useState('')
  const [busyId, setBusyId] = useState(null)

  useEffect(() => {
    api.get(`/shop/${id}`).then(setShop).catch((e) => setErr(e.message))
    api.get(`/voucher/list/${id}`).then((list) => setVouchers(list || [])).catch(() => {})
  }, [id])

  const seckill = async (v) => {
    setMsg(''); setErr(''); setBusyId(v.id)
    try {
      const orderId = await api.post(`/voucher-order/seckill/${v.id}`)
      setMsg(`抢购成功！订单号：${orderId}`)
    } catch (e) {
      setErr(e.message || '抢购失败')
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <button className="btn ghost sm" onClick={() => nav(-1)}>← 返回</button>
        <span className="page-sub">店铺详情</span>
      </div>

      {err && <div className="card error">{err}</div>}
      {!shop && !err && <div className="loading">加载中…</div>}

      {shop && (
        <>
          <div className="detail-hero">
            <h2>{shopEmoji(shop.name)} {shop.name}</h2>
            <div className="hero-line">★ {(Number(shop.score || 0) / 10).toFixed(1)} 分 · {shop.area || '—'} · 人均 ¥{shop.avgPrice ?? '-'}</div>
            <div className="hero-line">📍 {shop.address || '地址暂无'}</div>
            <div className="hero-line">🕒 营业时间 {shop.openHours || '10:00-22:00'} · 已售 {shop.sold ?? 0}</div>
          </div>

          <h3 style={{ margin: '16px 2px 8px', fontSize: 16 }}>优惠券</h3>
          {vouchers.length === 0 && <div className="empty">这家店暂时没有优惠券</div>}
          {vouchers.map((v) => (
            <div key={v.id} className="card voucher-card">
              <div className="voucher-price">
                <div className="amt">¥{yuan(v.payValue)}</div>
                <div className="unit">抵扣 ¥{yuan(v.actualValue)}</div>
              </div>
              <div className="voucher-body">
                <div className="voucher-title">{v.title}</div>
                <div className="voucher-rule">{v.subTitle || v.rules || '到店使用'}</div>
                <div className="voucher-rule">
                  {v.type === 1
                    ? `秒杀券 · 库存 ${v.stock ?? '-'} · ${fmtTime(v.beginTime)} ~ ${fmtTime(v.endTime)}`
                    : '普通券'}
                </div>
              </div>
              {v.type === 1 && (
                <button className="btn sm" disabled={busyId === v.id || (v.stock ?? 1) <= 0} onClick={() => seckill(v)}>
                  {busyId === v.id ? '抢购中' : (v.stock ?? 1) <= 0 ? '已抢光' : '抢券'}
                </button>
              )}
            </div>
          ))}

          {msg && <div className="card" style={{ color: 'var(--ok)', fontSize: 14 }}>{msg}</div>}
          {err && <div className="card error">{err}</div>}
        </>
      )}
    </div>
  )
}
