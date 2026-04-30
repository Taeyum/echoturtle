import { REFRESH_COOKIE_HEADER, REFRESH_COOKIE_NAME, REFRESH_COOKIE_VALUE } from '../../support/auth-helpers'

describe('V2-4: Cookie path 정합', () => {
  beforeEach(() => {
    cy.clearCookies()
    cy.clearLocalStorage()
  })

  it('Refresh path 외 endpoint 호출 시 REFRESH_TOKEN 쿠키가 첨부되지 않는다', () => {
    cy.loginViaOAuth('kakao')
    cy.getCookie(REFRESH_COOKIE_NAME).should('exist')

    cy.intercept('GET', '/api/v1/users/me').as('userMe')

    cy.window().then((win) => {
      return win.fetch('/api/v1/users/me', {
        method: 'GET',
        credentials: 'include',
      })
    })

    cy.wait('@userMe').then((interception) => {
      const cookieHeader = (interception.request.headers.cookie as string | undefined) ?? ''
      expect(cookieHeader, '/users/me 요청에 REFRESH_TOKEN 미부착').to.not.include('REFRESH_TOKEN=')
    })
  })

  it('Refresh path 호출 시에는 REFRESH_TOKEN 이 자동 첨부된다', () => {
    cy.loginViaOAuth('kakao')

    cy.intercept('POST', '/api/v1/auth/token/refresh', (req) => {
      req.reply({
        statusCode: 200,
        headers: {
          'set-cookie': REFRESH_COOKIE_HEADER,
        },
        body: {
          accessToken: 'new-access-token',
          refreshToken: REFRESH_COOKIE_VALUE,
          tokenType: 'Bearer',
          expiresIn: 3600,
          reuseDetected: false,
          invalidateGuestSession: false,
        },
      })
    }).as('refresh')

    cy.window().then((win) => {
      return win.fetch('/api/v1/auth/token/refresh', {
        method: 'POST',
        credentials: 'include',
        headers: {
          'Content-Type': 'application/json',
        },
      })
    })

    cy.wait('@refresh').then((interception) => {
      const cookieHeader = (interception.request.headers.cookie as string | undefined) ?? ''
      expect(cookieHeader, '/auth/token/refresh 요청에 REFRESH_TOKEN 부착').to.include('REFRESH_TOKEN=')
    })
  })
})
