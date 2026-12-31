$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Set-Location $PSScriptRoot
$tools = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
$jar = Join-Path $env:ANDROID_HOME 'platforms\android-35\android.jar'
$keys = Join-Path $env:LOCALAPPDATA 'ZuneDroidSigning'
New-Item -Force -ItemType Directory $keys,out/classes | Out-Null
if (!(Test-Path "$keys\release.jks")) {
    $secret=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
    ConvertTo-SecureString $secret -AsPlainText -Force | ConvertFrom-SecureString | Set-Content "$keys\password"
    $env:ZUNE_STORE=$secret
    keytool -genkeypair -keystore "$keys\release.jks" -storepass:env ZUNE_STORE -alias player -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=ZuneDroid"
}
try {
    $env:ZUNE_STORE=[Net.NetworkCredential]::new('',(Get-Content "$keys\password" | ConvertTo-SecureString)).Password
    javac --release 11 -encoding UTF-8 -classpath $jar -d out/classes Player.java Session.java
    & "$tools\d8.bat" --release --min-api 28 --lib $jar --output out (Get-ChildItem out/classes -Recurse -Filter '*.class').FullName
    & "$tools\aapt.exe" package -f -M AndroidManifest.xml -S res -I $jar -A out/assets -F out/base.apk
    Push-Location out
    try {
        & "$tools\aapt.exe" add base.apk classes.dex lib/arm64-v8a/libplayer.so lib/arm64-v8a/libimport.so
        & "$tools\zipalign.exe" -f -p 4 base.apk aligned.apk
        & "$tools\apksigner.bat" sign --ks "$keys\release.jks" --ks-pass env:ZUNE_STORE --out ZuneDroid.apk aligned.apk
        & "$tools\apksigner.bat" verify --print-certs ZuneDroid.apk
    } finally { Pop-Location }
} finally { Remove-Item Env:ZUNE_STORE -ErrorAction SilentlyContinue }
