import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

describe('Vitest smoke', () => {
  it('환경이 정상 부팅된다', () => {
    expect(1 + 1).toBe(2)
  })

  it('@testing-library/react 가 동작한다', () => {
    render(<div data-testid="hello">hello</div>)
    expect(screen.getByTestId('hello')).toHaveTextContent('hello')
  })
})
