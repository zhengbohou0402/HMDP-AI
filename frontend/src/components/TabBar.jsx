import { NavLink } from 'react-router-dom'

const tabs = [
  { to: '/', ico: '🏠', label: '首页' },
  { to: '/blog', ico: '📝', label: '探店' },
  { to: '/ai', ico: '✨', label: 'AI 助手', ai: true },
  { to: '/me', ico: '👤', label: '我的' },
]

export default function TabBar() {
  return (
    <nav className="tabbar">
      {tabs.map((t) => (
        <NavLink
          key={t.to}
          to={t.to}
          end={t.to === '/'}
          className={({ isActive }) => `tab-item ${t.ai ? 'ai-tab' : ''} ${isActive ? 'active' : ''}`}
        >
          <span className="ico">{t.ai ? '✦' : t.ico}</span>
          <span>{t.label}</span>
        </NavLink>
      ))}
    </nav>
  )
}
