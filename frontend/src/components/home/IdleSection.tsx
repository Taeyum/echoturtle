import turtleDefaultImage from '@/assets/turtle_default.png'

export default function IdleSection() {
  return (
    <div className="mx-4 rounded-[28px] border border-white/45 bg-white/50 px-4 py-10 text-center backdrop-blur-xl shadow-[0_20px_48px_rgba(15,118,110,0.1)]">
      <div className="mb-4 flex animate-float items-center justify-center gap-1">
        <div className="rounded-[24px] border border-white/45 bg-white/55 px-4 py-3 shadow-[0_12px_28px_rgba(14,165,233,0.12)]">
          <div className="flex items-center gap-1">
            <img src={turtleDefaultImage} alt="거북이" className="h-[56px] w-[56px] object-contain" />
            <span className="text-4xl">💤</span>
          </div>
        </div>
      </div>
      <p className="mb-1 text-base font-extrabold text-slate-800">
        거북이들이 쉬고 있어요
      </p>
      <p className="text-xs font-semibold text-slate-500">
        다음 클린업을 기다려 주세요!
      </p>
    </div>
  )
}
