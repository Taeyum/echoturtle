import lv1Img from '@/assets/turtle-levels/lv1.png'
import lv2Img from '@/assets/turtle-levels/lv2.png'
import lv3Img from '@/assets/turtle-levels/lv3.png'
import lv4Img from '@/assets/turtle-levels/lv4.png'
import lv5Img from '@/assets/turtle-levels/lv5.png'
import lv6Img from '@/assets/turtle-levels/lv6.png'
import lv7Img from '@/assets/turtle-levels/lv7.png'

interface Props {
  size?: number
  className?: string
  level?: number
}

function resolveTurtleImage(level: number) {
  if (level >= 7) return lv7Img
  if (level === 6) return lv6Img
  if (level === 5) return lv5Img
  if (level === 4) return lv4Img
  if (level === 3) return lv3Img
  if (level === 2) return lv2Img
  return lv1Img
}

export default function TurtleIcon({ size = 24, className = '', level = 1 }: Props) {
  return (
    <img
      src={resolveTurtleImage(level)}
      alt="거북이"
      width={size}
      height={size}
      className={`object-contain ${className}`}
    />
  )
}
