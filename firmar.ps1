# Crea el APK firmado de VicScanner, para instalarlo o pasarlo a otras personas.
#
#   powershell -ExecutionPolicy Bypass -File .\firmar.ps1
#
# La primera vez crea tu clave en Documentos\VicScanner-firma. Guarda una copia de esa carpeta y de la contraseña:
# sin ellas no podrás publicar versiones nuevas que se instalen encima. La clave nunca debe subirse a GitHub.
param([string]$Folder = (Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'VicScanner-firma'))
$ErrorActionPreference = 'Stop'

function Read-Secret([string]$text) {
    $secure = Read-Host $text -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}

# Java 21: el de .jdks o el que trae Android Studio
$java = @(Get-ChildItem (Join-Path $HOME '.jdks') -Directory -Filter 'jbr-21*' -ErrorAction SilentlyContinue | ForEach-Object FullName)
$java += Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
$jdk = $java | Where-Object { Test-Path (Join-Path $_ 'bin\keytool.exe') } | Select-Object -First 1
if (-not $jdk) { throw 'No encuentro Java 21. Instala Android Studio.' }
$keytool = Join-Path $jdk 'bin\keytool.exe'
$key = Join-Path $Folder 'vicscanner.jks'
$oldJava = $env:JAVA_HOME

try {
    $env:JAVA_HOME = $jdk
    if (Test-Path $key) {
        $env:VIC_PASSWORD = Read-Secret 'Contraseña de tu clave'
        & $keytool -list -keystore $key -storepass:env VIC_PASSWORD -alias vicscanner | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'La contraseña no es correcta.' }
    } else {
        Write-Host 'Vas a crear la clave con la que se firma VicScanner.'
        Write-Host 'Apunta la contraseña en un lugar seguro: no se puede recuperar.'
        $env:VIC_PASSWORD = Read-Secret 'Contraseña nueva (6 caracteres o más, sin tildes)'
        if ($env:VIC_PASSWORD.Length -lt 6) { throw 'La contraseña debe tener al menos 6 caracteres.' }
        if ($env:VIC_PASSWORD -ne (Read-Secret 'Repite la contraseña')) { throw 'Las contraseñas no coinciden.' }
        New-Item -ItemType Directory -Force $Folder | Out-Null
        & $keytool -genkeypair -keystore $key -storetype PKCS12 -storepass:env VIC_PASSWORD -alias vicscanner `
            -keyalg RSA -keysize 3072 -validity 10950 -dname 'CN=VicScanner'
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la clave.' }
    }

    $env:VIC_KEYSTORE = $key
    Write-Host 'Creando el APK. Tarda uno o dos minutos...'
    & (Join-Path $PSScriptRoot 'gradlew.bat') -p $PSScriptRoot assembleRelease --no-daemon -q
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear el APK.' }

    $version = [regex]::Match((Get-Content (Join-Path $PSScriptRoot 'app\build.gradle.kts') -Raw), 'versionName = "([^"]+)"').Groups[1].Value
    $apk = Join-Path $Folder "VicScanner-$version.apk"
    Copy-Item (Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release.apk') $apk -Force
    Write-Host "Listo: $apk" -ForegroundColor Green
    Write-Host "Guarda una copia de $key y de su contraseña fuera de esta PC."
} finally {
    $env:JAVA_HOME = $oldJava
    Remove-Item Env:VIC_PASSWORD, Env:VIC_KEYSTORE -ErrorAction SilentlyContinue
}
