import { ROUTES, buildRoute } from '@/constants/routes'

function normalizeInternalPath(pathname: string, suffix: string) {
  if (pathname === ROUTES.RECORD_LIST) {
    return `${ROUTES.RAID}${suffix}`
  }

  const userRecordMatch = pathname.match(/^\/record\/user\/([^/?#]+)$/)
  if (userRecordMatch) {
    return buildRoute.raidDetail(userRecordMatch[1])
  }

  const recordMatch = pathname.match(/^\/record\/([^/?#]+)$/)
  if (recordMatch) {
    return buildRoute.raidDetail(recordMatch[1])
  }

  return `${pathname}${suffix}`
}

export function normalizeNotificationLink(linkUrl: string | null | undefined) {
  if (!linkUrl) return null

  try {
    const url = new URL(linkUrl, window.location.origin)
    if (url.origin !== window.location.origin) return linkUrl
    return normalizeInternalPath(url.pathname, `${url.search}${url.hash}`)
  } catch {
    return linkUrl
  }
}
