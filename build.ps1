# Build in an ASCII-only directory, including when the checkout path contains Chinese characters.
[CmdletBinding()]
param([switch]$SkipTests)
$ErrorActionPreference = 'Stop'
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
$keyDir = Join-Path $env:LOCALAPPDATA 'EarHeart\signing'
$key = Join-Path $keyDir 'earheart.p12'
$password = Join-Path $keyDir 'storepass.dpapi'
$dest = Join-Path $PSScriptRoot 'EarHeart.apk'
if ((Test-Path -LiteralPath $dest) -and !(Test-Path -LiteralPath $key)) {
    throw 'Restore the original signing key before replacing EarHeart.apk.'
}
$tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath()).TrimEnd('\')
$stage = Join-Path $tempRoot ('earheart-' + [guid]::NewGuid().ToString('N'))
if ($stage -match '[^\x00-\x7F]') { throw 'Please set TEMP to an ASCII-only directory.' }
New-Item -ItemType Directory -Path "$stage\app" | Out-Null
try {
    foreach ($file in @('gradle','gradlew.bat','gradle.properties','settings.gradle')) {
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot $file) -Destination $stage -Recurse
    }
    Copy-Item -LiteralPath "$PSScriptRoot\app\src","$PSScriptRoot\app\build.gradle" -Destination "$stage\app" -Recurse
    $tasks = @('assembleRelease')
    if (!$SkipTests) { $tasks = @('testDebugUnitTest', 'lintDebug') + $tasks }
    & "$stage\gradlew.bat" -p $stage @tasks
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed' }

    # Keep the signing identity outside the sources, protected by Windows for this user.
    if (!(Test-Path -LiteralPath $keyDir)) {
        New-Item -ItemType Directory -Path $keyDir | Out-Null
    }
    if (!(Test-Path -LiteralPath $password)) {
        if (Test-Path -LiteralPath $key) { throw 'Missing signing password. Restore it before rebuilding.' }
        $bytes = New-Object byte[] 32
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        $rng.GetBytes($bytes)
        $rng.Dispose()
        $secret = ConvertTo-SecureString -String ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
        ConvertFrom-SecureString $secret | Set-Content -LiteralPath $password -Encoding ASCII
    } elseif (!(Test-Path -LiteralPath $key)) {
        throw 'Missing signing key. Restore it before rebuilding.'
    }
    $secret = Get-Content -LiteralPath $password | ConvertTo-SecureString
    $env:EARHEART_PASS = [Net.NetworkCredential]::new('', $secret).Password
    if (!(Test-Path -LiteralPath $key)) {
        & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore $key -storetype PKCS12 -alias earheart -keyalg RSA -keysize 3072 -validity 10950 -storepass:env EARHEART_PASS -dname 'CN=EarHeart'
        if ($LASTEXITCODE -ne 0) { throw 'Key generation failed' }
    }
    $apk = "$stage\EarHeart.apk"
    & "$tools\apksigner.bat" sign --ks $key --ks-key-alias earheart --ks-pass env:EARHEART_PASS --out $apk "$stage\app\build\outputs\apk\release\app-release-unsigned.apk"
    if ($LASTEXITCODE -ne 0) { throw 'Signing failed' }
    & "$tools\apksigner.bat" verify --verbose --print-certs $apk
    if ($LASTEXITCODE -ne 0) { throw 'APK signature validation failed' }
    Copy-Item -LiteralPath $apk -Destination $dest -Force
    Get-FileHash -LiteralPath $dest
} finally {
    $env:EARHEART_PASS = $null
    $full = (Resolve-Path -LiteralPath $stage).ProviderPath
    if ([IO.Path]::GetDirectoryName($full) -eq $tempRoot -and [IO.Path]::GetFileName($full) -match '^earheart-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $full -Recurse -Force
    }
}
