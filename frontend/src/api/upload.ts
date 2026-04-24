import { apiClient } from './client'
import type { TrashCategory, Upload } from '@/types'

export interface UploadCreateResponse {
  uploadId: string
  userCategory: TrashCategory
  aiCategory: TrashCategory | null
  aiConfidence: number | null
  finalCategory: TrashCategory
  reviewStatus: 'accepted' | 'needs_review' | 'rejected'
  pointsEarned: number
  totalPoints: number
  createdAt: string
  message: string
}

export interface MyUploadsResponse {
  totalCount: number
  page: number
  size: number
  hasNext: boolean
  uploads: Upload[]
}

export const uploadApi = {
  upload: (formData: FormData) =>
    apiClient.post<UploadCreateResponse>('/uploads', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    }),

  getMyUploads: (params?: { page?: number; size?: number }) =>
    apiClient.get<MyUploadsResponse>('/uploads/me', { params }),
}
