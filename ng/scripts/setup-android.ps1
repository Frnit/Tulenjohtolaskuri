param(
    [switch]$Licenses
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$toolRoot = if ($env:TJL_ANDROID_TOOLS) { $env:TJL_ANDROID_TOOLS } else { 'F:\AI\Git\android-tools' }
$sdkRoot = Join-Path $toolRoot 'sdk'
$javaHome = Join-Path $toolRoot 'jdk21\jdk-21.0.13.1+2'
$cmdlineBin = Join-Path $sdkRoot 'cmdline-tools\latest\bin'
$androidCli = Join-Path $cmdlineBin 'android.exe'
$platformTools = Join-Path $sdkRoot 'platform-tools'
$userHome = Join-Path $toolRoot 'user-home'
$gradleHome = Join-Path $toolRoot 'gradle-home'

foreach ($path in @($sdkRoot, $javaHome, $cmdlineBin, $androidCli)) {
    if (-not (Test-Path -LiteralPath $path)) { throw "Missing local Android tool path: $path" }
}

$env:JAVA_HOME = $javaHome
$env:ANDROID_SDK_ROOT = $sdkRoot
$env:ANDROID_HOME = $sdkRoot
$env:ANDROID_USER_HOME = $userHome
$env:ANDROID_CLI_HOME = $userHome
$env:GRADLE_USER_HOME = $gradleHome
$env:PATH = "$javaHome\bin;$cmdlineBin;$platformTools;$env:PATH"

Write-Output "JAVA_HOME=$env:JAVA_HOME"
Write-Output "ANDROID_SDK_ROOT=$env:ANDROID_SDK_ROOT"
$javaExe = Join-Path $javaHome 'bin\java.exe'
& cmd.exe /c "`"$javaExe`" -version 2>&1" | Select-Object -First 3
& $androidCli --no-metrics --version

if ($Licenses) {
    Write-Output 'Starting the interactive Android SDK package install. Review and answer every Google license prompt manually; this script never supplies answers.'
    & $androidCli --no-metrics sdk install 'platform-tools' 'platforms;android-37.0' 'build-tools;36.0.0'
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
else {
    Write-Output ''
    Write-Output 'No SDK licenses were accepted or installed by this script.'
    Write-Output 'After reviewing Google terms, rerun with -Licenses and complete the prompt manually.'
    Write-Output 'Then run pnpm cap:sync and pnpm android:build from the checked-in project.'
}
