import { useEffect, useState } from 'react'
import { ApiRequestError } from '@/api/client'
import { getIntegrationStatus, type IntegrationStatus } from '@/api/integration'
import { useAuth } from '@/auth/AuthContext'
import { ROLE_CONFIG } from '@/auth/roles'
import { Loading } from './Screens'

/** Browser local time as YYYY-MM-DD HH:mm:ss (docs/design/US-004). */
function formatTime(iso: string): string {
  const date = new Date(iso)
  const two = (n: number) => String(n).padStart(2, '0')
  return (
    `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())} ` +
    `${two(date.getHours())}:${two(date.getMinutes())}:${two(date.getSeconds())}`
  )
}

type View = { kind: 'loading' } | { kind: 'ready'; sources: IntegrationStatus[] } | { kind: 'error'; message: string }

function SourceCard({ source }: { source: IntegrationStatus }) {
  return (
    <section className="card adapter-card">
      <h2 className="mono" data-testid="adapter-source">
        {source.sourceId}
      </h2>
      <dl className="adapter-stats">
        <div>
          <dt className="label">Events received</dt>
          <dd className="adapter-count" data-testid="adapter-event-count">
            {source.eventCount}
          </dd>
        </div>
        <div>
          <dt className="label">Last received</dt>
          <dd data-testid="adapter-last-received">
            {source.lastReceivedAt ? (
              <time className="mono" dateTime={source.lastReceivedAt}>
                {formatTime(source.lastReceivedAt)}
              </time>
            ) : (
              <span className="muted">No events received yet</span>
            )}
          </dd>
        </div>
      </dl>
    </section>
  )
}

export default function IntegrationAdapterPage() {
  const { request } = useAuth()
  const [view, setView] = useState<View>({ kind: 'loading' })

  useEffect(() => {
    let cancelled = false
    getIntegrationStatus(request)
      .then((sources) => !cancelled && setView({ kind: 'ready', sources }))
      .catch((error: unknown) => {
        if (!cancelled) {
          setView({ kind: 'error', message: error instanceof ApiRequestError ? error.message : 'Something went wrong. Try again.' })
        }
      })
    return () => {
      cancelled = true
    }
  }, [request])

  return (
    <div data-testid="screen-admin">
      <div className="eyebrow">{ROLE_CONFIG.SYSTEM_ADMIN.label}</div>
      <h1>Integration adapter</h1>
      {view.kind === 'loading' && <Loading />}
      {view.kind === 'error' && (
        <div className="banner" role="alert">
          <b>Error:</b> {view.message}
        </div>
      )}
      {view.kind === 'ready' && view.sources.length === 0 && (
        <section className="card adapter-card" data-testid="adapter-empty">
          No source is configured. Deliveries are rejected until one is set up.
        </section>
      )}
      {view.kind === 'ready' && view.sources.map((source) => <SourceCard key={source.sourceId} source={source} />)}
    </div>
  )
}
