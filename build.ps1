$ErrorActionPreference = 'Stop'
$frontend = Join-Path $PSScriptRoot 'frontend'
$backend = Join-Path $PSScriptRoot 'backend'
Push-Location -LiteralPath $frontend
try {
    if (!(Test-Path -LiteralPath (Join-Path $frontend 'node_modules/.bin/vite.cmd'))) {
        & npm.cmd ci --no-fund
        if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' }
    }
    & npm.cmd run build
    if ($LASTEXITCODE -ne 0) { throw 'UI build failed.' }
} finally { Pop-Location }
Push-Location -LiteralPath $backend
try {
    & mvn.cmd package
    if ($LASTEXITCODE -ne 0) { throw 'Backend build or tests failed.' }
    Write-Host "Ready: $(Join-Path $backend 'target/hoops-arena.jar')"
} finally { Pop-Location }
