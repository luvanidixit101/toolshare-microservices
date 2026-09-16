<#
.SYNOPSIS
    ToolShare Microservices Shutdown Script
.DESCRIPTION
    Stops all background processes listening on ports 8761, 8080-8087, and 5173.
#>

$ports = @(8761, 8080, 8081, 8082, 8083, 8084, 8086, 8087, 5173)

Write-Host "Stopping ToolShare services..." -ForegroundColor Yellow

foreach ($port in $ports) {
    $connections = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if ($connections) {
        foreach ($conn in $connections) {
            $procId = $conn.OwningProcess
            try {
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
                Write-Host "[+] Stopped process $procId listening on port $port." -ForegroundColor Green
            } catch {
                Write-Host "[-] Failed to stop process $procId on port $port." -ForegroundColor Red
            }
        }
    }
}

Write-Host "All ToolShare services stopped." -ForegroundColor Green
