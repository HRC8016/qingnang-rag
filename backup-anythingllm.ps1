# ============================================================
# 青囊智答：AnythingLLM 工作区 + LanceDB 向量库备份
# 只备份恢复所需数据：SQLite 元数据库、documents、lancedb、vector-cache、.env、comkey。
# 不备份 383MB 的 engines 运行时，避免每天产生无用大文件。
# 默认保留 14 天；数据库优先用 SQLite 在线备份 API，保证复制时一致。
# ============================================================
$ErrorActionPreference = 'Stop'

$source = 'C:\Users\HRC\AppData\Roaming\anythingllm-desktop\storage'
$backupRoot = Join-Path $PSScriptRoot 'backups\rag'
$logFile = Join-Path $backupRoot 'backup.log'
$retentionDays = 14

if (-not (Test-Path -LiteralPath $source)) {
    throw "AnythingLLM storage not found: $source"
}
New-Item -ItemType Directory -Path $backupRoot -Force | Out-Null

function Write-Log([string]$message) {
    $line = ('[{0}] {1}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $message)
    Write-Host $line
    Add-Content -LiteralPath $logFile -Value $line -Encoding UTF8
}

$stamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$dest = Join-Path $backupRoot ("anythingllm_" + $stamp)
New-Item -ItemType Directory -Path $dest -Force | Out-Null
Write-Log "开始备份 AnythingLLM 工作区到 $dest"

# 1) SQLite 在线备份：即使 AnythingLLM 正在运行也能得到一致快照。
$dbSrc = Join-Path $source 'anythingllm.db'
$dbDest = Join-Path $dest 'anythingllm.db'
$py = Get-Command py -ErrorAction SilentlyContinue
if ($py) {
    $tmpPy = Join-Path $env:TEMP ('qn_sqlite_backup_' + $stamp + '.py')
    $pyCode = @'
import sqlite3
import sys
src = sqlite3.connect(sys.argv[1])
dst = sqlite3.connect(sys.argv[2])
src.backup(dst)
dst.close()
src.close()
'@
    Set-Content -LiteralPath $tmpPy -Value $pyCode -Encoding UTF8
    $pyArgs = @('"' + $tmpPy + '"', '"' + $dbSrc + '"', '"' + $dbDest + '"')
    $proc = Start-Process -FilePath $py.Source -ArgumentList $pyArgs -NoNewWindow -Wait -PassThru
    $pyExit = $proc.ExitCode
    Remove-Item -LiteralPath $tmpPy -Force -ErrorAction SilentlyContinue
    if ($pyExit -ne 0) { throw "sqlite online backup failed: $pyExit" }
    Write-Log "SQLite 元数据库已在线备份：anythingllm.db"
} else {
    Copy-Item -LiteralPath $dbSrc -Destination $dbDest -Force
    Write-Log "未找到 py，已使用普通复制：anythingllm.db"
}

# 2) 工作区文档、LanceDB 向量库、向量缓存、配置与密钥。
# 逐项显式复制，避免脚本环境对数组循环的兼容问题。
$docSrc = Join-Path $source 'documents'
$docDst = Join-Path $dest 'documents'
if (Test-Path -LiteralPath $docSrc) {
    Copy-Item -LiteralPath $docSrc -Destination $docDst -Recurse -Force
    Write-Log "已备份：documents"
}

$lanceSrc = Join-Path $source 'lancedb'
$lanceDst = Join-Path $dest 'lancedb'
if (Test-Path -LiteralPath $lanceSrc) {
    Copy-Item -LiteralPath $lanceSrc -Destination $lanceDst -Recurse -Force
    Write-Log "已备份：lancedb"
}

$cacheSrc = Join-Path $source 'vector-cache'
$cacheDst = Join-Path $dest 'vector-cache'
if (Test-Path -LiteralPath $cacheSrc) {
    Copy-Item -LiteralPath $cacheSrc -Destination $cacheDst -Recurse -Force
    Write-Log "已备份：vector-cache"
}

$comkeySrc = Join-Path $source 'comkey'
$comkeyDst = Join-Path $dest 'comkey'
if (Test-Path -LiteralPath $comkeySrc) {
    Copy-Item -LiteralPath $comkeySrc -Destination $comkeyDst -Recurse -Force
    Write-Log "已备份：comkey"
}

$envSrc = Join-Path $source '.env'
$envDst = Join-Path $dest '.env'
if (Test-Path -LiteralPath $envSrc) {
    Copy-Item -LiteralPath $envSrc -Destination $envDst -Force
    Write-Log "已备份：.env"
}

# 3) 生成清单，便于以后核对备份完整性。
$manifestFiles = New-Object System.Collections.Generic.List[object]
$totalBytes = 0
foreach ($f in (Get-ChildItem -LiteralPath $dest -Recurse -Force -File)) {
    $totalBytes += $f.Length
    $manifestFiles.Add([pscustomobject]@{
        path = $f.FullName.Substring($dest.Length).TrimStart('\')
        bytes = $f.Length
    })
}
$manifest = [pscustomobject]@{
    createdAt = (Get-Date -Format 'yyyy-MM-dd HH:mm:ss')
    source = $source
    files = $manifestFiles
}
$manifest | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $dest 'manifest.json') -Encoding UTF8
$sizeMb = [math]::Round(($totalBytes / 1MB), 2)
Write-Log "备份完成：$($manifestFiles.Count) 个文件，约 $sizeMb MB"

# 4) 清理超过保留期的目录。
$cutoff = (Get-Date).AddDays(-$retentionDays)
Get-ChildItem -LiteralPath $backupRoot -Directory -Filter 'anythingllm_*' |
    Where-Object { $_.LastWriteTime -lt $cutoff } |
    ForEach-Object {
        Remove-Item -LiteralPath $_.FullName -Recurse -Force
        Write-Log "清理过期备份：$($_.Name)"
    }

Write-Log "AnythingLLM 备份任务结束"
