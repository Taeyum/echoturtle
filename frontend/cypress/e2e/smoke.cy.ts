describe('Cypress smoke', () => {
  it('메인 페이지가 200 으로 응답한다', () => {
    cy.request('/').its('status').should('eq', 200)
  })

  it('SPA 라우터가 마운트된다', () => {
    cy.visit('/')
    cy.get('body').should('not.be.empty')
  })
})
