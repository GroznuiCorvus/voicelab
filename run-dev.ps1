# VoiceLab — собрать проект и (пере)запустить его в Tomcat.
#   powershell -ExecutionPolicy Bypass -File run-dev.ps1          — сборка + развёртывание + запуск
#   powershell -ExecutionPolicy Bypass -File run-dev.ps1 -Stop    — остановить Tomcat
# Среда (ставится один раз, см. CLAUDE.md): JDK 17, C:\dev\maven, C:\dev\tomcat9, служба MySQL84.
param([switch]$Stop)

$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
$env:CATALINA_HOME = 'C:\dev\tomcat9'
$env:Path = "$env:JAVA_HOME\bin;C:\dev\maven\bin;$env:Path"
$app = 'http://localhost:8080/VoiceLab/'

function Stop-Tomcat {
    $java = Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like '*tomcat9*' }
    foreach ($p in $java) { Stop-Process -Id $p.ProcessId -Force }
    if ($java) { Write-Host 'Tomcat остановлен'; Start-Sleep 2 }
}

Stop-Tomcat
if ($Stop) { exit 0 }

Write-Host 'Сборка (mvn clean package)...'
Push-Location $PSScriptRoot
mvn -q -B clean package
if ($LASTEXITCODE -ne 0) { Pop-Location; throw 'Сборка не удалась' }
Pop-Location

Remove-Item "$env:CATALINA_HOME\webapps\VoiceLab" -Recurse -Force -ErrorAction SilentlyContinue
Copy-Item "$PSScriptRoot\target\VoiceLab.war" "$env:CATALINA_HOME\webapps\VoiceLab.war" -Force

if ((Get-Service MySQL84 -ErrorAction SilentlyContinue).Status -ne 'Running') { Start-Service MySQL84 }
# Без перенаправления вывода: иначе Tomcat держит поток вызывающего терминала и команда «зависает».
# Журналы Tomcat — в C:\dev\tomcat9\logs\catalina.<дата>.log
Start-Process -FilePath "$env:CATALINA_HOME\bin\catalina.bat" -ArgumentList 'run' -WindowStyle Hidden

foreach ($i in 1..60) {
    Start-Sleep 2
    try { if ((Invoke-WebRequest $app -UseBasicParsing -TimeoutSec 5).StatusCode -eq 200) { Write-Host "Готово: $app" -ForegroundColor Green; exit 0 } } catch {}
}
throw "Приложение не ответило; журналы: $env:CATALINA_HOME\logs"
