import { createOAuthState, type OAuthProvider } from './oauthState'

const OAUTH_REDIRECT_PATH = '/login'

const OAUTH_CLIENT_IDS: Record<OAuthProvider, string> = {
  kakao: import.meta.env.VITE_KAKAO_CLIENT_ID || '',
  google: import.meta.env.VITE_GOOGLE_CLIENT_ID || '',
}

export function getOAuthRedirectUri(): string {
  return `${window.location.origin}${OAUTH_REDIRECT_PATH}`
}

export function buildOAuthUrl(provider: OAuthProvider): string {
  const state = createOAuthState(provider)
  const redirectUri = getOAuthRedirectUri()

  if (provider === 'kakao') {
    const params = new URLSearchParams({
      client_id: OAUTH_CLIENT_IDS.kakao,
      redirect_uri: redirectUri,
      response_type: 'code',
      state,
    })

    return `https://kauth.kakao.com/oauth/authorize?${params.toString()}`
  }

  const params = new URLSearchParams({
    client_id: OAUTH_CLIENT_IDS.google,
    redirect_uri: redirectUri,
    response_type: 'code',
    scope: 'openid email profile',
    state,
  })

  return `https://accounts.google.com/o/oauth2/v2/auth?${params.toString()}`
}
