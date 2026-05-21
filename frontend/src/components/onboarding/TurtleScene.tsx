import { useEffect, useRef } from 'react'
import * as THREE from 'three'
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js'
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js'
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js'
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js'

export type SceneVariant = 'problem' | 'turtle' | 'live' | 'cta'
interface Props {
  variant: SceneVariant
  transparentBg?: boolean
  cleanOnly?: boolean
}

/* ─── shared glow sprite (module-level singleton) ─── */
let _glowTex: THREE.Texture | null = null
function getGlowTex(): THREE.Texture {
  if (_glowTex) return _glowTex
  const s = 128
  const cv = document.createElement('canvas')
  cv.width = cv.height = s
  const ctx = cv.getContext('2d')!
  const g = ctx.createRadialGradient(s / 2, s / 2, 0, s / 2, s / 2, s / 2)
  g.addColorStop(0, 'rgba(255,255,255,1)')
  g.addColorStop(0.45, 'rgba(255,255,255,0.3)')
  g.addColorStop(1, 'rgba(255,255,255,0)')
  ctx.fillStyle = g
  ctx.fillRect(0, 0, s, s)
  _glowTex = new THREE.CanvasTexture(cv)
  return _glowTex
}

/* ─── particle system ─── */
interface Particles {
  points: THREE.Points
  initX: Float32Array
  initY: Float32Array
  initZ: Float32Array
  phases: Float32Array
  speeds: Float32Array
}

function makeParticles(
  count: number,
  color: number,
  size: number,
  spreadX = 5,
  spreadY = 6,
  spreadZ = 2.5,
): Particles {
  const initX = new Float32Array(count)
  const initY = new Float32Array(count)
  const initZ = new Float32Array(count)
  const phases = new Float32Array(count)
  const speeds = new Float32Array(count)
  const pos = new Float32Array(count * 3)

  for (let i = 0; i < count; i++) {
    const x = (Math.random() - 0.5) * spreadX
    const y = (Math.random() - 0.5) * spreadY
    const z = (Math.random() - 0.5) * spreadZ
    initX[i] = x; initY[i] = y; initZ[i] = z
    pos[i * 3] = x; pos[i * 3 + 1] = y; pos[i * 3 + 2] = z
    phases[i] = Math.random() * Math.PI * 2
    speeds[i] = 0.15 + Math.random() * 0.28
  }

  const geo = new THREE.BufferGeometry()
  geo.setAttribute('position', new THREE.BufferAttribute(pos, 3))
  const mat = new THREE.PointsMaterial({
    size,
    map: getGlowTex(),
    color,
    transparent: true,
    opacity: 0.75,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
  })
  return { points: new THREE.Points(geo, mat), initX, initY, initZ, phases, speeds }
}

function tickParticles(p: Particles, t: number, halfY = 3) {
  const attr = p.points.geometry.attributes.position as THREE.BufferAttribute
  const n = p.phases.length
  for (let i = 0; i < n; i++) {
    const ph = p.phases[i], sp = p.speeds[i]
    const newY = ((p.initY[i] + t * sp + ph) % (halfY * 2)) - halfY
    attr.setXYZ(
      i,
      p.initX[i] + Math.sin(t * 0.4 + ph) * 0.28,
      newY,
      p.initZ[i] + Math.cos(t * 0.3 + ph) * 0.18,
    )
  }
  attr.needsUpdate = true
}

/* ─── ocean trash ─── */
function makeTrash(): THREE.Group {
  const g = new THREE.Group()

  // Distorted plastic bag
  const bagGeo = new THREE.PlaneGeometry(0.36, 0.5, 6, 8)
  const bagPos = bagGeo.attributes.position as THREE.BufferAttribute
  for (let i = 0; i < bagPos.count; i++) {
    bagPos.setX(i, bagPos.getX(i) + (Math.random() - 0.5) * 0.07)
    bagPos.setY(i, bagPos.getY(i) + (Math.random() - 0.5) * 0.07)
    bagPos.setZ(i, (Math.random() - 0.5) * 0.05)
  }
  bagGeo.computeVertexNormals()
  const bag = new THREE.Mesh(
    bagGeo,
    new THREE.MeshStandardMaterial({
      color: 0x99ccff,
      transparent: true,
      opacity: 0.38,
      side: THREE.DoubleSide,
      roughness: 0.05,
      metalness: 0.08,
      emissive: new THREE.Color(0x1133aa),
      emissiveIntensity: 0.25,
    }),
  )
  bag.position.set(-0.9, 0.2, 0)
  g.add(bag)

  // PET bottle
  const btlBody = new THREE.Mesh(
    new THREE.CylinderGeometry(0.05, 0.065, 0.28, 12),
    new THREE.MeshStandardMaterial({
      color: 0x66aaff,
      transparent: true,
      opacity: 0.52,
      roughness: 0.04,
      metalness: 0.12,
      emissive: new THREE.Color(0x002255),
      emissiveIntensity: 0.3,
    }),
  )
  const btlCap = new THREE.Mesh(
    new THREE.CylinderGeometry(0.052, 0.052, 0.044, 10),
    new THREE.MeshStandardMaterial({
      color: 0xff2211,
      roughness: 0.65,
      emissive: new THREE.Color(0x440000),
      emissiveIntensity: 0.4,
    }),
  )
  btlCap.position.y = 0.162
  const btl = new THREE.Group()
  btl.add(btlBody, btlCap)
  btl.position.set(0.72, 0.3, 0.2)
  btl.rotation.z = 0.35
  g.add(btl)

  // Crushed can
  const can = new THREE.Mesh(
    new THREE.CylinderGeometry(0.058, 0.058, 0.15, 12),
    new THREE.MeshStandardMaterial({
      color: 0xcc1111,
      metalness: 0.92,
      roughness: 0.08,
      emissive: new THREE.Color(0x550000),
      emissiveIntensity: 0.5,
    }),
  )
  can.position.set(-0.42, -0.52, 0.3)
  can.rotation.set(0.5, 0, 0.2)
  g.add(can)

  // Straw
  const straw = new THREE.Mesh(
    new THREE.CylinderGeometry(0.01, 0.01, 0.4, 8),
    new THREE.MeshStandardMaterial({
      color: 0xff7744,
      roughness: 0.72,
      emissive: new THREE.Color(0x221100),
      emissiveIntensity: 0.3,
    }),
  )
  straw.position.set(0.1, 0.65, 0.1)
  straw.rotation.set(0.1, 0, 0.7)
  g.add(straw)

  // Foam cup
  const cup = new THREE.Mesh(
    new THREE.CylinderGeometry(0.058, 0.08, 0.19, 10),
    new THREE.MeshStandardMaterial({
      color: 0xdddddd,
      roughness: 0.95,
      emissive: new THREE.Color(0x333333),
      emissiveIntensity: 0.12,
    }),
  )
  cup.position.set(1.0, -0.38, 0)
  cup.rotation.z = -0.45
  g.add(cup)

  // Fishing net fragment
  const net = new THREE.Mesh(
    new THREE.PlaneGeometry(0.45, 0.35, 5, 4),
    new THREE.MeshStandardMaterial({
      color: 0x99bb55,
      transparent: true,
      opacity: 0.55,
      roughness: 0.9,
      wireframe: true,
      emissive: new THREE.Color(0x223300),
      emissiveIntensity: 0.3,
    }),
  )
  net.position.set(-1.15, -0.28, 0.15)
  net.rotation.set(0.3, 0.2, 0.5)
  g.add(net)

  return g
}

/* ─── scene config ─── */
interface SceneCfg {
  bg: number
  fogColor: number
  fogD: number
  ambient: [number, number]
  key: [number, number]
  fill: [number, number]
  rim: [number, number]
  bloom: [number, number, number]
  particleColor: number
}

const CONFIGS: Record<SceneVariant, SceneCfg> = {
  problem: {
    bg: 0xbcd7f6, fogColor: 0xc8e0fb, fogD: 0.035,
    ambient: [0x8eb4df, 1.25], key: [0xffffff, 0.95], fill: [0x8fb9eb, 0.95], rim: [0xff8a6b, 0.55],
    bloom: [0.72, 0.45, 0.9],
    particleColor: 0xffb08a,
  },
  turtle: {
    bg: 0xc6defa, fogColor: 0xd3e8fe, fogD: 0.03,
    ambient: [0x8dc2ec, 1.2], key: [0xffffff, 1.45], fill: [0xa3c9ef, 0.95], rim: [0x7ce6d7, 0.45],
    bloom: [0.68, 0.5, 0.92],
    particleColor: 0x9fe9ff,
  },
  live: {
    bg: 0x0d4a38, fogColor: 0x165545, fogD: 0.045,
    ambient: [0x55aa88, 1.0], key: [0xeeffcc, 1.3], fill: [0x55aacc, 0.6], rim: [0x55ffbb, 0.5],
    bloom: [0.8, 0.5, 0.86],
    particleColor: 0x55ffcc,
  },
  cta: {
    bg: 0x0d4432, fogColor: 0x16503c, fogD: 0.045,
    ambient: [0x55aa88, 1.0], key: [0xeeffcc, 1.2], fill: [0x55bb99, 0.6], rim: [0x33ff99, 0.6],
    bloom: [0.95, 0.5, 0.84],
    particleColor: 0x99ffaa,
  },
}

export default function TurtleScene({ variant, transparentBg = false, cleanOnly = false }: Props) {
  const containerRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const container = containerRef.current
    if (!container) return
    const w = container.clientWidth, h = container.clientHeight
    const cfg = CONFIGS[variant]

    /* renderer */
    const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: transparentBg })
    renderer.setSize(w, h)
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
    if (transparentBg) renderer.setClearColor(0x000000, 0)
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.toneMapping = THREE.ACESFilmicToneMapping
    renderer.toneMappingExposure = 1.3
    renderer.shadowMap.enabled = true
    renderer.shadowMap.type = THREE.PCFSoftShadowMap
    container.appendChild(renderer.domElement)

    /* scene + camera */
    const scene = new THREE.Scene()
    if (!transparentBg) scene.background = new THREE.Color(cfg.bg)
    if (!transparentBg && !cleanOnly) {
      scene.fog = new THREE.FogExp2(cfg.fogColor, cfg.fogD)
    }

    const camera = new THREE.PerspectiveCamera(40, w / h, 0.1, 100)
    camera.position.set(0, 0, 4.5)

    /* lighting */
    scene.add(new THREE.AmbientLight(cfg.ambient[0], cfg.ambient[1]))

    const keyLight = new THREE.DirectionalLight(cfg.key[0], cfg.key[1])
    keyLight.position.set(3, 5, 4)
    keyLight.castShadow = true
    keyLight.shadow.mapSize.setScalar(1024)
    scene.add(keyLight)

    const fillLight = new THREE.DirectionalLight(cfg.fill[0], cfg.fill[1])
    fillLight.position.set(-4, 2, -3)
    scene.add(fillLight)

    const rimLight = new THREE.DirectionalLight(cfg.rim[0], cfg.rim[1])
    rimLight.position.set(0, -3, -4)
    scene.add(rimLight)

    /* caustic animated lights (non-problem) */
    const causticLights: THREE.PointLight[] = []
    if (!cleanOnly && variant !== 'problem') {
      const cDefs = [
        { color: 0x55ddff, intensity: 1.6, r: 2.2, spd: 0.45, ph: 0 },
        { color: 0xaaffee, intensity: 1.0, r: 1.6, spd: 0.65, ph: 2.1 },
        { color: 0xffeea0, intensity: 0.7, r: 2.8, spd: 0.28, ph: 4.2 },
      ]
      cDefs.forEach(({ color, intensity, r, spd, ph }) => {
        const l = new THREE.PointLight(color, intensity, 8)
        l.position.set(r, 2.5, 0)
        l.userData = { r, spd, ph }
        scene.add(l)
        causticLights.push(l)
      })
    }

    /* problem: pulsing danger light */
    let warnLight: THREE.PointLight | null = null
    if (!cleanOnly && variant === 'problem') {
      warnLight = new THREE.PointLight(0xff2200, 2.2, 7)
      warnLight.position.set(0.4, 0.3, 2)
      scene.add(warnLight)
      const wl2 = new THREE.PointLight(0xff5500, 1.0, 5)
      wl2.position.set(-1.2, -0.5, 1.5)
      scene.add(wl2)
    }

    /* particles */
    const particles = makeParticles(180, cfg.particleColor, 0.055)
    const micro = makeParticles(100, 0xffffff, 0.025, 4, 5, 2)
    if (!cleanOnly) scene.add(particles.points, micro.points)

    /* trash */
    let trash: THREE.Group | null = null
    if (!cleanOnly && (variant === 'problem' || variant === 'turtle')) {
      trash = makeTrash()
      if (variant === 'turtle') trash.scale.setScalar(1.25)
      scene.add(trash)
    }

    /* sparkle ring (cta) */
    let sparkleRing: THREE.Group | null = null
    if (!cleanOnly && variant === 'cta') {
      sparkleRing = new THREE.Group()
      const sm = new THREE.MeshStandardMaterial({
        color: 0x22dd55,
        emissive: new THREE.Color(0x22dd55),
        emissiveIntensity: 2.5,
      })
      for (let i = 0; i < 16; i++) {
        const a = (i / 16) * Math.PI * 2
        const m = new THREE.Mesh(new THREE.OctahedronGeometry(0.065), sm)
        m.position.set(Math.cos(a) * 1.9, Math.sin(a) * 1.9, 0)
        sparkleRing.add(m)
      }
      scene.add(sparkleRing)
    }

    /* GLB model */
    let turtleModel: THREE.Group | null = null
    let mixer: THREE.AnimationMixer | null = null
    if (variant !== 'problem') {
      const loader = new GLTFLoader()
      loader.load(
        variant === 'live' ? '/models/turtle2.glb' : '/models/turtle.glb',
        (gltf) => {
          turtleModel = gltf.scene
          turtleModel.traverse((child) => {
            if (!(child as THREE.Mesh).isMesh) return
            const mesh = child as THREE.Mesh
            mesh.castShadow = true
            mesh.receiveShadow = true
            const mat = mesh.material as THREE.MeshStandardMaterial
            if (!mat) return
            if (mat.map) mat.map.colorSpace = THREE.SRGBColorSpace
            mat.needsUpdate = true
          })

          const box = new THREE.Box3().setFromObject(turtleModel)
          const sz = box.getSize(new THREE.Vector3())
          const maxDim = Math.max(sz.x, sz.y, sz.z)
          turtleModel.userData.maxDim = maxDim
          const sc = 2.0 / maxDim
          turtleModel.scale.setScalar(sc)
          turtleModel.position.sub(box.getCenter(new THREE.Vector3()).multiplyScalar(sc))

          if (variant === 'live') {
            turtleModel.scale.multiplyScalar(0.7)
            turtleModel.rotation.y = Math.PI / 2
          }

          scene.add(turtleModel)

          if (gltf.animations.length > 0) {
            mixer = new THREE.AnimationMixer(turtleModel)
            gltf.animations.forEach((clip) => mixer!.clipAction(clip).play())
          }
        },
      )
    }

    /* post-processing — bloom */
    const composer = new EffectComposer(renderer)
    composer.addPass(new RenderPass(scene, camera))
    const bloom = new UnrealBloomPass(
      new THREE.Vector2(w, h),
      cleanOnly ? 0.45 : cfg.bloom[0],
      cleanOnly ? 0.35 : cfg.bloom[1],
      cleanOnly ? 0.98 : cfg.bloom[2],
    )
    composer.addPass(bloom)

    /* mouse */
    let mouseX = 0, mouseY = 0
    const onPtr = (e: PointerEvent) => {
      const r = container.getBoundingClientRect()
      mouseX = ((e.clientX - r.left) / r.width - 0.5) * 2
      mouseY = ((e.clientY - r.top) / r.height - 0.5) * 2
    }
    container.addEventListener('pointermove', onPtr)

    /* resize */
    const onResize = () => {
      const nw = container.clientWidth, nh = container.clientHeight
      camera.aspect = nw / nh
      camera.updateProjectionMatrix()
      renderer.setSize(nw, nh)
      composer.setSize(nw, nh)
      bloom.resolution.set(nw, nh)
    }
    window.addEventListener('resize', onResize)

    /* animation loop */
    let frameId: number
    const clock = new THREE.Clock()

    function animate() {
      frameId = requestAnimationFrame(animate)
      const delta = clock.getDelta()
      const t = clock.getElapsedTime()

      if (mixer) mixer.update(delta)

      if (!cleanOnly) {
        tickParticles(particles, t, 3)
        tickParticles(micro, t * 0.55, 2.5)
      }

      /* caustic lights orbit */
      if (!cleanOnly) {
        causticLights.forEach((l) => {
          const { r, spd, ph } = l.userData as { r: number; spd: number; ph: number }
          l.position.x = Math.cos(t * spd + ph) * r
          l.position.z = Math.sin(t * spd * 0.8 + ph) * (r * 0.55)
          l.intensity = 0.9 + Math.sin(t * 2.5 + ph) * 0.6
        })
      }

      /* warning pulse */
      if (!cleanOnly && warnLight) warnLight.intensity = 1.6 + Math.sin(t * 1.8) * 0.8

      /* turtle model animation */
      if (turtleModel) {
        if (variant === 'turtle') {
          const dur = 3.5
          const prog = Math.min(t / dur, 1)
          const eased = 1 - Math.pow(1 - prog, 4)
          const baseScale = 2.0 / (turtleModel.userData.maxDim as number || 1)
          turtleModel.scale.setScalar(baseScale * 0.8)
          turtleModel.position.set(
            -2.5 * (1 - eased) + Math.sin(t * 1.5) * 0.12 * (1 - eased),
            1.2 * (1 - eased) + Math.sin(t * 2) * 0.08,
            -15 + 15 * eased,
          )
          if (prog < 1) {
            turtleModel.rotation.set(
              Math.sin(t * 2.5) * 0.07 * (1 - eased),
              0.3 * (1 - eased),
              Math.sin(t * 3) * 0.1 * (1 - eased),
            )
          } else {
            const it = t - dur
            turtleModel.rotation.set(
              mouseY * 0.1,
              Math.sin(it * 0.4) * 0.28 + mouseX * 0.22,
              Math.sin(it * 0.6) * 0.025,
            )
          }
        } else if (variant === 'live') {
          turtleModel.rotation.y = Math.PI / 2 + Math.sin(t * 0.3) * 0.07 + mouseX * 0.1
          turtleModel.rotation.x = Math.sin(t * 0.5) * 0.03 + mouseY * 0.07
          turtleModel.position.y = Math.sin(t * 0.8) * 0.09
        } else {
          turtleModel.rotation.y = Math.sin(t * 0.3) * 0.16 + mouseX * 0.3
          turtleModel.rotation.x = Math.sin(t * 0.5) * 0.04 + mouseY * 0.1
          turtleModel.position.y = Math.sin(t * 0.8) * 0.12
        }
      }

      /* trash animation */
      if (!cleanOnly && trash) {
        trash.children.forEach((child, i) => {
          const off = i * 1.4
          if (variant === 'problem') {
            const cx = child.position.x, cz = child.position.z
            child.position.x = cx + (-cz * 0.0007 + Math.sin(t * 0.5 + off) * 0.0012)
            child.position.z = cz + cx * 0.0007
            child.position.y += Math.sin(t * 0.5 + off) * 0.003
            child.rotation.y += 0.004
          } else {
            child.position.y = Math.sin(t * 0.4 + off) * 0.28 + (i % 3 - 1) * 0.45
            child.rotation.z = Math.sin(t * 0.25 + i) * 0.18
          }
        })
      }

      /* sparkle ring */
      if (!cleanOnly && sparkleRing) {
        sparkleRing.rotation.y = t * 0.22
        sparkleRing.children.forEach((child, i) => {
          child.scale.setScalar(0.75 + Math.sin(t * 2.5 + i * 0.55) * 0.3)
        })
      }

      if (transparentBg && cleanOnly) renderer.render(scene, camera)
      else composer.render()
    }
    animate()

    return () => {
      cancelAnimationFrame(frameId)
      window.removeEventListener('resize', onResize)
      container.removeEventListener('pointermove', onPtr)
      composer.dispose()
      renderer.dispose()
      if (container.contains(renderer.domElement)) container.removeChild(renderer.domElement)
    }
  }, [variant])

  return <div ref={containerRef} className="w-full h-full" />
}
