# Stop the four local services of Qingnang (server / admin / chat / tts)
$ports = @(8080, 5100, 3000, 3002)
foreach ($p in $ports) {
    $pids = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue |
            Select-Object -ExpandProperty OwningProcess -Unique
    if (-not $pids) {
        Write-Host ("port {0} is not listening" -f $p)
        continue
    }
    foreach ($procId in $pids) {
        try {
            Stop-Process -Id $procId -Force -ErrorAction Stop
            Write-Host ("stopped pid {0} on port {1}" -f $procId, $p)
        } catch {
            Write-Host ("failed to stop pid {0} on port {1}: {2}" -f $procId, $p, $_.Exception.Message)
        }
    }
}
Write-Host "all four services stopped."
