function normalizeInternalPath(pathname: string, suffix: string) {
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
