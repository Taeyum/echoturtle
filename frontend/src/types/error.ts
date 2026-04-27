/** RFC 9457 Problem Details — 백엔드 표준 에러 응답 envelope */
export interface ProblemDetail {
  type: string
  title: string
  status: number
  detail?: string
  instance?: string
  code?: string
  errors?: Array<{ field: string; message: string }>
  traceId?: string
}

/** 클라이언트 측에서 호출처가 다루기 좋게 평탄화한 에러 객체 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string | undefined
  readonly fieldErrors: Array<{ field: string; message: string }>
  readonly traceId?: string

  constructor(
    status: number,
    code: string | undefined,
    message: string,
    fieldErrors: Array<{ field: string; message: string }> = [],
    traceId?: string,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
    this.traceId = traceId
  }
}
