describe('V2-1: OAuth callback 응답 Set-Cookie 부착', () => {
  beforeEach(() => {
    cy.clearCookies()
    cy.clearLocalStorage()
  })

  it('OAuth callback 응답에 REFRESH_TOKEN 쿠키가 표준 속성으로 부착된다', () => {
    cy.loginViaOAuth('kakao')

    cy.wait('@oauthCallback').then((interception) => {
      const setCookieRaw = interception.response?.headers['set-cookie']
      expect(setCookieRaw, 'Set-Cookie 헤더 존재').to.exist

      const setCookieList = Array.isArray(setCookieRaw) ? setCookieRaw : [setCookieRaw as string]
      const refreshCookie = setCookieList.find((cookie) => cookie.startsWith('REFRESH_TOKEN='))

      expect(refreshCookie, 'REFRESH_TOKEN cookie 부착').to.exist
      expect(refreshCookie).to.include('Path=/api/v1/auth/token/refresh')
      expect(refreshCookie).to.include('HttpOnly')
      expect(refreshCookie).to.include('SameSite=Strict')
      expect(refreshCookie).to.match(/Max-Age=\d+/)
    })
  })

  it('브라우저 cookie jar 에 REFRESH_TOKEN 이 HttpOnly 로 저장된다', () => {
    cy.loginViaOAuth('kakao')

    cy.getCookie('REFRESH_TOKEN').should('exist').and((cookie) => {
      expect(cookie).to.have.property('httpOnly', true)
      expect(cookie).to.have.property('sameSite', 'strict')
      expect(cookie).to.have.property('path', '/api/v1/auth/token/refresh')
    })
  })
})
