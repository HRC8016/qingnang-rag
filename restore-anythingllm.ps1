param(
  [string]$BackupDir = "",
  [switch]$Force,
  [switch]$CheckOnly
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$storage = Join-Path $env:APPDATA "anythingllm-desktop\storage"
$backupRoot = Join-Path $root "backups\rag"
$logDir = $backupRoot
$logFile = Join-Path $logDir "restore.log"
$stamp = Get-Date -Format "yyyyMMdd_HHmmss"

function Write-Log([string]$Message) {
  $line = "[{0}] {1}" -f (Get-Date -Format "yyyy-MM-dd HH:mm:ss"), $Message
  Write-Host $line
  if (Test-Path -LiteralPath $logDir) {
    Add-Content -LiteralPath $logFile -Value $line -Encoding UTF8
  }
}

function Resolve-BackupDir {
  if ($BackupDir -and (Test-Path -LiteralPath $BackupDir)) {
    return (Resolve-Path -LiteralPath $BackupDir).Path
  }
  if (-not (Test-Path -LiteralPath $backupRoot)) { throw "没有找到备份目录：$backupRoot" }
  $latest = Get-ChildItem -LiteralPath $backupRoot -Directory -Filter "anythingllm_*" |
    Sort-Object Name -Descending | Select-Object -First 1
  if (-not $latest) { throw "备份目录中没有 anythingllm_* 备份" }
  return $latest.FullName
}

function Test-Backup([string]$Path) {
  $required = @("anythingllm.db", "documents", "lancedb")
  foreach ($item in $required) {
    if (-not (Test-Path -LiteralPath (Join-Path $Path $item))) {
      throw "备份不完整，缺少：$item"
    }
  }
  $db = Get-Item -LiteralPath (Join-Path $Path "anythingllm.db")
  if ($db.Length -lt 1024) { throw "anythingllm.db 大小异常：$($db.Length) 字节" }
  Write-Log ("备份校验通过：{0}（DB {1:N0} 字节）" -f $Path, $db.Length)
}

function Stop-AnythingLLM {
  $procs = Get-Process -ErrorAction SilentlyContinue |
    Where-Object { $_.ProcessName -like "*anythingllm*" }
  if ($procs) {
    Write-Log ("正在退出 AnythingLLM：{0}" -f (($procs | Select-Object -ExpandProperty ProcessName) -join ", "))
    $procs | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 3
  }
  $still = Get-Process -ErrorAction SilentlyContinue |
    Where-Object { $_.ProcessName -like "*anythingllm*" }
  if ($still) { throw "AnythingLLM 仍在运行，请手动退出后重试" }
}

$dataItems = @("anythingllm.db", "documents", "lancedb", "vector-cache", "comkey", ".env")
$backup = Resolve-BackupDir
if (-not (Test-Path -LiteralPath $storage)) { throw "AnythingLLM storage 不存在：$storage" }
if (-not (Test-Path -LiteralPath $logDir)) { New-Item -ItemType Directory -Path $logDir -Force | Out-Null }
Test-Backup $backup

if ($CheckOnly) {
  Write-Log "只做校验，不执行恢复。"
  exit 0
}

if (-not $Force) {
  Write-Host ""
  Write-Host "即将用以下备份覆盖 AnythingLLM 数据："
  Write-Host "  备份：$backup"
  Write-Host "  目标：$storage"
  Write-Host "请先手动保存并退出 AnythingLLM。脚本会自动结束残留进程。"
  $answer = Read-Host "确认恢复请输入 RESTORE（其他任意输入取消）"
  if ($answer -ne "RESTORE") { Write-Host "已取消。"; exit 1 }
}

$oldData = Join-Path $logDir ("before_restore_" + $stamp)
New-Item -ItemType Directory -Path $oldData -Force | Out-Null

Write-Log ("开始恢复：备份={0}，目标={1}" -f $backup, $storage)
Stop-AnythingLLM

$moved = @()
$copied = @()
try {
  foreach ($item in $dataItems) {
    $src = Join-Path $storage $item
    if (Test-Path -LiteralPath $src) {
      Move-Item -LiteralPath $src -Destination (Join-Path $oldData $item) -Force
      $moved += $item
    }
  }
  Write-Log ("已暂存旧数据：{0}" -f ($moved -join ", "))

  foreach ($item in $dataItems) {
    $src = Join-Path $backup $item
    if (Test-Path -LiteralPath $src) {
      Copy-Item -LiteralPath $src -Destination (Join-Path $storage $item) -Recurse -Force
      $copied += $item
    }
  }
  Write-Log ("已恢复数据：{0}" -f ($copied -join ", "))

  $db = Get-Item -LiteralPath (Join-Path $storage "anythingllm.db")
  if ($db.Length -lt 1024) { throw "恢复后的 anythingllm.db 大小异常" }
  if (-not (Test-Path -LiteralPath (Join-Path $storage "lancedb"))) { throw "恢复后缺少 lancedb" }
  Write-Log ("恢复完成，DB {0:N0} 字节；旧数据保留在 {1}" -f $db.Length, $oldData)
  Write-Host ""
  Write-Host "恢复完成。现在打开 AnythingLLM 桌面版，等待工作区加载后提一个问题验证。" -ForegroundColor Green
  Write-Host "如需回滚：关闭 AnythingLLM，把 $oldData 里的同名文件/目录移回 $storage。"
}
catch {
  Write-Log ("恢复失败：{0}" -f $_.Exception.Message)
  foreach ($item in $copied) {
    $dst = Join-Path $storage $item
    if (Test-Path -LiteralPath $dst) { Remove-Item -LiteralPath $dst -Recurse -Force }
  }
  foreach ($item in $moved) {
    $src = Join-Path $oldData $item
    if (Test-Path -LiteralPath $src) {
      Copy-Item -LiteralPath $src -Destination (Join-Path $storage $item) -Recurse -Force
    }
  }
  Write-Log "已自动回滚旧数据。"
  throw
}
