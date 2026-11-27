param([ValidateRange(1,65535)][int]$Port = $(if($env:PORT){[int]$env:PORT}else{18666}))
$ErrorActionPreference = 'Stop'
$backend = Join-Path $PSScriptRoot 'backend'
$jar = Join-Path $backend 'target/hoops-arena.jar'
if (!(Test-Path -LiteralPath $jar)) { & (Join-Path $PSScriptRoot 'build.ps1') }
$listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue
if ($listener) {
    $url = "http://127.0.0.1:$Port"
    try { $html = (Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 -Uri $url).Content } catch { $html = '' }
    if ($html -match '<title>HOOPS' -and $html -match '/assets/') { Write-Host "HOOPS is already running: $url"; return }
    throw "Port $Port is already occupied. Do not stop other projects. Stop this venue's previous instance before reopening its file database."
}
Push-Location -LiteralPath $backend
try {
    Write-Host "HOOPS: http://127.0.0.1:$Port  (Ctrl+C to stop)"
    & java.exe '-Dfile.encoding=UTF-8' '-Duser.timezone=Asia/Shanghai' -jar $jar "--server.port=$Port"
    if ($LASTEXITCODE -ne 0) { throw "The venue exited (code $LASTEXITCODE)." }
} finally { Pop-Location }
