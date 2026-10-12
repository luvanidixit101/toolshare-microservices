<#
.SYNOPSIS
    ToolShare Microservices & Frontend Startup Script
.DESCRIPTION
    Automates JDK 21 environment verification, PostgreSQL container check,
    backend packaging, microservices launch in order, and Vite frontend launch.
#>

$ErrorActionPreference = "Continue"

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host "         ToolShare Platform Startup               " -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

# Load environment variables from .env if present
if (Test-Path ".env") {
    Write-Host "[+] Loading environment configuration from .env..." -ForegroundColor Cyan
    Get-Content ".env" | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not ($line.StartsWith("#")) -and ($line -match "^([^=]+)=(.*)$")) {
            $key = $matches[1].Trim()
            $val = $matches[2].Trim()
            [System.Environment]::SetEnvironmentVariable($key, $val, [System.EnvironmentVariableTarget]::Process)
        }
    }
}

# 1. Ensure JDK 21 environment
$javaExecutable = "java"
$jdk21Paths = @(
    "C:\Program Files\Java\jdk-21*",
    "C:\Program Files\Eclipse Adoptium\jdk-21*",
    "C:\Program Files\Amazon Corretto\jdk-21*"
) | Get-Item -ErrorAction SilentlyContinue

if ($jdk21Paths.Count -gt 0) {
    $jdk21Home = $jdk21Paths[0].FullName
    Write-Host "[+] Found JDK 21 at: $jdk21Home" -ForegroundColor Green
    $env:JAVA_HOME = $jdk21Home
    $env:Path = "$jdk21Home\bin;" + $env:Path
    $javaExecutable = "$jdk21Home\bin\java.exe"
} else {
    Write-Host "[!] JDK 21 not found in default paths, relying on system PATH..." -ForegroundColor Yellow
}

# 2. Verify Database configuration (Neon Cloud PostgreSQL)
Write-Host "`n[1/4] Checking PostgreSQL configuration..." -ForegroundColor Yellow
$pgHost = if ($env:POSTGRES_HOST) { $env:POSTGRES_HOST } else { "ep-royal-tooth-b46pw5o8-pooler.c-6.us-east-2.aws.neon.tech" }
Write-Host "[+] Using Neon Cloud PostgreSQL host ($pgHost)." -ForegroundColor Green

# 3. Build backend microservices if missing targets
Write-Host "`n[2/4] Verifying Maven backend builds..." -ForegroundColor Yellow
$eurekaJar = "backend/eureka-server/target/eureka-server-0.0.1-SNAPSHOT.jar"
if (-not (Test-Path $eurekaJar)) {
    Write-Host "[+] Building backend microservices with Maven..." -ForegroundColor Cyan
    mvn -f backend/pom.xml clean package -DskipTests
} else {
    Write-Host "[+] Backend microservice JARs exist." -ForegroundColor Green
}

# 4. Start Microservices in Order
Write-Host "`n[3/4] Launching Microservices in Order..." -ForegroundColor Yellow

function Start-ServiceProcess {
    param (
        [string]$Name,
        [string]$JarPath,
        [int]$Port
    )
    $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    if ($conn) {
        Write-Host "[-] $Name is already listening on port $Port." -ForegroundColor Gray
        return
    }
    Write-Host "[+] Launching $Name on port $Port..." -ForegroundColor Cyan
    Start-Process -FilePath $javaExecutable -ArgumentList "-jar", $JarPath -WorkingDirectory (Get-Location) -WindowStyle Hidden
}

Start-ServiceProcess -Name "Eureka Server" -JarPath "backend/eureka-server/target/eureka-server-0.0.1-SNAPSHOT.jar" -Port 8761
Start-Sleep -Seconds 10

Start-ServiceProcess -Name "Auth Service" -JarPath "backend/auth-service/target/auth-service-0.0.1-SNAPSHOT.jar" -Port 8081
Start-ServiceProcess -Name "User Service" -JarPath "backend/user-service/target/user-service-0.0.1-SNAPSHOT.jar" -Port 8082
Start-ServiceProcess -Name "Tool Service" -JarPath "backend/tool-service/target/tool-service-0.0.1-SNAPSHOT.jar" -Port 8083
Start-ServiceProcess -Name "Booking Service" -JarPath "backend/booking-service/target/booking-service-0.0.1-SNAPSHOT.jar" -Port 8084
Start-ServiceProcess -Name "Payment Service" -JarPath "backend/payment-service/target/payment-service-0.0.1-SNAPSHOT.jar" -Port 8087
Start-ServiceProcess -Name "AI Service" -JarPath "backend/ai-service/target/ai-service-0.0.1-SNAPSHOT.jar" -Port 8086
Start-Sleep -Seconds 10

Start-ServiceProcess -Name "API Gateway" -JarPath "backend/api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar" -Port 8080

# 5. Start Frontend Dev Server
Write-Host "`n[4/4] Launching Frontend (React + Vite)..." -ForegroundColor Yellow
$feConn = Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue
if (-not $feConn) {
    Start-Process -FilePath "npm" -ArgumentList "run", "dev" -WorkingDirectory "frontend" -WindowStyle Hidden
    Write-Host "[+] Frontend started on http://localhost:5173." -ForegroundColor Green
} else {
    Write-Host "[-] Frontend is already running on port 5173." -ForegroundColor Gray
}

Write-Host "`n==================================================" -ForegroundColor Green
Write-Host " All ToolShare Services Launched Successfully!     " -ForegroundColor Green
Write-Host " Eureka Dashboard : http://localhost:8761           " -ForegroundColor Cyan
Write-Host " API Gateway      : http://localhost:8080           " -ForegroundColor Cyan
Write-Host " Frontend App     : http://localhost:5173           " -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Green
