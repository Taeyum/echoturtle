const REFRESH_COOKIE_NAME = 'REFRESH_TOKEN'
const REFRESH_COOKIE_VALUE = 'stub-refresh-token'
const REFRESH_COOKIE_PATH = '/api/v1/auth/token/refresh'
const REFRESH_COOKIE_HEADER = `${REFRESH_COOKIE_NAME}=${REFRESH_COOKIE_VALUE}; Path=${REFRESH_COOKIE_PATH}; HttpOnly; SameSite=Strict; Max-Age=1209600`

const MOCK_AUTH_SESSION = {
  userId: 'user-cypress',
  user: {
    id: 'user-cypress',
    accountState: 'REGISTERED',
    role: 'USER',
    email: 'cypress@example.com',
    guestId: null,
    promotedAt: null,
    nickname: 'Cypress',
  },
  profile: {
    nickname: 'Cypress',
    provider: 'KAKAO',
  },
  accessToken: 'stub-access-token',
  refreshToken: REFRESH_COOKIE_VALUE,
  tokenType: 'Bearer',
  expiresIn: 3600,
  isNewUser: false,
  signupStatus: 'ACTIVE',
  requiredActions: [],
  invalidateGuestSession: false,
}

declare global {
  namespace Cypress {
    interface Chainable {
      loginViaOAuth(provider?: 'kakao' | 'google'): Chainable<void>
    }
  }
}

Cypress.Commands.add('loginViaOAuth', (provider = 'kakao') => {
  cy.intercept('POST', `/api/v1/auth/oauth/${provider}/callback`, {
    statusCode: 200,
    headers: {
      'set-cookie': REFRESH_COOKIE_HEADER,
    },
    body: MOCK_AUTH_SESSION,
  }).as('oauthCallback')

  cy.fixture('oauth-callback.json').then((fixture) => {
    cy.visit('/login')

    cy.window().then((win) => {
      const body = {
        ...fixture,
        redirectUri: `${win.location.origin}/login`,
      }

      return win.fetch(`/api/v1/auth/oauth/${provider}/callback`, {
        method: 'POST',
        credentials: 'include',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(body),
      })
    }).then((response) => {
      expect(response.status).to.eq(200)
    })
  })

  cy.setCookie(REFRESH_COOKIE_NAME, REFRESH_COOKIE_VALUE, {
    path: REFRESH_COOKIE_PATH,
    httpOnly: true,
    sameSite: 'strict',
  })
})

export {
  MOCK_AUTH_SESSION,
  REFRESH_COOKIE_HEADER,
  REFRESH_COOKIE_NAME,
  REFRESH_COOKIE_PATH,
  REFRESH_COOKIE_VALUE,
}

export {}
