import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { useAuthStore } from '@/stores/useAuthStore'
import { ApiError, type ProblemDetail } from '@/types/error'

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  withCredentials: true,
  timeout: 10000,
  headers: { 'Content-Type': 'application/json' },
})

// 요청 인터셉터: 액세스 토큰 주입
apiClient.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/**
 * axios 에러 → ApiError 변환.
 * `error.response.data` 가 ProblemDetail (numeric `status` 필드 보유) 형태일 때만 변환,
 * 그 외에는 원본 에러를 그대로 통과시켜 호출처가 axios 에러로 다룰 수 있게 한다.
 */
function parseProblemDetail(err: unknown): unknown {
  if (!axios.isAxiosError(err)) return err
  const axErr = err as AxiosError
  const data = axErr.response?.data
  if (!data || typeof data !== 'object') return err
  const pd = data as Partial<ProblemDetail>
  if (typeof pd.status !== 'number') return err
  return new ApiError(
    pd.status,
    pd.code,
    pd.detail ?? pd.title ?? axErr.message,
    pd.errors ?? [],
    pd.traceId,
  )
}

// 응답 인터셉터: 401 → 토큰 재발급 후 재시도 (1회)
let isRefreshing = false
let failedQueue: Array<{ resolve: (v: string) => void; reject: (e: unknown) => void }> = []

function processQueue(error: unknown, token: string | null) {
  failedQueue.forEach((p) => (token ? p.resolve(token) : p.reject(error)))
  failedQueue = []
}

apiClient.interceptors.response.use(
  (res) => res,
  async (error) => {
    const originalRequest = error.config as InternalAxiosRequestConfig | undefined

    if (!originalRequest || !error.response) {
      return Promise.reject(parseProblemDetail(error))
    }

    if (
      error.response.status !== 401 ||
      originalRequest._retry === true ||
      originalRequest._isBootstrap === true
    ) {
      return Promise.reject(parseProblemDetail(error))
    }

    if (isRefreshing) {
      return new Promise((resolve, reject) => {
        failedQueue.push({ resolve, reject })
      }).then((token) => {
        originalRequest.headers = originalRequest.headers ?? {}
        originalRequest.headers.Authorization = `Bearer ${token}`
        return apiClient(originalRequest)
      })
    }

    originalRequest._retry = true
    isRefreshing = true

    try {
      const { data } = await apiClient.post(
        '/auth/token/refresh',
        undefined,
        {
          _isBootstrap: true,
        } as InternalAxiosRequestConfig,
      )

      const newToken: string = data.accessToken
      const expiresAt = Date.now() + (data.expiresIn ?? 0) * 1000
      void expiresAt // 추후 useAuthStore 확장 시 사용

      if (data.reuseDetected === true) {
        useAuthStore.getState().clearSession()
        const reuseErr = new ApiError(
          401,
          'AUTH_REFRESH_REUSE_DETECTED',
          'Refresh token reuse detected',
        )
        processQueue(reuseErr, null)
        return Promise.reject(reuseErr)
      }

      useAuthStore.getState().setAccessToken(newToken)
      processQueue(null, newToken)

      originalRequest.headers = originalRequest.headers ?? {}
      originalRequest.headers.Authorization = `Bearer ${newToken}`
      return apiClient(originalRequest)
    } catch (err) {
      processQueue(err, null)
      useAuthStore.getState().clearSession()
      if (typeof window !== 'undefined') {
        window.location.href = '/login'
      }
      return Promise.reject(parseProblemDetail(err))
    } finally {
      isRefreshing = false
    }
  },
)
