import { useMemo, useState, type ReactNode } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  ArrowUp,
  Bot,
  ChevronLeft,
  Loader2,
  Megaphone,
  OctagonAlert,
  Play,
  RotateCcw,
  Send,
  Settings2,
  Sparkles,
  Square,
  Trash2,
} from 'lucide-react'
import { iotApi, type RobotCommandAction, type RobotCommandResponse } from '@/api/iot'
import { userApi } from '@/api/user'
import { ROUTES, buildRoute } from '@/constants/routes'
import { useAuthStore } from '@/stores/useAuthStore'
import type { UserProfileResponse } from '@/types'
import backgroundPng from '@/assets/background.png'

type CommandLogStatus = 'success' | 'error'

interface CommandLog {
  id: string
  time: string
  action: string
  commandId?: string
  status: CommandLogStatus
  message: string
}

interface CommandConfig {
  label: string
  action: RobotCommandAction
  tone?: 'default' | 'danger' | 'dark'
  icon: ReactNode
}

const ROBOT_OPTIONS = [
  { id: 'TURTLE-001', label: '두리' },
  { id: 'TURTLE-002', label: '마리' },
]

const COMMANDS: CommandConfig[] = [
  { label: '자율 배회 시작', action: 'START_PATROL', icon: <Play size={16} /> },
  { label: '정지', action: 'STOP', icon: <Square size={16} /> },
  { label: '재개', action: 'RESUME', icon: <RotateCcw size={16} /> },
  { label: '시작점 복귀', action: 'RETURN_TO_POINT', icon: <ArrowLeft size={16} /> },
  { label: '수동 모드', action: 'SET_MODE_MANUAL', icon: <Bot size={16} /> },
  { label: '자율 모드', action: 'SET_MODE_AUTO', icon: <Sparkles size={16} /> },
]

function nowLabel() {
  return new Date().toLocaleTimeString('ko-KR', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  })
}

function errorMessage(error: unknown) {
  const apiError = error as {
    status?: number
    code?: string
    message?: string
    response?: { status?: number; data?: { code?: string; detail?: string; message?: string } }
  }
  const status = apiError.status ?? apiError.response?.status
  const code = apiError.code ?? apiError.response?.data?.code
  const detail = apiError.message ?? apiError.response?.data?.detail ?? apiError.response?.data?.message

  if (status === 401) return '관리자 권한이 만료됐어요. 다시 로그인 해주세요.'
  if (code === 'IOT_008') return '지원하지 않는 명령이거나 로봇 ID/속도 값이 올바르지 않습니다.'
  if (code === 'IOT_009') return '명령 실행에 필요한 입력값이 누락됐습니다.'
  if (code === 'IOT_011') return 'MQTT 브로커 연결에 실패했습니다.'
  return detail || '명령 전송에 실패했습니다.'
}

function commandButtonClass(tone: CommandConfig['tone'], large = false) {
  const base = large
    ? 'min-h-[64px] w-full rounded-[24px] px-4 py-4 text-[15px]'
    : 'min-h-[48px] w-full rounded-[18px] px-3 py-3 text-[12px]'
  const toneClass = tone === 'danger'
    ? 'bg-red-500 text-white shadow-[0_16px_34px_rgba(239,68,68,0.28)]'
    : tone === 'dark'
      ? 'bg-slate-800 text-white shadow-[0_14px_30px_rgba(15,23,42,0.18)]'
      : 'border border-white/45 bg-white/72 text-slate-700 shadow-[0_12px_26px_rgba(15,23,42,0.06)]'
  return `${base} inline-flex items-center justify-center gap-2 font-extrabold transition active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-55 ${toneClass}`
}

export default function RobotControlPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((s) => s.isLoggedIn())
  const storedRole = useAuthStore((s) => s.user?.role ?? null)
  const [robotId, setRobotId] = useState(ROBOT_OPTIONS[0].id)
  const [pendingAction, setPendingAction] = useState<string | null>(null)
  const [toast, setToast] = useState<{ type: CommandLogStatus; message: string } | null>(null)
  const [logs, setLogs] = useState<CommandLog[]>([])
  const [showAdvanced, setShowAdvanced] = useState(false)

  const [trashId, setTrashId] = useState('demo-trash-001')
  const [cleaningMethod, setCleaningMethod] = useState('SUCTION')
  const [positionX, setPositionX] = useState('0')
  const [positionY, setPositionY] = useState('0')
  const [positionZ, setPositionZ] = useState('0')
  const [speakText, setSpeakText] = useState('')
  const [expression, setExpression] = useState('')

  const { data: currentUserProfile, isLoading: isRoleLoading } = useQuery<UserProfileResponse>({
    queryKey: ['user', 'me'],
    queryFn: () => userApi.getMe().then((r) => r.data),
    enabled: isLoggedIn,
    staleTime: 30_000,
  })

  const effectiveRole = currentUserProfile?.role ?? storedRole
  const canControlRobot = effectiveRole === 'ADMIN' || effectiveRole === 'SUPER_ADMIN'
  const backTo = id ? buildRoute.raidDetail(id) : ROUTES.RAID
  const isBusy = pendingAction !== null

  const latestLogs = useMemo(() => logs.slice(0, 5), [logs])

  function pushLog(log: Omit<CommandLog, 'id' | 'time'>) {
    setLogs((prev) => [
      {
        id: `${Date.now()}-${Math.random().toString(16).slice(2)}`,
        time: nowLabel(),
        ...log,
      },
      ...prev,
    ].slice(0, 5))
  }

  function showToast(type: CommandLogStatus, message: string) {
    setToast({ type, message })
    window.setTimeout(() => {
      setToast((current) => current?.message === message ? null : current)
    }, 2800)
  }

  function handleSuccess(action: string, response: RobotCommandResponse) {
    const message = `${action} 명령 전송 완료: ${response.command_id}`
    showToast('success', message)
    pushLog({
      action,
      commandId: response.command_id,
      status: 'success',
      message: `HTTP 200 / message_id ${response.message_id}`,
    })
  }

  function handleFailure(action: string, error: unknown) {
    const message = `${action} 실패: ${errorMessage(error)}`
    showToast('error', message)
    pushLog({
      action,
      status: 'error',
      message,
    })
  }

  async function handleAssignRaid() {
    if (!id) {
      showToast('error', '레이드 ID 가 없습니다 (URL 경로 확인)')
      return
    }
    if (!robotId.trim() || isBusy) return
    setPendingAction('ASSIGN_RAID')
    try {
      await iotApi.assignRobotToRaid(robotId.trim(), id)
      showToast('success', `${robotId} 을(를) 이 레이드에 할당했습니다`)
      pushLog({ action: 'ASSIGN_RAID', status: 'success', message: `raidId=${id}` })
    } catch (error) {
      handleFailure('ASSIGN_RAID', error)
    } finally {
      setPendingAction(null)
    }
  }

  async function sendCommand(action: RobotCommandAction, data?: Record<string, unknown>) {
    if (!robotId.trim() || isBusy) return
    if (action === 'EMERGENCY_STOP' && !window.confirm('비상정지 명령을 전송할까요?')) return

    setPendingAction(action)
    try {
      const response = await iotApi.issueCommand(robotId.trim(), {
        command: action,
        params: data ?? {},
      })
      handleSuccess(action, response.data)
    } catch (error) {
      handleFailure(action, error)
      if ((error as { status?: number })?.status === 401) navigate(ROUTES.LOGIN, { replace: true })
    } finally {
      setPendingAction(null)
    }
  }

  function sendCleanTrash() {
    if (!trashId.trim() || !cleaningMethod.trim()) {
      showToast('error', 'CLEAN_TRASH 실패: trash_id와 cleaning_method를 입력해주세요.')
      return
    }
    sendCommand('CLEAN_TRASH', {
      trash_id: trashId.trim(),
      cleaning_method: cleaningMethod.trim(),
      position: {
        x: Number(positionX),
        y: Number(positionY),
        z: Number(positionZ),
      },
    })
  }

  function sendSpeak() {
    if (!speakText.trim()) {
      showToast('error', 'SPEAK 실패: 말하기 텍스트를 입력해주세요.')
      return
    }
    sendCommand('SPEAK', { text: speakText.trim() })
  }

  function sendExpress() {
    if (!expression.trim()) {
      showToast('error', 'EXPRESS 실패: 표현 값을 입력해주세요.')
      return
    }
    sendCommand('EXPRESS', { expression: expression.trim() })
  }

  async function sendManualControl(label: string, linearX: number, angularZ: number) {
    if (!robotId.trim() || isBusy) return
    const action = `MANUAL_${label}`
    setPendingAction(action)
    try {
      const response = await iotApi.issueManualControl(robotId.trim(), {
        linear_x: linearX,
        angular_z: angularZ,
      })
      handleSuccess(action, response.data)
    } catch (error) {
      handleFailure(action, error)
      if ((error as { status?: number })?.status === 401) navigate(ROUTES.LOGIN, { replace: true })
    } finally {
      setPendingAction(null)
    }
  }

  if (!isLoggedIn) return <Navigate to={ROUTES.LOGIN} replace />
  if (isRoleLoading && !canControlRobot) {
    return (
      <div className="flex min-h-full items-center justify-center bg-[#eef9f5] text-slate-500">
        <Loader2 className="mr-2 animate-spin" size={18} />
        권한 확인 중
      </div>
    )
  }
  if (!canControlRobot) return <Navigate to={backTo} replace />

  return (
    <div
      className="relative flex min-h-full flex-col overflow-hidden bg-[#eef9f5]"
      style={{
        backgroundImage: `linear-gradient(180deg, rgba(247,255,252,0.97) 0%, rgba(236,250,255,0.95) 34%, rgba(248,250,252,0.98) 100%), url(${backgroundPng})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center top',
      }}
    >
      <div className="pointer-events-none absolute inset-0">
        <div className="absolute -top-28 left-1/2 h-72 w-72 -translate-x-1/2 rounded-full bg-white/55 blur-3xl" />
        <div className="absolute left-[-60px] top-28 h-44 w-44 rounded-full bg-emerald-200/38 blur-3xl" />
        <div className="absolute right-[-64px] top-52 h-48 w-48 rounded-full bg-sky-200/36 blur-3xl" />
      </div>

      {toast && (
        <div className="fixed inset-x-4 top-16 z-[80] mx-auto max-w-md">
          <div className={`rounded-[20px] px-4 py-3 text-[12px] font-extrabold text-white shadow-[0_18px_42px_rgba(15,23,42,0.18)] ${
            toast.type === 'success' ? 'bg-emerald-500' : 'bg-red-500'
          }`}>
            {toast.message}
          </div>
        </div>
      )}

      <div className="relative z-10 flex-1 overflow-y-auto px-4 pb-28 pt-5">
        <header className="mb-4 flex items-center gap-3">
          <button
            type="button"
            onClick={() => navigate(backTo)}
            className="flex h-10 w-10 items-center justify-center rounded-full bg-white/72 text-slate-600 shadow-[0_8px_20px_rgba(15,23,42,0.06)]"
          >
            <ChevronLeft size={22} />
          </button>
          <div className="min-w-0">
            <p className="text-[19px] font-black tracking-[-0.03em] text-slate-900">로봇 제어</p>
            <p className="text-[11px] font-bold text-slate-400">관리자 전용 AIOT 명령 콘솔</p>
          </div>
        </header>

        {id && (
          <section className="mb-4 rounded-[20px] border border-emerald-200/60 bg-white/72 p-4 shadow-[0_12px_28px_rgba(15,23,42,0.06)]">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <p className="text-[13px] font-extrabold text-slate-900">레이드 사진 표시 활성화</p>
                <p className="mt-1 text-[11px] font-medium text-slate-500">
                  로봇이 인식한 사진을 이 레이드 라이브 통계에 자동으로 묶어줍니다.
                </p>
              </div>
              <button
                type="button"
                onClick={handleAssignRaid}
                disabled={isBusy}
                className="flex-shrink-0 rounded-2xl bg-gradient-to-r from-emerald-500 via-teal-500 to-sky-500 px-3 py-2 text-[12px] font-bold text-white shadow-[0_10px_24px_rgba(16,185,129,0.25)] disabled:opacity-50"
              >
                {pendingAction === 'ASSIGN_RAID' ? '할당 중...' : '이 레이드에 할당'}
              </button>
            </div>
          </section>
        )}

        <section className="mb-4 rounded-[28px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <div className="mb-3 flex items-center gap-2">
            <Bot size={18} className="text-emerald-600" />
            <h2 className="text-[14px] font-black text-slate-900">대상 로봇</h2>
          </div>
          <select
            value={robotId}
            onChange={(event) => setRobotId(event.target.value)}
            className="h-12 w-full rounded-[18px] border border-white/60 bg-white/78 px-3 text-[13px] font-extrabold text-slate-800 outline-none focus:border-emerald-300"
          >
            {ROBOT_OPTIONS.map((option) => (
              <option key={option.id} value={option.id}>{option.label}</option>
            ))}
          </select>
        </section>

        <section className="mb-4 rounded-[28px] border border-red-100/80 bg-white/62 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <button
            type="button"
            onClick={() => sendCommand('EMERGENCY_STOP')}
            disabled={isBusy}
            className={commandButtonClass('danger', true)}
          >
            {pendingAction === 'EMERGENCY_STOP' ? <Loader2 className="animate-spin" size={18} /> : <OctagonAlert size={20} />}
            비상정지
          </button>
          <p className="mt-2 flex items-center gap-1.5 text-[11px] font-bold text-red-500">
            <AlertTriangle size={13} />
            전송 전 확인창이 표시됩니다.
          </p>
        </section>

        <section className="mb-4 rounded-[28px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <h2 className="mb-3 text-[14px] font-black text-slate-900">기본 명령</h2>
          <div className="grid grid-cols-2 gap-2">
            {COMMANDS.map((command) => (
              <button
                key={command.action}
                type="button"
                onClick={() => sendCommand(command.action)}
                disabled={isBusy}
                className={commandButtonClass(command.tone)}
              >
                {pendingAction === command.action ? <Loader2 className="animate-spin" size={16} /> : command.icon}
                {command.label}
              </button>
            ))}
          </div>
        </section>

        <section className="mb-4 rounded-[28px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <h2 className="mb-3 text-[14px] font-black text-slate-900">데모 명령</h2>
          <div className="grid gap-2">
            <button type="button" onClick={sendCleanTrash} disabled={isBusy} className={commandButtonClass('default')}>
              {pendingAction === 'CLEAN_TRASH' ? <Loader2 className="animate-spin" size={16} /> : <Trash2 size={16} />}
              쓰레기 처리
            </button>
            <div className="grid grid-cols-[1fr_auto] gap-2">
              <input
                value={speakText}
                onChange={(event) => setSpeakText(event.target.value)}
                className="h-12 min-w-0 rounded-[18px] bg-white/78 px-3 text-[12px] font-bold outline-none focus:ring-2 focus:ring-emerald-200"
                placeholder="말하기 문구"
              />
              <button type="button" onClick={sendSpeak} disabled={isBusy} className="inline-flex h-12 w-12 items-center justify-center rounded-[18px] bg-white/78 text-slate-700 shadow-[0_10px_20px_rgba(15,23,42,0.05)] disabled:opacity-50">
                {pendingAction === 'SPEAK' ? <Loader2 className="animate-spin" size={16} /> : <Megaphone size={16} />}
              </button>
            </div>
            <div className="grid grid-cols-[1fr_auto] gap-2">
              <input
                value={expression}
                onChange={(event) => setExpression(event.target.value)}
                className="h-12 min-w-0 rounded-[18px] bg-white/78 px-3 text-[12px] font-bold outline-none focus:ring-2 focus:ring-emerald-200"
                placeholder="표현 값"
              />
              <button type="button" onClick={sendExpress} disabled={isBusy} className="inline-flex h-12 w-12 items-center justify-center rounded-[18px] bg-white/78 text-slate-700 shadow-[0_10px_20px_rgba(15,23,42,0.05)] disabled:opacity-50">
                {pendingAction === 'EXPRESS' ? <Loader2 className="animate-spin" size={16} /> : <Send size={16} />}
              </button>
            </div>
            <button
              type="button"
              onClick={() => setShowAdvanced((current) => !current)}
              className="inline-flex h-10 items-center justify-center gap-2 rounded-[16px] bg-slate-100 px-3 text-[11px] font-extrabold text-slate-500"
            >
              <Settings2 size={14} />
              쓰레기 처리 기본값 {showAdvanced ? '접기' : '수정'}
            </button>
            {showAdvanced && (
              <div className="grid gap-2 rounded-[20px] bg-white/45 p-3">
                <input value={trashId} onChange={(event) => setTrashId(event.target.value)} className="h-10 rounded-[14px] bg-white/80 px-3 text-[11px] font-bold outline-none focus:ring-2 focus:ring-emerald-200" placeholder="trash_id" />
                <input value={cleaningMethod} onChange={(event) => setCleaningMethod(event.target.value)} className="h-10 rounded-[14px] bg-white/80 px-3 text-[11px] font-bold outline-none focus:ring-2 focus:ring-emerald-200" placeholder="cleaning_method" />
                <div className="grid grid-cols-3 gap-2">
                  <input value={positionX} onChange={(event) => setPositionX(event.target.value)} className="h-10 rounded-[14px] bg-white/80 px-3 text-[11px] font-bold outline-none focus:ring-2 focus:ring-emerald-200" placeholder="x" inputMode="decimal" />
                  <input value={positionY} onChange={(event) => setPositionY(event.target.value)} className="h-10 rounded-[14px] bg-white/80 px-3 text-[11px] font-bold outline-none focus:ring-2 focus:ring-emerald-200" placeholder="y" inputMode="decimal" />
                  <input value={positionZ} onChange={(event) => setPositionZ(event.target.value)} className="h-10 rounded-[14px] bg-white/80 px-3 text-[11px] font-bold outline-none focus:ring-2 focus:ring-emerald-200" placeholder="z" inputMode="decimal" />
                </div>
              </div>
            )}
          </div>
        </section>

        <section className="mb-4 rounded-[28px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <h2 className="mb-3 text-[14px] font-black text-slate-900">수동 조종</h2>
          <div className="mx-auto grid max-w-[220px] grid-cols-3 gap-2">
            <div />
            <button type="button" disabled={isBusy} onClick={() => sendManualControl('FORWARD', 0.5, 0)} className={commandButtonClass('default')}><ArrowUp size={18} /></button>
            <div />
            <button type="button" disabled={isBusy} onClick={() => sendManualControl('LEFT', 0, 0.5)} className={commandButtonClass('default')}><ArrowLeft size={18} /></button>
            <button type="button" disabled={isBusy} onClick={() => sendManualControl('STOP', 0, 0)} className={commandButtonClass('dark')}><Square size={16} /></button>
            <button type="button" disabled={isBusy} onClick={() => sendManualControl('RIGHT', 0, -0.5)} className={commandButtonClass('default')}><ArrowRight size={18} /></button>
            <div />
            <button type="button" disabled={isBusy} onClick={() => sendManualControl('BACKWARD', -0.5, 0)} className={commandButtonClass('default')}><ArrowDown size={18} /></button>
            <div />
          </div>
        </section>

        <section className="mb-4 rounded-[28px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <h2 className="mb-3 text-[14px] font-black text-slate-900">최근 명령 로그</h2>
          {latestLogs.length === 0 ? (
            <p className="rounded-[18px] bg-white/55 px-3 py-4 text-center text-[12px] font-bold text-slate-400">아직 전송한 명령이 없습니다.</p>
          ) : (
            <div className="space-y-2">
              {latestLogs.map((log) => (
                <div key={log.id} className="rounded-[18px] bg-white/68 px-3 py-3">
                  <div className="mb-1 flex items-center justify-between gap-2">
                    <span className={`rounded-full px-2 py-0.5 text-[10px] font-black ${log.status === 'success' ? 'bg-emerald-50 text-emerald-700' : 'bg-red-50 text-red-600'}`}>{log.status === 'success' ? '성공' : '실패'}</span>
                    <span className="text-[10px] font-bold text-slate-400">{log.time}</span>
                  </div>
                  <p className="truncate text-[12px] font-black text-slate-800">{log.action}</p>
                  {log.commandId && <p className="mt-1 truncate text-[10px] font-bold text-slate-500">command_id: {log.commandId}</p>}
                  <p className="mt-1 line-clamp-2 text-[10px] font-semibold text-slate-500">{log.message}</p>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="rounded-[28px] border border-white/45 bg-white/58 p-4 shadow-[0_18px_40px_rgba(15,23,42,0.06)] backdrop-blur-xl">
          <h2 className="mb-3 text-[14px] font-black text-slate-900">운영 명령</h2>
          <button
            type="button"
            onClick={() => sendCommand('END_PLOGGING')}
            disabled={isBusy}
            className={commandButtonClass('dark')}
          >
            {pendingAction === 'END_PLOGGING' ? <Loader2 className="animate-spin" size={16} /> : <Square size={16} />}
            로봇 작업 종료
          </button>
        </section>
      </div>
    </div>
  )
}
