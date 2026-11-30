export type ComplianceStatus = 'SATISFIED' | 'VIOLATED' | 'CANNOT_VERIFY'

export interface Bay { id: string; label: string }
export interface Component { id: string; type: string; bayId: string | null; enduranceMinutes: number | null; ratedVoltage: number | null; dalLevel: string | null }
export interface PowerFeed { fromComponentId: string; toComponentId: string }
export interface ManifestPayload { aircraftId: string; profile: string; bays: Bay[]; components: Component[]; powerFeeds: PowerFeed[] }
export interface Finding { nodeIri: string; nodeLabel: string; propertyIri: string; componentType: string; message: string }
export interface RuleEvaluation { ruleCode: string; clauseRef: string; ruleTitle: string; status: ComplianceStatus; findings: Finding[] }
export interface EvaluationReport { profile: string; totalRules: number; satisfiedCount: number; violatedCount: number; cannotVerifyCount: number; inferredClaims: string[]; rules: RuleEvaluation[] }
export interface SessionEvaluationResponse { manifestId: string; manifest: ManifestPayload; report: EvaluationReport }
export interface ComponentPatchRequest { bayId: string | null; enduranceMinutes: number | null; ratedVoltage: number | null; dalLevel: string | null; clearEnduranceMinutes: boolean }
export interface FeedMutationRequest { action: 'ADD' | 'REMOVE'; fromComponentId: string; toComponentId: string }

const api = async <T>(path: string, init?: RequestInit): Promise<T> => {
  const response = await fetch(`/api/v1${path}`, { headers: { 'Content-Type': 'application/json', ...init?.headers }, ...init })
  if (!response.ok) {
    const detail = await response.text()
    throw new Error(detail || `${response.status} ${response.statusText}`)
  }
  return response.json() as Promise<T>
}

export const complianceApi = {
  evaluateDefault: () => api<SessionEvaluationResponse>('/compliance/evaluate', { method: 'POST' }),
  evaluate: (manifestId: string) => api<SessionEvaluationResponse>(`/compliance/evaluate/${encodeURIComponent(manifestId)}`, { method: 'POST' }),
  uploadManifest: (payload: ManifestPayload) => api<SessionEvaluationResponse>('/manifests', { method: 'POST', body: JSON.stringify(payload) }),
  patchComponent: (manifestId: string, componentId: string, patch: ComponentPatchRequest) => api<SessionEvaluationResponse>(`/manifests/${encodeURIComponent(manifestId)}/components/${encodeURIComponent(componentId)}`, { method: 'PATCH', body: JSON.stringify(patch) }),
  mutateFeed: (manifestId: string, mutation: FeedMutationRequest) => api<SessionEvaluationResponse>(`/manifests/${encodeURIComponent(manifestId)}/feeds`, { method: 'POST', body: JSON.stringify(mutation) }),
}
