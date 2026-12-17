.\gradlew.bat assembleDebug
if ($LASTEXITCODE -eq 0) {
    D:\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk
    D:\Android\Sdk\platform-tools\adb.exe shell am start -n com.tabungan.app/.MainActivity
}

# command .\run.ps1
