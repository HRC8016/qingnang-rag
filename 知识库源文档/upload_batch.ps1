# 批量上传 124 篇中医慢病知识文档到 AnythingLLM，并写入后台台账
$ErrorActionPreference = "Continue"
$root = "D:\OneDrive\桌面\RAG项目\知识库源文档"
$log  = Join-Path $root "upload_log.txt"
$map = [ordered]@{ "高血压" = 2; "糖尿病" = 3; "冠心病" = 4; "通用" = 1 }
$skip = @("高血压中医病名源流与病位认识.txt")

$total = 0
$okCount = 0
$failCount = 0

foreach ($kb in $map.Keys) {
    $srcId = [string]$map[$kb]
    $dir = Join-Path $root $kb
    $files = Get-ChildItem -LiteralPath $dir -Filter *.txt | Sort-Object Name
    Write-Output ("START {0} -> sourceId={1}, files={2}" -f $kb, $srcId, $files.Count)
    foreach ($f in $files) {
        if ($kb -eq "高血压" -and $skip -contains $f.Name) {
            Add-Content -LiteralPath $log -Value ("SKIP`t{0}`t{1}" -f $kb, $f.Name) -Encoding utf8
            Write-Output ("SKIP {0}" -f $f.Name)
            continue
        }
        $total++
        $done = $false
        for ($try = 1; $try -le 2; $try++) {
            $sw = [Diagnostics.Stopwatch]::StartNew()
            try {
                $r = Invoke-RestMethod "http://localhost:8080/api/kb/documents/upload" -Method Post `
                    -Form @{ file = $f; sourceId = $srcId } -TimeoutSec 150
                $sw.Stop()
                $okCount++
                $done = $true
                Add-Content -LiteralPath $log -Value ("OK`t{0}`t{1}`t{2:n1}s`t{3}" -f $kb, $f.Name, $sw.Elapsed.TotalSeconds, $r.docpath) -Encoding utf8
                Write-Output ("OK [{0}/{1}] {2}" -f $total, 124, $f.Name)
                break
            } catch {
                $sw.Stop()
                Add-Content -LiteralPath $log -Value ("ERR`t{0}`t{1}`tTRY{2}`t{3}`t{4}" -f $kb, $f.Name, $try, $sw.Elapsed.TotalSeconds, $_.Exception.Message) -Encoding utf8
                Write-Output ("ERR TRY{0} {1}: {2}" -f $try, $f.Name, $_.Exception.Message)
                Start-Sleep -Seconds 4
            }
        }
        if (-not $done) { $failCount++ }
        Start-Sleep -Milliseconds 250
    }
}

Add-Content -LiteralPath $log -Value ("SUMMARY`tok={0}`tfail={1}`ttotal={2}" -f $okCount, $failCount, $total) -Encoding utf8
Write-Output ("FINISHED ok={0} fail={1} total={2}" -f $okCount, $failCount, $total)
