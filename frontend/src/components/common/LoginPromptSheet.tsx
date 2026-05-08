import TurtleIcon from './TurtleIcon'
import BottomSheet from './BottomSheet'
import Button from './Button'
import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/constants/routes'

interface LoginPromptSheetProps {
  isOpen: boolean
  onClose: () => void
  context?: 'apply' | 'create' | 'chat' | 'turtle' | 'default'
}

const MESSAGES: Record<string, string> = {
  apply:   '플로깅에 참여 신청하려면 로그인이 필요해요',
  create:  '로그인된 사용자만 플로깅을 생성할 수 있어요',
  chat:    '메시지를 보내려면 로그인해 주세요',
  turtle:  '로그인하면 나만의 거북이가 생기고 포인트가 쌓여요',
  default: '로그인이 필요한 기능이에요',
}

export default function LoginPromptSheet({ isOpen, onClose, context = 'default' }: LoginPromptSheetProps) {
  const navigate = useNavigate()

  const goLogin = (provider: 'kakao' | 'google') => {
    onClose()
    navigate(`${ROUTES.LOGIN}?provider=${provider}`)
  }

  return (
    <BottomSheet isOpen={isOpen} onClose={onClose}>
      <div className="px-5 py-6 space-y-5">
        <div className="text-center space-y-1">
          <TurtleIcon size={32} className="mx-auto" />
          <p className="text-base font-semibold text-gray-800">{MESSAGES[context]}</p>
        </div>
        <div className="space-y-3">
          <Button variant="secondary" fullWidth size="lg" onClick={() => goLogin('kakao')}>
            카카오로 로그인
          </Button>
          <Button variant="outline" fullWidth size="lg" onClick={() => goLogin('google')}>
            구글로 로그인
          </Button>
        </div>
        <button onClick={onClose} className="w-full text-sm text-gray-400 text-center py-1">
          나중에 할게요
        </button>
      </div>
    </BottomSheet>
  )
}
