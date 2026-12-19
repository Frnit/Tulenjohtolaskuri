$ErrorActionPreference = 'Stop'
$env:CAP_TELEMETRY_DISABLED = '1'
pnpm exec cap open android
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
