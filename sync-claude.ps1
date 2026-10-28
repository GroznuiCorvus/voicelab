# VoiceLab — копирует память и журналы чата Claude Code этого проекта в папку .claude-sync (для git).
# Журналы чата сжимаются (gzip) и режутся на части по 40 МБ (.jsonl.gz.part01, .part02, …):
# GitHub не принимает файлы больше 100 МБ, а журнал со скриншотами быстро растёт и сжимается плохо.
# Запускать в папке проекта перед git commit / git push:
#   powershell -ExecutionPolicy Bypass -File sync-claude.ps1

$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
# Claude Code хранит данные проекта в ~/.claude/projects/<путь, где все символы кроме букв и цифр заменены на ->
$encoded = ($project -replace '[^A-Za-z0-9]', '-')
$claudeProjects = Join-Path $env:USERPROFILE '.claude\projects'
$sources = Get-ChildItem $claudeProjects -Directory | Where-Object { $_.Name -ieq $encoded }
if (-not $sources) {
    Write-Host "Не найдена папка Claude Code для проекта ($encoded) в $claudeProjects" -ForegroundColor Yellow
    exit 1
}

# Секреты, которые не должны попасть в git вместе с журналом чата: пароль почты из conf Tomcat
# и строки из .claude-redact.txt (по одной в строке; файл в .gitignore). В копии они заменяются на «[скрыто]».
$secrets = @()
foreach ($conf in @('C:\dev\tomcat9\conf\voicelab-mail.properties', 'C:\dev\voicelab-demo\apache-tomcat-9.0.123\conf\voicelab-mail.properties')) {
    if (Test-Path $conf) {
        $line = Get-Content $conf -Encoding UTF8 | Where-Object { $_ -match '^\s*mail\.password\s*=\s*(\S+)' } | Select-Object -First 1
        if ($line -and $line -match '=\s*(\S+)') { $secrets += $Matches[1] }
    }
}
$redactFile = Join-Path $project '.claude-redact.txt'
if (Test-Path $redactFile) {
    $secrets += Get-Content $redactFile -Encoding UTF8 | ForEach-Object { $_.Trim() } | Where-Object { $_.Length -ge 6 -and -not $_.StartsWith('#') }
}
# сначала длинные: иначе начало пароля из списка заменится раньше полного пароля и оставит его хвост
$secrets = $secrets | Sort-Object -Unique | Sort-Object Length -Descending

$dest = Join-Path $project '.claude-sync'
New-Item -ItemType Directory -Force (Join-Path $dest 'sessions') | Out-Null
New-Item -ItemType Directory -Force (Join-Path $dest 'memory') | Out-Null

foreach ($src in $sources) {
    Get-ChildItem $src.FullName -Filter *.jsonl -File | ForEach-Object {
        $sessions = Join-Path $dest 'sessions'
        # Убрать прежние копии этого журнала: несжатую, сжатую целиком и старые части
        $name = $_.Name
        Get-ChildItem $sessions -File | Where-Object { $_.Name -eq $name -or $_.Name -like "$name.gz*" } | Remove-Item

        $text = [System.IO.File]::ReadAllText($_.FullName, [System.Text.Encoding]::UTF8)
        $hidden = 0
        foreach ($s in $secrets) {
            $before = $text.Length
            $text = $text.Replace($s, '[скрыто]')
            if ($text.Length -ne $before) { $hidden++ }
        }
        $raw = (New-Object System.Text.UTF8Encoding($false)).GetBytes($text)
        $text = $null
        $buffer = New-Object System.IO.MemoryStream
        $zip = New-Object System.IO.Compression.GZipStream($buffer, [System.IO.Compression.CompressionLevel]::Optimal, $true)
        try { $zip.Write($raw, 0, $raw.Length) } finally { $zip.Dispose() }
        $raw = $null
        $bytes = $buffer.ToArray()
        $buffer.Dispose()

        $partSize = 40MB
        $parts = [math]::Max(1, [math]::Ceiling($bytes.Length / $partSize))
        for ($i = 0; $i -lt $parts; $i++) {
            $part = Join-Path $sessions ('{0}.gz.part{1:D2}' -f $name, ($i + 1))
            $count = [math]::Min($partSize, $bytes.Length - $i * $partSize)
            $out = [System.IO.File]::Create($part)
            try { $out.Write($bytes, $i * $partSize, $count) } finally { $out.Dispose() }
            (Get-Item $part).LastWriteTime = $_.LastWriteTime   # по времени restore-claude.ps1 решает, какой журнал новее
        }
        Write-Host "чат:    $name  $([math]::Round($_.Length / 1MB, 1)) МБ → $([math]::Round($bytes.Length / 1MB, 1)) МБ, частей: $parts, скрыто секретов: $hidden из $($secrets.Count)"
    }
    $memory = Join-Path $src.FullName 'memory'
    if (Test-Path $memory) {
        Copy-Item (Join-Path $memory '*') (Join-Path $dest 'memory') -Recurse -Force
        Write-Host "память: $((Get-ChildItem $memory -File).Count) файл(ов)"
    }
}
Write-Host "Готово: $dest. Теперь git add -A; git commit; git push" -ForegroundColor Green
