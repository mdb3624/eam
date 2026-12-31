import type { AuthedRequest } from './assets'

export interface IntegrationStatus {
  sourceId: string
  eventCount: number
  lastReceivedAt: string | null
}

export function getIntegrationStatus(request: AuthedRequest): Promise<IntegrationStatus[]> {
  return request<IntegrationStatus[]>('/api/v1/integration/status')
}
