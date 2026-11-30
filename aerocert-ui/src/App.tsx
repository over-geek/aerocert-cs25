import { useEffect, useMemo, useState, type CSSProperties, type PointerEvent } from 'react'
import { complianceApi, type ComplianceStatus, type Component, type ComponentPatchRequest, type Finding, type ManifestPayload, type RuleEvaluation, type SessionEvaluationResponse } from './api'
import './App.css'

type MainTab = 'schematic' | 'manifest' | 'rdf'
type MatrixTab = 'rules' | 'inferences'

const statusLabel: Record<ComplianceStatus, string> = { SATISFIED: 'SATISFIED', VIOLATED: 'VIOLATED', CANNOT_VERIFY: 'CANNOT VERIFY' }
const classNameForStatus = (status: ComplianceStatus) => status.toLowerCase().replaceAll('_', '-')
const localName = (iri: string) => iri.split(/[#/]/).filter(Boolean).at(-1) ?? iri
const emptyToNull = (value: string) => value.trim() === '' ? null : Number(value)
const componentRole = (type: string) => type === 'Generator' || type === 'Battery' || type === 'PowerSource' ? 0 : type.includes('Bus') ? 1 : 2

function App() {
  const [session, setSession] = useState<SessionEvaluationResponse | null>(null)
  const [mainTab, setMainTab] = useState<MainTab>('schematic')
  const [matrixTab, setMatrixTab] = useState<MatrixTab>('rules')
  const [selectedComponentId, setSelectedComponentId] = useState<string | null>(null)
  const [expandedRule, setExpandedRule] = useState<string | null>(null)
  const [leftWidth, setLeftWidth] = useState(62)
  const [isBusy, setIsBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [jsonText, setJsonText] = useState('')
  const [jsonError, setJsonError] = useState<string | null>(null)
  const [feedFrom, setFeedFrom] = useState('')
  const [feedTo, setFeedTo] = useState('')
  const report = session?.report
  const selectedComponent = session?.manifest.components.find((component) => component.id === selectedComponentId) ?? null
  const focusIds = useMemo(() => new Set(report?.rules.find((rule) => rule.ruleCode === expandedRule)?.findings.map((finding) => localName(finding.nodeIri)) ?? []), [expandedRule, report])

  const applySnapshot = (next: SessionEvaluationResponse) => { setSession(next); setJsonText(JSON.stringify(next.manifest, null, 2)); setError(null) }
  const run = async (action: () => Promise<SessionEvaluationResponse>) => {
    setIsBusy(true); setError(null)
    try { applySnapshot(await action()) } catch (caught) { setError(caught instanceof Error ? caught.message : 'Verification service is unavailable.') } finally { setIsBusy(false) }
  }
  const selectComponent = (id: string) => setSelectedComponentId(id)
  const selectRule = (rule: RuleEvaluation) => { setExpandedRule((current) => current === rule.ruleCode ? null : rule.ruleCode); const first = localName(rule.findings[0]?.nodeIri ?? ''); if (first) setSelectedComponentId(first); setMainTab('schematic') }
  const selectFinding = (rule: RuleEvaluation, finding: Finding) => { setExpandedRule(rule.ruleCode); setSelectedComponentId(localName(finding.nodeIri)); setMainTab('schematic') }
  const resize = (event: PointerEvent<HTMLDivElement>) => {
    event.currentTarget.setPointerCapture(event.pointerId); const workspace = event.currentTarget.parentElement; if (!workspace) return
    const move = (moveEvent: globalThis.PointerEvent) => { const bounds = workspace.getBoundingClientRect(); setLeftWidth(Math.min(76, Math.max(46, ((moveEvent.clientX - bounds.left) / bounds.width) * 100))) }
    const stop = () => { window.removeEventListener('pointermove', move); window.removeEventListener('pointerup', stop) }
    window.addEventListener('pointermove', move); window.addEventListener('pointerup', stop)
  }
  const uploadJson = () => { try { const payload = JSON.parse(jsonText) as ManifestPayload; setJsonError(null); void run(() => complianceApi.uploadManifest(payload)) } catch { setJsonError('The manifest must be valid JSON matching the API payload.') } }
  const startNewManifest = () => { setSession(null); setSelectedComponentId(null); setExpandedRule(null); setJsonText(''); setJsonError(null); setError(null) }
  const saveComponent = (patch: ComponentPatchRequest) => { if (session && selectedComponent) void run(() => complianceApi.patchComponent(session.manifestId, selectedComponent.id, patch)) }
  const mutateFeed = (action: 'ADD' | 'REMOVE', fromComponentId: string, toComponentId: string) => { if (session) void run(() => complianceApi.mutateFeed(session.manifestId, { action, fromComponentId, toComponentId })) }

  return <main className="workbench">
    <header className="command-bar">
      <div className="product-name">AEROCERT <span>CS-25</span></div><i className="command-separator" />
      {session ? <label className="manifest-select"><span>AIRCRAFT</span><select value={session.manifest.aircraftId} disabled aria-label="Aircraft manifest"><option>{session.manifest.aircraftId}</option></select></label> : <span className="no-manifest">NO MANIFEST LOADED</span>}
      <span className="profile-badge">EASA CS-25 SUBPART F</span><span className="manifest-id">{session?.manifestId ?? 'NO SESSION'}</span>
      <div className="command-spacer" />
      {report && <div className="counters"><Counter status="SATISFIED" value={report.satisfiedCount} /><Counter status="VIOLATED" value={report.violatedCount} /><Counter status="CANNOT_VERIFY" value={report.cannotVerifyCount} /></div>}
      <button className="compact-button" onClick={startNewManifest}>NEW / UPLOAD MANIFEST</button>
      <button className="run-button" disabled={!session || isBusy} onClick={() => session && void run(() => complianceApi.evaluate(session.manifestId))}>{isBusy ? 'RUNNING…' : 'RUN VERIFICATION'}</button>
    </header>
    {error && <div className="connection-alert"><b>CONNECTION ALERT</b><span>{error}</span><button onClick={startNewManifest}>EDIT MANIFEST</button></div>}
    {session ? <section className="workspace">
      <section className="dock schematic-dock" style={{ width: `${leftWidth}%` }}>
        <TabBar active={mainTab} onChange={setMainTab} tabs={[['schematic', 'SCHEMATIC & BAYS'], ['manifest', 'MANIFEST JSON'], ['rdf', 'RDF / TURTLE']]} />
        {mainTab === 'schematic' && <Schematic manifest={session.manifest} selectedId={selectedComponentId} focusIds={focusIds} onSelect={selectComponent} />}
        {mainTab === 'manifest' && <ManifestEditor value={jsonText} error={jsonError} busy={isBusy} onChange={setJsonText} onUpload={uploadJson} />}
        {mainTab === 'rdf' && <TurtleView manifest={session.manifest} />}
      </section>
      <div className="splitter" onPointerDown={resize} role="separator" aria-orientation="vertical" aria-label="Resize workbench panes" />
      <aside className="dock right-dock" style={{ width: `${100 - leftWidth}%` }}>
        <section className="verification-zone"><TabBar active={matrixTab} onChange={setMatrixTab} tabs={[['rules', 'COMPLIANCE RULES'], ['inferences', 'OWL INFERENCES']]} />{matrixTab === 'rules' ? <VerificationMatrix report={report} expandedRule={expandedRule} onRule={selectRule} onFinding={selectFinding} /> : <InferenceList claims={report?.inferredClaims ?? []} />}</section>
        <section className="inspector-zone"><Inspector component={selectedComponent} manifest={session.manifest} busy={isBusy} onSave={saveComponent} onFeed={mutateFeed} feedFrom={feedFrom} feedTo={feedTo} setFeedFrom={setFeedFrom} setFeedTo={setFeedTo} /></section>
      </aside>
    </section> : <UploadWorkspace value={jsonText} error={jsonError} busy={isBusy} onChange={setJsonText} onUpload={uploadJson} />}
    <footer className="status-bar"><span>ENGINEERING WORKBENCH</span><span>OWL / RDFS + SHACL</span><span>{session ? `${session.manifest.components.length} COMPONENTS` : 'UPLOAD REQUIRED'}</span><span>{session ? `${session.manifest.powerFeeds.length} POWER FEEDS` : 'NO ACTIVE SESSION'}</span></footer>
  </main>
}

function Counter({ status, value }: { status: ComplianceStatus; value: number }) { return <span className={`counter-tag ${classNameForStatus(status)}`}><b>{value}</b>{statusLabel[status]}</span> }
function TabBar<T extends string>({ active, onChange, tabs }: { active: T; onChange: (value: T) => void; tabs: readonly [T, string][] }) { return <nav className="tab-bar">{tabs.map(([value, label]) => <button key={value} className={active === value ? 'active' : ''} onClick={() => onChange(value)}>{label}</button>)}</nav> }

function Schematic({ manifest, selectedId, focusIds, onSelect }: { manifest: ManifestPayload; selectedId: string | null; focusIds: Set<string>; onSelect: (id: string) => void }) {
  const componentsByBay = new Map(manifest.bays.map((bay) => [bay.id, manifest.components.filter((component) => component.bayId === bay.id)]))
  const unassigned = manifest.components.filter((component) => component.bayId === null || !componentsByBay.has(component.bayId))
  const byRole = (components: Component[]) => [...components].sort((left, right) => componentRole(left.type) - componentRole(right.type) || left.id.localeCompare(right.id))
  const bayGroups = [...manifest.bays.map((bay) => ({ ...bay, components: byRole(componentsByBay.get(bay.id) ?? []), unassigned: false })), ...(unassigned.length ? [{ id: 'UNASSIGNED', label: 'NO INSTALLATION BAY', components: byRole(unassigned), unassigned: true }] : [])]
  let cursor = 0
  const layout = bayGroups.map((bay) => { const rows = Math.max(1, Math.ceil(bay.components.length / 3)); const height = 50 + rows * 122 + 16; const top = cursor; cursor += height + 12; return { ...bay, top, height } })
  const positions: Record<string, { x: number; y: number }> = {}
  for (const bay of layout) bay.components.forEach((component, index) => { positions[component.id] = { x: 28 + (index % 3) * 275, y: bay.top + 43 + Math.floor(index / 3) * 122 } })
  const canvasHeight = Math.max(360, cursor + 10)
  return <div className="schematic-view"><div className="schematic-toolbar"><span>INSTALLATION SCHEMATIC</span><small>SELECT A BLOCK TO EDIT DECLARED EVIDENCE AND POWER PATHS</small><div className="schematic-legend"><i className="port-in" /> INPUT <i className="port-out" /> OUTPUT <i className="attention-dot" /> FINDING</div></div><div className="schematic-scroll"><div className="schematic-canvas" style={{ height: `${canvasHeight}px` }}><svg className="feed-lines" aria-hidden="true"><defs><marker id="feed-arrow" viewBox="0 0 8 8" refX="7" refY="4" markerWidth="6" markerHeight="6" orient="auto"><path d="M0 0L8 4L0 8Z" /></marker></defs>{manifest.powerFeeds.map((feed) => { const source = positions[feed.fromComponentId]; const target = positions[feed.toComponentId]; if (!source || !target) return null; const startX = source.x + 224; const endX = target.x - 5; const startY = source.y + 50; const endY = target.y + 50; const elbowX = startX <= endX ? Math.round((startX + endX) / 2) : Math.max(startX, endX) + 18; return <g key={`${feed.fromComponentId}-${feed.toComponentId}`}><path d={`M${startX} ${startY}H${elbowX}V${endY}H${endX}`} markerEnd="url(#feed-arrow)" /><text x={elbowX + 4} y={Math.min(startY, endY) - 5}>feedsPowerTo</text></g> })}</svg>{layout.map((bay) => <section className={`bay-container ${bay.unassigned ? 'unassigned' : ''}`} key={bay.id} style={{ top: `${bay.top}px`, height: `${bay.height}px` }}><header><span>{bay.unassigned ? 'UNASSIGNED / NO INSTALLATION BAY' : bay.id}</span><b>{bay.unassigned ? 'Components without a declared ac:locatedInBay value' : bay.label}</b><em>{bay.components.length} ELEMENT{bay.components.length === 1 ? '' : 'S'}</em></header></section>)}{manifest.components.map((component) => { const position = positions[component.id]; if (!position) return null; return <ComponentBlock key={component.id} component={component} selected={selectedId === component.id} attention={focusIds.has(component.id)} style={{ '--node-x': `${position.x}px`, '--node-y': `${position.y}px` } as CSSProperties} onSelect={onSelect} /> })}</div></div></div>
}

function ComponentBlock({ component, selected, attention, style, onSelect }: { component: Component; selected: boolean; attention: boolean; style: CSSProperties; onSelect: (id: string) => void }) { return <button className={`component-block ${selected ? 'selected' : ''} ${attention ? 'attention' : ''}`} style={style} onClick={() => onSelect(component.id)}><i className="terminal input" /><i className="terminal output" /><header><strong>{component.id}</strong><span>{component.type}</span><i className={`block-status ${attention ? 'needs-attention' : ''}`} /></header><div className="telemetry"><span>BAY</span><b>{component.bayId ?? 'MISSING'}</b><span>VOLT</span><b>{component.ratedVoltage === null ? 'MISSING' : `${component.ratedVoltage} V`}</b>{component.type === 'Battery' && <><span>ENDURANCE</span><b className={component.enduranceMinutes === null ? 'missing' : ''}>{component.enduranceMinutes === null ? 'MISSING' : `${component.enduranceMinutes} min`}</b></>}</div></button> }

function VerificationMatrix({ report, expandedRule, onRule, onFinding }: { report: SessionEvaluationResponse['report'] | undefined; expandedRule: string | null; onRule: (rule: RuleEvaluation) => void; onFinding: (rule: RuleEvaluation, finding: Finding) => void }) { if (!report) return <Empty detail="Awaiting verification snapshot." />; return <div className="matrix"><div className="matrix-head"><span>STATUS</span><span>RULE / CLAUSE</span><span>FINDINGS</span></div>{report.rules.map((rule) => <section className={`matrix-rule ${classNameForStatus(rule.status)} ${expandedRule === rule.ruleCode ? 'expanded' : ''}`} key={rule.ruleCode}><button className="matrix-row" onClick={() => onRule(rule)}><StatusTag status={rule.status} /><span><b>{rule.ruleCode}</b><small>{rule.clauseRef}</small></span><em>{rule.findings.length || '—'} <i>›</i></em></button>{expandedRule === rule.ruleCode && <div className="matrix-findings">{rule.findings.length ? rule.findings.map((finding, index) => <button key={`${finding.nodeIri}-${index}`} onClick={() => onFinding(rule, finding)}><b>{finding.nodeLabel || localName(finding.nodeIri)}</b><span>{finding.message}</span><small>{localName(finding.propertyIri)}</small></button>) : <p>Rule conforms against the current inferred graph.</p>}</div>}</section>)}</div> }
function StatusTag({ status }: { status: ComplianceStatus }) { return <span className={`status-tag ${classNameForStatus(status)}`}>{statusLabel[status]}</span> }
function InferenceList({ claims }: { claims: string[] }) { return <div className="inference-list">{claims.length ? claims.map((claim, index) => <div key={`${claim}-${index}`}><span>{String(index + 1).padStart(2, '0')}</span>{claim}</div>) : <Empty detail="No additional OWL/RDFS claims were materialized." />}</div> }

function Inspector({ component, manifest, busy, onSave, onFeed, feedFrom, feedTo, setFeedFrom, setFeedTo }: { component: Component | null; manifest: ManifestPayload; busy: boolean; onSave: (patch: ComponentPatchRequest) => void; onFeed: (action: 'ADD' | 'REMOVE', from: string, to: string) => void; feedFrom: string; feedTo: string; setFeedFrom: (value: string) => void; setFeedTo: (value: string) => void }) {
  const [form, setForm] = useState({ bayId: component?.bayId ?? '', endurance: component?.enduranceMinutes?.toString() ?? '', voltage: component?.ratedVoltage?.toString() ?? '', dal: component?.dalLevel ?? '', clearEndurance: false })
  useEffect(() => setForm({ bayId: component?.bayId ?? '', endurance: component?.enduranceMinutes?.toString() ?? '', voltage: component?.ratedVoltage?.toString() ?? '', dal: component?.dalLevel ?? '', clearEndurance: false }), [component])
  if (!component) return <section className="pinned-inspector"><header><span>NODE & FEED INSPECTOR</span><em>PINNED</em></header><Empty detail="Select a schematic block or a verification finding to inspect its declared evidence." /></section>
  const feeds = manifest.powerFeeds.filter((feed) => feed.fromComponentId === component.id || feed.toComponentId === component.id)
  return <section className="pinned-inspector"><header><span>NODE & FEED INSPECTOR</span><em>PINNED</em></header><div className="inspector-title"><b>{component.id}</b><span>{component.type}</span><small>…/aircraft/ac-01#{component.id}</small></div><div className="inspector-body"><div className="form-grid"><label>BAY ASSIGNMENT<select value={form.bayId} onChange={(event) => setForm({ ...form, bayId: event.target.value })}><option value="">Unassigned</option>{manifest.bays.map((bay) => <option key={bay.id} value={bay.id}>{bay.id}</option>)}</select></label><label>ENDURANCE (MIN)<input type="number" value={form.endurance} disabled={form.clearEndurance} onChange={(event) => setForm({ ...form, endurance: event.target.value })} /></label><label>RATED VOLTAGE (V)<input type="number" value={form.voltage} onChange={(event) => setForm({ ...form, voltage: event.target.value })} /></label><label>DAL LEVEL<input value={form.dal} onChange={(event) => setForm({ ...form, dal: event.target.value })} placeholder="Not declared" /></label></div><label className="clear-evidence"><input type="checkbox" checked={form.clearEndurance} onChange={(event) => setForm({ ...form, clearEndurance: event.target.checked })} /> Clear endurance evidence</label><button className="apply-button" disabled={busy} onClick={() => onSave({ bayId: form.bayId || null, enduranceMinutes: form.clearEndurance ? null : emptyToNull(form.endurance), ratedVoltage: emptyToNull(form.voltage), dalLevel: form.dal || null, clearEnduranceMinutes: form.clearEndurance })}>APPLY & RE-EVALUATE</button><div className="feed-section"><div>POWER FEEDS</div>{feeds.map((feed) => <p key={`${feed.fromComponentId}-${feed.toComponentId}`}><span>{feed.fromComponentId} → {feed.toComponentId}</span><button disabled={busy} onClick={() => onFeed('REMOVE', feed.fromComponentId, feed.toComponentId)}>REMOVE</button></p>)}<div className="feed-controls"><select value={feedFrom} onChange={(event) => setFeedFrom(event.target.value)}><option value="">From</option>{manifest.components.map((item) => <option key={item.id} value={item.id}>{item.id}</option>)}</select><span>→</span><select value={feedTo} onChange={(event) => setFeedTo(event.target.value)}><option value="">To</option>{manifest.components.map((item) => <option key={item.id} value={item.id}>{item.id}</option>)}</select><button disabled={busy || !feedFrom || !feedTo} onClick={() => onFeed('ADD', feedFrom, feedTo)}>ADD FEED</button></div></div></div></section>
}

function UploadWorkspace({ value, error, busy, onChange, onUpload }: { value: string; error: string | null; busy: boolean; onChange: (value: string) => void; onUpload: () => void }) {
  const loadFile = (file: File | undefined) => { if (!file) return; void file.text().then(onChange) }
  return <section className="upload-workspace"><div className="upload-panel"><header><span>UPLOAD SUBSYSTEM MANIFEST</span><small>CREATE A NEW, ISOLATED VERIFICATION SESSION</small></header><p>Provide the aircraft subsystem manifest as JSON. It will be submitted to <code>POST /api/v1/manifests</code> and its returned session ID will scope all edits and verification runs.</p><div className="upload-file"><label htmlFor="manifest-file">SELECT .JSON FILE</label><input id="manifest-file" type="file" accept="application/json,.json" onChange={(event) => loadFile(event.target.files?.[0])} /><span>or paste a manifest payload below</span></div><textarea spellCheck="false" value={value} onChange={(event) => onChange(event.target.value)} placeholder={'{\n  "aircraftId": "AC-01",\n  "profile": "EASA-CS25-SUBPART-F",\n  "bays": [],\n  "components": [],\n  "powerFeeds": []\n}'} aria-label="Subsystem manifest JSON" />{error && <div className="upload-error">{error}</div>}<footer><span>NO DEFAULT MANIFEST IS LOADED</span><button className="run-button" disabled={busy || !value.trim()} onClick={onUpload}>{busy ? 'UPLOADING…' : 'UPLOAD & VERIFY'}</button></footer></div></section>
}

function ManifestEditor({ value, error, busy, onChange, onUpload }: { value: string; error: string | null; busy: boolean; onChange: (value: string) => void; onUpload: () => void }) { return <div className="document-editor"><header><span>MANIFEST PAYLOAD</span><small>Creates an isolated evaluation session</small><button className="apply-button" disabled={busy} onClick={onUpload}>UPLOAD & EVALUATE</button></header><textarea spellCheck="false" value={value} onChange={(event) => onChange(event.target.value)} />{error && <p className="document-error">{error}</p>}</div> }
function TurtleView({ manifest }: { manifest: ManifestPayload }) { return <div className="document-editor"><header><span>DERIVED RDF / TURTLE PREVIEW</span><small>Representation of the current manifest</small></header><pre>{toTurtle(manifest)}</pre></div> }
function toTurtle(manifest: ManifestPayload) { const lines = ['@prefix ac: <http://aerocert.aero/cs25/ontology#> .', '@prefix inst: <http://aerocert.aero/cs25/aircraft/ac-01#> .', '']; for (const bay of manifest.bays) lines.push(`inst:${bay.id} a ac:InstallationBay ; rdfs:label "${bay.label}" .`); for (const component of manifest.components) { const properties = [`a ac:${component.type}`, component.bayId ? `ac:locatedInBay inst:${component.bayId}` : '', component.ratedVoltage !== null ? `ac:ratedVoltage ${component.ratedVoltage}` : '', component.enduranceMinutes !== null ? `ac:enduranceMinutes ${component.enduranceMinutes}` : ''].filter(Boolean); lines.push(`inst:${component.id} ${properties.join(' ; ')} .`) } for (const feed of manifest.powerFeeds) lines.push(`inst:${feed.fromComponentId} ac:feedsPowerTo inst:${feed.toComponentId} .`); return lines.join('\n') }
function Empty({ detail }: { detail: string }) { return <div className="empty"><b>NO ACTIVE SELECTION</b><span>{detail}</span></div> }
export default App
