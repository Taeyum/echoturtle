import TurtleIcon from '@/components/common/TurtleIcon'

export default function IdleSection() {
  return (
    <div className="flex flex-col items-center justify-center py-10 px-4">
      <div className="animate-float mb-4 flex items-center gap-1">
        <TurtleIcon size={56} />
        <span className="text-4xl">💤</span>
      </div>
      <p className="text-base font-extrabold text-gray-700 mb-1">
        거북이들이 쉬고 있어요
      </p>
      <p className="text-xs font-semibold text-gray-400">
        다음 클린업를 기다려 주세요!
      </p>
    </div>
  )
}
