# Start the four Qingnang services in hidden windows (no console windows left on desktop)
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$java = "C:\Program Files\Java\latest\jdk-25\bin\java.exe"
$jar = Join-Path $root "hlk-server\target\hlk-server-1.0.0.jar"
$nodeDir = (Get-Content (Join-Path $root "hlk-admin\node_dir.txt") -Raw).Trim()
$vite = Join-Path $root "hlk-admin\node_modules\vite\bin\vite.js"
$py = "C:\Users\HRC\AppData\Local\Doubao\User Data\sandbox_runtime\bases\fa694f517e5995233c80a9a8db5212c2\python\python.exe"
$logDir = Join-Path $root "文档资料\运行日志"
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

function Test-Port($port) {
    return (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Measure-Object).Count -gt 0
}

if (Test-Port 8080) { Write-Host "8080 already running, skip server" }
else {
    Write-Host "starting hl-server ..."
    Start-Process -FilePath $java -ArgumentList "-Dfile.encoding=UTF-8", "-Dhlk.export.dir=$root\exports", "-jar", $jar `
        -WorkingDirectory (Join-Path $root "hlk-server") `
        -RedirectStandardOutput (Join-Path $root "hlk-server\server.log") `
        -RedirectStandardError (Join-Path $root "hlk-server\server.err.log") -WindowStyle Hidden
}

if (Test-Port 5100) { Write-Host "5100 already running, skip admin" }
else {
    Write-Host "starting admin ..."
    Start-Process -FilePath (Join-Path $nodeDir "node.exe") -ArgumentList $vite, "--port", "5100", "--host", "127.0.0.1" `
        -WorkingDirectory (Join-Path $root "hlk-admin") `
        -RedirectStandardOutput (Join-Path $root "hlk-admin\admin.log") `
        -RedirectStandardError (Join-Path $root "hlk-admin\admin.err.log") -WindowStyle Hidden
}

if (Test-Port 3002) { Write-Host "3002 already running, skip tts" }
else {
    Write-Host "starting whale tts ..."
    Start-Process -FilePath $py -ArgumentList "tts-server.py"  -WorkingDirectory $root  -RedirectStandardOutput (Join-Path $logDir "tts.log")  -RedirectStandardError (Join-Path $logDir "tts.err.log") -WindowStyle Hidden
}

if (Test-Port 3000) { Write-Host "3000 already running, skip chat" }
else {
    Write-Host "starting chat page ..."
    Start-Process -FilePath $py -ArgumentList "-m", "http.server", "3000" `
        -WorkingDirectory $root `
        -RedirectStandardOutput (Join-Path $logDir "chat.log") `
        -RedirectStandardError (Join-Path $logDir "chat.err.log") -WindowStyle Hidden
}

for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 1
    if ((Test-Port 8080) -and (Test-Port 5100) -and (Test-Port 3000) -and (Test-Port 3002)) { break }
}
Write-Host ("server 8080 : " + (Test-Port 8080))
Write-Host ("admin  5100 : " + (Test-Port 5100))
Write-Host ("chat   3000 : " + (Test-Port 3000))
Write-Host ("tts    3002 : " + (Test-Port 3002))
Write-Host "chat  http://localhost:3000/index.html"
Write-Host "admin http://localhost:5100/hlk/dashboard"
Write-Host "tts   http://localhost:3002/health"
