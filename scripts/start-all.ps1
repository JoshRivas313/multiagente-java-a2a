<#
  Arranca todo el sistema en local (Windows / PowerShell):
    1. Ollama en CPU en el puerto 11435 (si no esta ya levantado)
    2. agent-visual (8081), agent-investigator (8082), agent-auditor (8083)
    3. app-core (8080) -> http://127.0.0.1:8080

  Requisitos: haber ejecutado antes  mvn -DskipTests package   y tener el modelo  gemma4:e2b  en Ollama.
  Uso:  powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 [-Model gemma4:e2b] [-SkipOllama]
#>
param(
  [string]$Model = 'gemma4:e2b',
  [int]$OllamaPort = 11435,
  [switch]$SkipOllama,
  [switch]$SkipWarmup,
  [switch]$Legacy
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$logs = Join-Path $root 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null

function Test-Url($url) { try { Invoke-RestMethod -Uri $url -TimeoutSec 2 | Out-Null; return $true } catch { return $false } }

if (-not $SkipOllama) {
  if (-not (Test-Url "http://127.0.0.1:$OllamaPort/api/version")) {
    Write-Host "Iniciando Ollama (CPU) en el puerto $OllamaPort ..."
    # En algunos equipos el backend CUDA de Ollama falla; se fuerza CPU para una demo reproducible.
    $env:CUDA_VISIBLE_DEVICES = '-1'; $env:OLLAMA_LLM_LIBRARY = 'cpu'; $env:OLLAMA_NUM_GPU = '0'
    $env:OLLAMA_HOST = "127.0.0.1:$OllamaPort"; $env:OLLAMA_CONTEXT_LENGTH = '8192'; $env:OLLAMA_KEEP_ALIVE = '30m'
    Start-Process -FilePath (Get-Command ollama).Source -ArgumentList 'serve' -WindowStyle Hidden `
      -RedirectStandardOutput (Join-Path $logs 'ollama.out.log') -RedirectStandardError (Join-Path $logs 'ollama.err.log')
    for ($i = 0; $i -lt 30 -and -not (Test-Url "http://127.0.0.1:$OllamaPort/api/version"); $i++) { Start-Sleep 1 }
  }
  Write-Host "Ollama listo en :$OllamaPort"
  if (-not $SkipWarmup) {
    # Calentamiento: la primera llamada tras arrancar carga el modelo (13-19 s). Se hace aqui, no durante la demostracion.
    Write-Host "Calentando el modelo $Model (carga en memoria; se mantiene 30 min) ..."
    try {
      $body = @{ model = $Model; stream = $false; think = $false; keep_alive = '30m'; messages = @(@{ role = 'user'; content = 'Responde solo: ok' }); options = @{ num_predict = 4 } } | ConvertTo-Json -Depth 5
      $t = Get-Date
      Invoke-RestMethod -Uri "http://127.0.0.1:$OllamaPort/api/chat" -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 180 | Out-Null
      Write-Host ("Modelo caliente ({0:n1} s)" -f ((Get-Date) - $t).TotalSeconds)
    } catch { Write-Host "No se pudo calentar el modelo: $($_.Exception.Message)" -ForegroundColor Yellow }
  }
}

$env:OLLAMA_BASE_URL = "http://127.0.0.1:$OllamaPort"
$env:OLLAMA_MODEL = $Model

# Topologia por defecto: Rastro Core (extraccion e investigacion integradas) + Argos como agente A2A independiente.
# -Legacy reproduce la arquitectura original: Lumen y Nexo como servicios A2A aparte (Core los llama por la red).
$services = @(
  @{ Name = 'agent-auditor'; Port = 8083; Health = 'http://127.0.0.1:8083/.well-known/agent-card.json' },
  @{ Name = 'app-core';      Port = 8080; Health = 'http://127.0.0.1:8080/api/agents' }
)
if ($Legacy) {
  $env:INVESTIGATION_LOCAL_AGENTS = 'false'
  $env:INVESTIGATION_SOURCES = 'basicas'
  $services = @(
    @{ Name = 'agent-visual';       Port = 8081; Health = 'http://127.0.0.1:8081/.well-known/agent-card.json' },
    @{ Name = 'agent-investigator'; Port = 8082; Health = 'http://127.0.0.1:8082/.well-known/agent-card.json' }
  ) + $services
}
foreach ($s in $services) {
  if (Test-Url $s.Health) { Write-Host "$($s.Name) ya esta en ejecucion"; continue }
  $jar = Join-Path $root "$($s.Name)\target\quarkus-app\quarkus-run.jar"
  if (-not (Test-Path $jar)) { throw "Falta $jar. Ejecuta primero: mvn -DskipTests package" }
  Write-Host "Iniciando $($s.Name) ..."
  Start-Process -FilePath 'java' -ArgumentList @('-jar', $jar) -WorkingDirectory $root -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $logs "$($s.Name).out.log") -RedirectStandardError (Join-Path $logs "$($s.Name).err.log")
  for ($i = 0; $i -lt 60 -and -not (Test-Url $s.Health); $i++) { Start-Sleep 1 }
  if (-not (Test-Url $s.Health)) { throw "$($s.Name) no respondio. Revisa logs\$($s.Name).err.log" }
}
Write-Host ''
Write-Host 'Todo listo -> http://127.0.0.1:8080' -ForegroundColor Green
