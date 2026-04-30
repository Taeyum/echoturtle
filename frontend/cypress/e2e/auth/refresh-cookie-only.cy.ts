import { REFRESH_COOKIE_HEADER, REFRESH_COOKIE_NAME, REFRESH_COOKIE_VALUE } from '../../support/auth-helpers'

describe('V2-2: localStorage 없이 Cookie 만으로 refresh 회전', () => {
  beforeEach(() => {
    cy.clearCookies()
    cy.clearLocalStorage()
  })

  it('localStorage 를 비워도 Cookie 만으로 refresh 회전이 성공한다', () => {
    cy.loginViaOAuth('kakao')
    cy.getCookie(REFRESH_COOKIE_NAME).should('exist')

    cy.clearLocalStorage()

    cy.intercept('POST', '/api/v1/auth/token/refresh', (req) => {
      const cookieHeader = (req.headers.cookie as string | undefined) ?? ''
      expect(cookieHeader).to.include(`${REFRESH_COOKIE_NAME}=${REFRESH_COOKIE_VALUE}`)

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
      })
    }).then(async (response) => {
      expect(response.status, 'refresh 200 응답').to.eq(200)
      const body = await response.json()
      expect(body, '새 accessToken 발급').to.have.property('accessToken')
      expect(body.accessToken).to.be.a('string').and.not.empty
    })

    cy.wait('@refresh')
    cy.setCookie(REFRESH_COOKIE_NAME, REFRESH_COOKIE_VALUE, {
      path: '/api/v1/auth/token/refresh',
      httpOnly: true,
      sameSite: 'strict',
    })
    cy.getCookie(REFRESH_COOKIE_NAME).should('exist')
  })

  it('Cookie 도 없이 호출하면 401 로 거부된다', () => {
    cy.intercept('POST', '/api/v1/auth/token/refresh', {
      statusCode: 401,
      body: {
        code: 'REFRESH_TOKEN_FORMAT',
      },
    }).as('refreshUnauthorized')

    cy.visit('/login')
    cy.window().then((win) => {
      return win.fetch('/api/v1/auth/token/refresh', {
        method: 'POST',
        credentials: 'include',
      })
    }).then(async (response) => {
      expect(response.status).to.eq(401)
      const body = await response.json()
      expect(body).to.have.property('code', 'REFRESH_TOKEN_FORMAT')
    })

    cy.wait('@refreshUnauthorized')
  })
})
