import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import type { User } from '@/types'

interface AuthState {
  user: User | null
  accessToken: string | null
  refreshToken: string | null

  setUser:   (user: User) => void
  setTokens: (accessToken: string, refreshToken: string) => void
  logout:    () => void
  isLoggedIn: () => boolean
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set, get) => ({
      user:         null,
      accessToken:  null,
      refreshToken: null,

      setUser: (user) => set({ user }),

      setTokens: (accessToken, refreshToken) => set({ accessToken, refreshToken }),

      logout: () => set({ user: null, accessToken: null, refreshToken: null }),

      isLoggedIn: () => !!get().accessToken,
    }),
    {
      name: 'echoturtle-auth',
      // 개발 환경: accessToken도 persist (새로고침 후 MSW 테스트 가능)
      // 프로덕션: accessToken은 메모리에만 유지
      partialize: (state) =>
        import.meta.env.DEV
          ? { accessToken: state.accessToken, refreshToken: state.refreshToken, user: state.user }
          : { refreshToken: state.refreshToken, user: state.user },
    },
  ),
)
