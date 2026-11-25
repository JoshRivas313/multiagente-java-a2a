<#
  Prueba de extremo a extremo REAL (sin dobles de prueba): Gemma + 3 agentes A2A + coordinador + SQLite.
  Reproduce el escenario de la demo del DevFest y falla (exit 1) si algo no ocurre.

  Requisitos: sistema levantado con scripts\start-all.ps1
  Uso:  powershell -ExecutionPolicy Bypass -File scripts\e2e-demo.ps1 [-BaseUrl http://127.0.0.1:8080]
  Duracion tipica en CPU con gemma4:e2b: 4-6 minutos.
#>
param([string]$BaseUrl = 'http://127.0.0.1:8080')
$ErrorActionPreference = 'Stop'
$failures = @()
function Check($ok, $what) {
  if ($ok) { Write-Host "  [OK]   $what" -ForegroundColor Green } else { Write-Host "  [FALLO] $what" -ForegroundColor Red; $script:failures += $what }
}
function Api($method, $path, $body) {
  $p = @{ Method = $method; Uri = "$BaseUrl$path"; ContentType = 'application/json' }
  if ($body) { $p.Body = ($body | ConvertTo-Json -Depth 6) }
  Invoke-RestMethod @p
}
function Wait-Run($caseId, $expectedInvestigations) {
  $deadline = (Get-Date).AddMinutes(12)
  while ((Get-Date) -lt $deadline) {
    $inv = Api GET "/api/cases/$caseId/investigations"
    if (@($inv).Count -ge $expectedInvestigations -and @($inv)[-1].status -ne 'RUNNING') { return }
    Start-Sleep 3
  }
  throw 'La investigacion no termino a tiempo'
}

Write-Host '== 1. Descubrimiento A2A (Agent Cards)'
$agents = Api GET '/api/agents'
$agents | ForEach-Object { Write-Host ("   {0,-22} {1} {2}" -f $_.name, $(if ($_.available) { 'disponible' } else { 'NO DISPONIBLE' }), $_.url) }
Check ((@($agents | Where-Object available).Count -eq 3) -and (@($agents | Where-Object { $_.transport -eq 'LOCAL' }).Count -eq 2) -and (($agents | Where-Object { $_.id -eq 'auditor-agent' }).transport -eq 'A2A')) 'Argos publica su Agent Card (A2A) y la extraccion y la investigacion estan disponibles como capacidades internas'

Write-Host '== 2. Caso inicial: SMS bancario'
$case = Api POST '/api/cases' @{ title = 'E2E: SMS bancario sospechoso'; description = 'Prueba automatica de extremo a extremo' }
$caseId = $case.id
$null = Api POST "/api/cases/$caseId/evidences/demo/sms-banco"
$t0 = Get-Date
$null = Api POST "/api/cases/$caseId/investigations?fuentes=basicas"
Wait-Run $caseId 1
$r1 = Api GET "/api/cases/$caseId/report"
Write-Host ("   {0:n0} s -> estado {1}, veredicto {2}, riesgo {3}, rondas {4}" -f ((Get-Date) - $t0).TotalSeconds, $r1.latest.status, $r1.latest.verdict, $r1.latest.overallRisk, $r1.latest.rounds)
Check ($r1.latest.status -eq 'COMPLETED') 'investigacion 1 completada'
Check ($r1.evidences[0].extractionStatus -eq 'EXTRACTED') 'Gemma extrajo la evidencia (capacidad interna de Core)'
$url1 = $r1.findings | Where-Object { $_.claimType -eq 'URL' } | Select-Object -First 1
Check ($null -ne $url1) 'se identifico el enlace del SMS'
Check ($r1.latest.rounds -ge 2) 'el auditor rechazo la primera conclusion y el coordinador reinvestigo'
Check (@($r1.history | Where-Object { $_.claimType -eq 'URL' }).Count -ge 2) 'el historial conserva las versiones de la verificacion del enlace'
Check ($url1.status -eq 'REFUTED') 'con la segunda fuente el enlace queda REFUTED'
Check ($r1.latest.overallRisk -eq 'HIGH') 'riesgo global alto (con limitaciones declaradas)'
Check (@($r1.tasks).Count -ge 5 -and @($r1.tasks | Where-Object { $_.state -ne 'COMPLETED' }).Count -eq 0) 'tareas A2A persistidas y completadas'
Check ($null -ne ($r1.tasks | Where-Object { $_.a2aTaskId })) 'se guardaron los identificadores de tarea A2A'

Write-Host '== 3. Cambio de evidencia: se reemplaza por el comunicado que afirma ser oficial (regla: una sola evidencia por caso)'
$second = $null
try { $second = Api POST "/api/cases/$caseId/evidences/demo/aviso-oficial" } catch { $second = $null }
Check ($null -eq $second) 'una segunda evidencia en el mismo caso es rechazada (409)'
$old = (Api GET "/api/cases/$caseId/evidences")[0]
$null = Api DELETE "/api/cases/$caseId/evidences/$($old.id)"
$null = Api POST "/api/cases/$caseId/evidences/demo/aviso-oficial"
$t1 = Get-Date
$null = Api POST "/api/cases/$caseId/investigations?fuentes=basicas"
Wait-Run $caseId 2
$r2 = Api GET "/api/cases/$caseId/report"
Write-Host ("   {0:n0} s -> estado {1}, veredicto {2}, riesgo {3}, rondas {4}" -f ((Get-Date) - $t1).TotalSeconds, $r2.latest.status, $r2.latest.verdict, $r2.latest.overallRisk, $r2.latest.rounds)
Check ($r2.latest.status -eq 'COMPLETED') 'investigacion 2 completada'
$assertion = $r2.findings | Where-Object { $_.claimType -eq 'OFFICIAL_ASSERTION' } | Select-Object -First 1
Check ($null -ne $assertion -and $assertion.status -eq 'REFUTED') 'la afirmacion "es oficial" queda REFUTED por fuente independiente'
Check (@($r2.changes).Count -ge 1) 'el informe explica que cambio y por que'
$r2.changes | ForEach-Object { Write-Host ("   cambio: " + $_.Substring(0, [Math]::Min(150, $_.Length)) + '...') }

Write-Host '== 4. Trazabilidad SSE / eventos persistidos'
$events = Api GET "/api/cases/$caseId/events/history"
$types = $events | ForEach-Object { $_.type } | Sort-Object -Unique
Check (@($events | Where-Object { $_.correlationId }).Count -gt 10) 'los eventos llevan identificador de correlacion'
foreach ($t in 'A2A_DELEGATION', 'TOOL_CALL', 'TASK_UPDATE', 'FINDING', 'CONTRADICTION', 'REINVESTIGATION_REQUESTED', 'AUDIT_COMPLETED', 'INVESTIGATION_COMPLETED') {
  Check ($types -contains $t) "evento $t registrado"
}

Write-Host '== 5. ReAct: herramientas Java reales elegidas por Gemma'
$calls = @($events | Where-Object { $_.type -eq 'TOOL_CALL' })
$calls | Select-Object -First 8 | ForEach-Object { Write-Host ("   {0,-20} {1,-22} [{2}] {3}" -f $_.agent, $_.payload.tool, $_.payload.origin, $_.payload.observation.Substring(0, [Math]::Min(60, $_.payload.observation.Length))) }
Check ($calls.Count -ge 4) 'se registraron pasos ReAct (accion + observacion) enviados por A2A'
Check (@($calls | Where-Object { $_.agent -eq 'investigator-agent' -and $_.payload.success }).Count -ge 2) 'el investigador ejecuto herramientas Java reales con observacion'
Check (@($calls | Where-Object { $_.agent -eq 'auditor-agent' }).Count -ge 2) 'el auditor ejecuto comprobaciones reales'
Check (@($calls | Where-Object { $_.payload.origin -eq 'MODEL' }).Count -ge 1) 'al menos una accion fue decidida por Gemma (origen MODEL)'
$guard = @($calls | Where-Object { $_.payload.origin -eq 'GUARD' }).Count
Write-Host ("   pasos decididos por Gemma: {0}; completados por Java (GUARD): {1}" -f (@($calls | Where-Object { $_.payload.origin -eq 'MODEL' }).Count), $guard)

Write-Host ''
if ($failures.Count -eq 0) { Write-Host "E2E OK -> $BaseUrl/#/case/$caseId" -ForegroundColor Green; exit 0 }
Write-Host ("E2E con {0} fallo(s)" -f $failures.Count) -ForegroundColor Red; exit 1
