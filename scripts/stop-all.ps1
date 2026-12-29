<#
  Detiene los servicios Java de este proyecto (no toca el Ollama del usuario en :11434).
  Para detener tambien el Ollama CPU del puerto 11435 usa  -IncludeOllama.
#>
param([switch]$IncludeOllama)
$root = Split-Path -Parent $PSScriptRoot   # solo se detienen los servicios arrancados desde esta carpeta
Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
  Where-Object { $_.CommandLine -and $_.CommandLine.Contains($root) -and $_.CommandLine -match '(agent-(visual|investigator|auditor)|app-core)-1\.0\.0-SNAPSHOT\.jar' } |
  ForEach-Object { Write-Host "Deteniendo PID $($_.ProcessId)"; Stop-Process -Id $_.ProcessId -Force }
if ($IncludeOllama) {
  Get-CimInstance Win32_Process -Filter "Name='ollama.exe'" | Where-Object { $_.CommandLine -match 'serve' } | ForEach-Object {
    $port = (Get-NetTCPConnection -OwningProcess $_.ProcessId -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1).LocalPort
    if ($port -eq 11435) { Write-Host "Deteniendo Ollama CPU (PID $($_.ProcessId))"; Stop-Process -Id $_.ProcessId -Force }
  }
}
