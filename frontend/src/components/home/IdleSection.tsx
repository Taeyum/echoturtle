import sleepingTurtleImage from '@/assets/sleeping_turtle.png'

export default function IdleSection() {
  return (
    <div className="mx-5 rounded-[28px] border border-white/70 bg-white/82 px-5 py-8 text-center shadow-[0_14px_34px_rgba(15,118,110,0.08)] backdrop-blur-xl">
      <div className="-my-16 -translate-y-3 overflow-hidden">
        <img
          src={sleepingTurtleImage}
          alt="쉬고 있는 거북이"
          className="mx-auto h-[340px] w-full max-w-[430px] object-cover object-center"
        />
      </div>
      <p className="mb-1 text-[17px] font-extrabold tracking-[-0.02em] text-gray-950">
        거북이들이 쉬고 있어요
      </p>
      <p className="text-[13px] font-semibold text-gray-500">
        다음 플로깅이 열리면 홈에서 바로 확인할 수 있어요.
      </p>
    </div>
  )
}
