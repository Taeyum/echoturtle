import { useNavigate } from 'react-router-dom'

interface TopBarProps {
  title?: string
  showBack?: boolean
  rightSlot?: React.ReactNode
}

export default function TopBar({ title, showBack = false, rightSlot }: TopBarProps) {
  const navigate = useNavigate()

  return (
    <header className="flex items-center h-14 px-4 bg-white border-b border-gray-100 safe-top">
      {showBack && (
        <button
          onClick={() => navigate(-1)}
          className="mr-2 p-1 -ml-1 text-gray-600 hover:text-gray-900"
          aria-label="뒤로가기"
        >
          ←
        </button>
      )}
      {title && (
        <h1 className="flex-1 text-base font-semibold text-gray-900 truncate">{title}</h1>
      )}
      {rightSlot && <div className="ml-auto">{rightSlot}</div>}
    </header>
  )
}
