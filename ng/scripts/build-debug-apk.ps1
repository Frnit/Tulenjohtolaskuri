$ErrorActionPreference = 'Stop'
$ngRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$setup = Join-Path $ngRoot 'scripts\setup-android.ps1'
& $setup
Push-Location $ngRoot
try {
    if (-not (Test-Path -LiteralPath 'android\gradlew.bat')) {
        throw 'android/gradlew.bat is missing. Complete the interactive SDK setup and run pnpm cap:add first.'
    }
    pnpm cap:sync
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Push-Location android
    try {
        & '.\gradlew.bat' --no-daemon '-Djava.net.preferIPv4Stack=true' ':app:assembleDebug'
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    finally { Pop-Location }
}
finally { Pop-Location }
