# 启动青囊智答的四个服务（隐藏窗口，不在桌面留控制台）
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$logDir = Join-Path $root "文档资料\运行日志"
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

function Test-Port($port) {
    return (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Measure-Object).Count -gt 0
}

function Resolve-Java {
    $cands = @()
    $jhFile = Join-Path $root "hlk-server\java_home.txt"
    if (Test-Path $jhFile) {
        $jh = (Get-Content $jhFile -Raw).Trim()
        if ($jh) { $cands += (Join-Path $jh "bin\java.exe") }
    }
    if ($env:JAVA_HOME) { $cands += (Join-Path $env:JAVA_HOME "bin\java.exe") }
    $cmd = Get-Command java.exe -ErrorAction SilentlyContinue
    if ($cmd) { $cands += $cmd.Source }
    foreach ($c in $cands) {
        if ($c -and (Test-Path $c)) {
            $ver = & $c -version 2>&1 | Out-String
            $major = 0
            if ($ver -match 'version "1\.(\d+)') { $major = [int]$Matches[1] }
            elseif ($ver -match 'version "(\d+)') { $major = [int]$Matches[1] }
            if ($major -ge 17) { return $c }
        }
    }
    return $null
}

function Resolve-Python {
    foreach ($name in @("python.exe", "py.exe")) {
        $cmd = Get-Command $name -ErrorAction SilentlyContinue
        if ($cmd -and (Test-Path $cmd.Source)) { return $cmd.Source }
    }
    return $null
}

$java = Resolve-Java
$jar = Join-Path $root "hlk-server\target\hlk-server-1.0.0.jar"
$vite = Join-Path $root "hlk-admin\node_modules\vite\bin\vite.js"
$py = Resolve-Python

if (Test-Port 8080) { Write-Host "8080 already running, skip server" }
elseif ($java -and (Test-Path $jar)) {
    Write-Host "starting server ..."
    Start-Process -FilePath $java -ArgumentList "-Dfile.encoding=UTF-8", "-Dhlk.export.dir=$root\exports", "-Dhlk.ui.admin-dir=$root\hlk-admin\dist", "-Dhlk.ui.chat-dir=$root", "-Dhlk.document-root=$root\知识库源文档", "-jar", $jar `
        -WorkingDirectory (Join-Path $root "hlk-server") `
        -RedirectStandardOutput (Join-Path $root "hlk-server\server.log") `
        -RedirectStandardError (Join-Path $root "hlk-server\server.err.log") -WindowStyle Hidden
} else {
    Write-Host "[WARN] 未找到 Java 或 hlk-server\target\hlk-server-1.0.0.jar，跳过 server"
}

if (Test-Port 5100) { Write-Host "5100 already running, skip admin" }
else {
    $nodeExe = $null
    $ndFile = Join-Path $root "hlk-admin\node_dir.txt"
    if (Test-Path $ndFile) {
        $nd = (Get-Content $ndFile -Raw).Trim()
        if ($nd -and (Test-Path (Join-Path $nd "node.exe"))) { $nodeExe = Join-Path $nd "node.exe" }
    }
    if (-not $nodeExe) {
        $nodeCmd = Get-Command node.exe -ErrorAction SilentlyContinue
        if ($nodeCmd) { $nodeExe = $nodeCmd.Source }
    }
    if ($nodeExe -and (Test-Path $vite)) {
        Write-Host "starting admin ..."
        Start-Process -FilePath $nodeExe -ArgumentList $vite, "--port", "5100", "--host", "127.0.0.1" `
            -WorkingDirectory (Join-Path $root "hlk-admin") `
            -RedirectStandardOutput (Join-Path $root "hlk-admin\admin.log") `
            -RedirectStandardError (Join-Path $root "hlk-admin\admin.err.log") -WindowStyle Hidden
    } else {
        Write-Host "admin 5100 skipped (Node 或 node_modules 不存在)，后台请用 http://localhost:8080/hlk/dashboard"
    }
}

if (Test-Port 3002) { Write-Host "3002 already running, skip tts" }
elseif ($py) {
    Write-Host "starting whale tts ..."
    Start-Process -FilePath $py -ArgumentList "tts-server.py" -WorkingDirectory $root `
        -RedirectStandardOutput (Join-Path $logDir "tts.log") `
        -RedirectStandardError (Join-Path $logDir "tts.err.log") -WindowStyle Hidden
} else { Write-Host "[WARN] 未找到 Python，跳过语音服务" }

if (Test-Port 3000) { Write-Host "3000 already running, skip chat" }
elseif ($py) {
    Write-Host "starting chat page ..."
    Start-Process -FilePath $py -ArgumentList "-m", "http.server", "3000" -WorkingDirectory $root `
        -RedirectStandardOutput (Join-Path $logDir "chat.log") `
        -RedirectStandardError (Join-Path $logDir "chat.err.log") -WindowStyle Hidden
} else { Write-Host "[WARN] 未找到 Python，跳过问答页静态服务" }

for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 1
    if ((Test-Port 8080) -and (Test-Port 3000) -and (Test-Port 3002)) { break }
}
Write-Host ("server 8080 : " + (Test-Port 8080))
Write-Host ("admin  5100 : " + (Test-Port 5100))
Write-Host ("chat   3000 : " + (Test-Port 3000))
Write-Host ("tts    3002 : " + (Test-Port 3002))
Write-Host "chat  http://localhost:3000/index.html"
Write-Host "admin http://localhost:8080/hlk/dashboard (或 5100)"
Write-Host "tts   http://localhost:3002/health"