export type OAuthProvider = 'kakao' | 'google'

const STATE_PREFIX = 'oauth_state:'

function createNonce(): string {
  if (crypto.randomUUID) {
    return crypto.randomUUID()
  }

  const bytes = new Uint8Array(16)
  crypto.getRandomValues(bytes)
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
}

export function createOAuthState(provider: OAuthProvider): string {
  const nonce = createNonce()
  sessionStorage.setItem(`${STATE_PREFIX}${nonce}`, provider)
  return `${provider}:${nonce}`
}

export function consumeOAuthState(state: string | null): OAuthProvider | null {
  if (!state) return null

  const [provider, nonce] = state.split(':')
  if ((provider !== 'kakao' && provider !== 'google') || !nonce) return null

  const storedProvider = sessionStorage.getItem(`${STATE_PREFIX}${nonce}`)
  sessionStorage.removeItem(`${STATE_PREFIX}${nonce}`)

  return storedProvider === provider ? provider : null
}
