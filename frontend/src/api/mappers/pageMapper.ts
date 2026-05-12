import type { PagedResponse } from '@/types'

/** Spring 표준 페이지 응답 (raw, 백엔드 envelope) */
export interface PageResponse<T> {
  content: T[]
  page?: {
    number: number    // 0-based
    size: number
    totalElements: number
    totalPages: number
  }
  number?: number
  size?: number
  totalElements?: number
  totalPages?: number
}

/** 백엔드 페이지 envelope 을 프런트엔드 평탄 구조로 변환 */
export const toPagedResponse = <T>(res: PageResponse<T>): PagedResponse<T> => {
  const pageNumber = res.page?.number ?? res.number ?? 0
  const pageSize = res.page?.size ?? res.size ?? res.content.length
  const totalElements = res.page?.totalElements ?? res.totalElements ?? res.content.length
  const totalPages = res.page?.totalPages ?? res.totalPages ?? 1

  return {
    items: res.content,
    totalCount: totalElements,
    page: pageNumber,
    size: pageSize,
    hasNext: pageNumber + 1 < totalPages,
  }
}
