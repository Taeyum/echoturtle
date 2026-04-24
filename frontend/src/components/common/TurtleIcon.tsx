import turtleImg from '@/assets/turtle_default.png'

interface Props {
  size?: number
  className?: string
}

export default function TurtleIcon({ size = 24, className = '' }: Props) {
  return (
    <img
      src={turtleImg}
      alt="거북이"
      width={size}
      height={size}
      className={`object-contain ${className}`}
    />
  )
}
