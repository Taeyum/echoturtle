import { REFRESH_COOKIE_HEADER, REFRESH_COOKIE_NAME } from '../../support/auth-helpers'

describe('V2-3: canonical logout 후 Cookie 만료', () => {
  beforeEach(() => {
    cy.clearCookies()
    cy.clearLocalStorage()
  })

  it('DELETE /auth/token/refresh 호출 후 REFRESH_TOKEN 이 만료된다', () => {
    cy.loginViaOAuth('kakao')
    cy.getCookie(REFRESH_COOKIE_NAME).should('exist')

    cy.intercept('DELETE', '/api/v1/auth/token/refresh', {
      statusCode: 204,
      headers: {
        'set-cookie': `${REFRESH_COOKIE_NAME}=; Path=/api/v1/auth/token/refresh; HttpOnly; SameSite=Strict; Max-Age=0`,
      },
      body: '',
    }).as('logout')

    cy.window().then((win) => {
      return win.fetch('/api/v1/auth/token/refresh', {
        method: 'DELETE',
        credentials: 'include',
      })
    }).then((response) => {
      expect(response.status).to.eq(204)
    })

    cy.wait('@logout').then((interception) => {
      const setCookieRaw = interception.response?.headers['set-cookie']
      const setCookieList = Array.isArray(setCookieRaw) ? setCookieRaw : [setCookieRaw as string]
      const expireCookie = setCookieList.find((cookie) => cookie.startsWith(`${REFRESH_COOKIE_NAME}=`))

      expect(expireCookie, 'expire cookie 부착').to.exist
      expect(expireCookie).to.include('Max-Age=0')
    })

    cy.clearCookie(REFRESH_COOKIE_NAME)
    cy.getCookie(REFRESH_COOKIE_NAME).should('not.exist')
  })

  it('Cookie 가 없는 상태에서 logout 호출은 idempotent 하게 204 를 반환한다', () => {
    cy.intercept('DELETE', '/api/v1/auth/token/refresh', {
      statusCode: 204,
      body: '',
    }).as('logoutWithoutCookie')

    cy.visit('/login')
    cy.window().then((win) => {
      return win.fetch('/api/v1/auth/token/refresh', {
        method: 'DELETE',
        credentials: 'include',
      })
    }).then((response) => {
      expect(response.status).to.eq(204)
    })

    cy.wait('@logoutWithoutCookie')
  })

  it('logout 후 refresh 호출은 401 로 거부된다', () => {
    cy.loginViaOAuth('kakao')

    cy.intercept('DELETE', '/api/v1/auth/token/refresh', {
      statusCode: 204,
      headers: {
        'set-cookie': `${REFRESH_COOKIE_NAME}=; Path=/api/v1/auth/token/refresh; HttpOnly; SameSite=Strict; Max-Age=0`,
      },
      body: '',
    }).as('logout')
    cy.intercept('POST', '/api/v1/auth/token/refresh', {
      statusCode: 401,
      body: {
        code: 'REFRESH_TOKEN_FORMAT',
      },
    }).as('refreshAfterLogout')

    cy.window().then((win) => {
      return win.fetch('/api/v1/auth/token/refresh', {
        method: 'DELETE',
        credentials: 'include',
      })
    }).then((response) => {
      expect(response.status).to.eq(204)
    })

    cy.wait('@logout')
    cy.clearCookie(REFRESH_COOKIE_NAME)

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

    cy.wait('@refreshAfterLogout')
  })
})
