// Story: US-004 (Ingest and Retain Raw Source Event).
// AC 3: the integration adapter screen shows the raw event count and the most recent receipt time.
import { render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import App from '@/App'
import { AuthProvider } from '@/auth/AuthContext'
import { setToken } from '@/auth/session'
import { jsonResponse, mockFetch, type Role } from '@/test/mockApi'

const STATUS = 'GET /api/v1/integration/status'

function renderAdmin(handlers: Parameters<typeof mockFetch>[0], role: Role = 'SYSTEM_ADMIN') {
  setToken('tok-123')
  const fetchMock = mockFetch({
    'GET /api/v1/auth/me': () => jsonResponse(200, { id: 'u-1', email: 'sam@utility.com', role }),
    ...handlers,
  })
  render(
    <MemoryRouter initialEntries={['/admin']}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>,
  )
  return fetchMock
}

describe('Integration adapter screen', () => {
  beforeEach(() => {
    sessionStorage.clear()
    localStorage.clear()
  })

  it('shows source, event count and last receipt time', async () => {
    const lastReceivedAt = new Date(2026, 11, 28, 14, 3, 25).toISOString()
    renderAdmin({ [STATUS]: () => jsonResponse(200, [{ sourceId: 'SCADA-PILOT', eventCount: 54, lastReceivedAt }]) })

    expect(await screen.findByTestId('adapter-source')).toHaveTextContent('SCADA-PILOT')
    expect(screen.getByTestId('adapter-event-count')).toHaveTextContent('54')
    expect(screen.getByTestId('adapter-last-received')).toHaveTextContent('2026-12-28 14:03:25')
  })

  it('says so when no events have arrived', async () => {
    renderAdmin({ [STATUS]: () => jsonResponse(200, [{ sourceId: 'SCADA-PILOT', eventCount: 0, lastReceivedAt: null }]) })

    expect(await screen.findByTestId('adapter-event-count')).toHaveTextContent('0')
    expect(screen.getByTestId('adapter-last-received')).toHaveTextContent('No events received yet')
  })

  it('says so when no source is configured', async () => {
    renderAdmin({ [STATUS]: () => jsonResponse(200, []) })

    expect(await screen.findByTestId('adapter-empty')).toHaveTextContent('No source is configured')
  })

  it('shows loading, then an error banner when the status call fails', async () => {
    let answer: (response: Response) => void = () => {}
    const pending = new Promise<Response>((resolve) => {
      answer = resolve
    })
    const fetchMock = renderAdmin({ [STATUS]: () => pending })
    await waitFor(() => expect(fetchMock.mock.calls.map(([url]) => String(url))).toContain('/api/v1/integration/status'))

    expect(within(screen.getByTestId('screen-admin')).getByRole('status')).toHaveTextContent('Loading')
    answer(jsonResponse(500))

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Try again.')
  })

  it('denies other roles without calling the status API', async () => {
    const fetchMock = renderAdmin({}, 'OPERATOR')

    expect(await screen.findByTestId('access-denied')).toBeInTheDocument()
    expect(fetchMock.mock.calls.map(([url]) => String(url))).not.toContain('/api/v1/integration/status')
  })
})
