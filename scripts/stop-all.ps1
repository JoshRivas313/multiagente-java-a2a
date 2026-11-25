<#
  Detiene los servicios Java de este proyecto (no toca el Ollama del usuario en :11434).
  Para detener tambien el Ollama CPU del puerto 11435 usa  -IncludeOllama.
#>
param([switch]$IncludeOllama)
Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
  Where-Object { $_.CommandLine -match 'devfest-multiagent' -and $_.CommandLine -match '(quarkus-run\.jar|(agent-(visual|investigator|auditor)|app-core)-1\.0\.0-SNAPSHOT\.jar)' } |
  ForEach-Object { Write-Host "Deteniendo PID $($_.ProcessId)"; Stop-Process -Id $_.ProcessId -Force }
if ($IncludeOllama) {
  Get-CimInstance Win32_Process -Filter "Name='ollama.exe'" | Where-Object { $_.CommandLine -match 'serve' } | ForEach-Object {
    $port = (Get-NetTCPConnection -OwningProcess $_.ProcessId -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1).LocalPort
    if ($port -eq 11435) { Write-Host "Deteniendo Ollama CPU (PID $($_.ProcessId))"; Stop-Process -Id $_.ProcessId -Force }
  }
}
