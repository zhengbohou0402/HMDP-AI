// 分类 → emoji / 配色的小映射（演示用，避免依赖 nginx 静态图片资源）
export function shopEmoji(typeName = '') {
  if (/美食|餐|吃/.test(typeName)) return '🍜'
  if (/ktv|唱/i.test(typeName)) return '🎤'
  if (/丽人|美发|美容/.test(typeName)) return '💇'
  if (/健身|运动/.test(typeName)) return '🏋'
  if (/酒吧|酒/.test(typeName)) return '🍺'
  if (/亲子|孩子|儿童/.test(typeName)) return '🧸'
  if (/足|按摩|spa/i.test(typeName)) return '💆'
  if (/景点|旅行|游/.test(typeName)) return '🏞'
  return '🏪'
}

export function yuan(fen) {
  if (fen == null) return '-'
  const v = Number(fen) / 100
  return Number.isInteger(v) ? String(v) : v.toFixed(1)
}

export function fmtTime(t) {
  if (!t) return ''
  return String(t).replace('T', ' ').slice(0, 16)
}
