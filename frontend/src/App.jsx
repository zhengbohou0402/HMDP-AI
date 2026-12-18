import { useEffect } from 'react'
import { Routes, Route, useLocation } from 'react-router-dom'
import TabBar from './components/TabBar.jsx'
import Home from './pages/Home.jsx'
import ShopDetail from './pages/ShopDetail.jsx'
import Blog from './pages/Blog.jsx'
import AiChat from './pages/AiChat.jsx'
import Me from './pages/Me.jsx'

export default function App() {
  const { pathname } = useLocation()

  useEffect(() => {
    const onExpired = () => {
      // token 失效时由各页面自行处理提示，这里只做跳转兜底
      if (pathname === '/me') return
    }
    window.addEventListener('auth-expired', onExpired)
    return () => window.removeEventListener('auth-expired', onExpired)
  }, [pathname])

  const hideTab = pathname.startsWith('/shop/')

  return (
    <div className={`app-shell ${hideTab ? 'no-tab' : ''}`}>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/shop/:id" element={<ShopDetail />} />
        <Route path="/blog" element={<Blog />} />
        <Route path="/ai" element={<AiChat />} />
        <Route path="/me" element={<Me />} />
        <Route path="*" element={<Home />} />
      </Routes>
      {!hideTab && <TabBar />}
    </div>
  )
}
