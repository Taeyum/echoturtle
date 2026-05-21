import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import type { User } from '@/types'

const AUTH_STORAGE_KEY = 'echoturtle-auth'
const AUTH_WAS_ACTIVE_KEY = 'auth-was-active'
const LEGACY_REFRESH_TOKEN_KEY = 'refreshToken'

interface AuthState {
  user: User | null
  accessToken: string | null
  signupStatus: 'PROFILE_SETUP_REQUIRED' | 'ACTIVE' | null

  setUser: (user: User) => void
  setSession: (accessToken: string, user: User) => void
  setAccessToken: (accessToken: string) => void
  setSignupStatus: (status: 'PROFILE_SETUP_REQUIRED' | 'ACTIVE') => void
  clearSession: () => void
  logout: () => void
  isLoggedIn: () => boolean
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set, get) => ({
      user: null,
      accessToken: null,
      signupStatus: null,

      setUser: (user) => set({ user }),

      setSession: (accessToken, user) => {
        localStorage.setItem(AUTH_WAS_ACTIVE_KEY, 'true')
        set({ accessToken, user })
      },

      setAccessToken: (accessToken) => {
        localStorage.setItem(AUTH_WAS_ACTIVE_KEY, 'true')
        set({ accessToken })
      },

      setSignupStatus: (signupStatus) => set({ signupStatus }),

      clearSession: () => {
        localStorage.removeItem(LEGACY_REFRESH_TOKEN_KEY)
        set({ user: null, accessToken: null, signupStatus: null })
      },

      logout: () => {
        localStorage.removeItem(AUTH_WAS_ACTIVE_KEY)
        localStorage.removeItem(LEGACY_REFRESH_TOKEN_KEY)
        set({ user: null, accessToken: null, signupStatus: null })
      },

      isLoggedIn: () => !!get().accessToken,
    }),
    {
      name: AUTH_STORAGE_KEY,
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({
        accessToken: state.accessToken,
        user: state.user ? { ...state.user, profileImage: null } : null,
      }),
      merge: (persisted, current) => ({
        ...current,
        ...(persisted as Partial<AuthState>),
      }),
    },
  ),
)
