import type { PagedResponse } from '@/types'

/** Spring 표준 페이지 응답 (raw, 백엔드 envelope) */
export interface PageResponse<T> {
  content: T[]
  page: {
    number: number    // 0-based
    size: number
    totalElements: number
    totalPages: number
  }
}

/** 백엔드 페이지 envelope 을 프런트엔드 평탄 구조로 변환 */
export const toPagedResponse = <T>(res: PageResponse<T>): PagedResponse<T> => ({
  items: res.content,
  totalCount: res.page.totalElements,
  page: res.page.number,
  size: res.page.size,
  hasNext: res.page.number + 1 < res.page.totalPages,
})
