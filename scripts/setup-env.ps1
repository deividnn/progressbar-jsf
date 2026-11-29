<#
.SYNOPSIS
    Instala e valida o ambiente de desenvolvimento no Windows (JDK 25 LTS e Kiri).
.DESCRIPTION
    Script idempotente que verifica/instala o Eclipse Temurin JDK 25 via winget,
    configura JAVA_HOME e verifica/instala o Kiri (https://runkiri.com/) a partir
    do manifesto oficial de downloads.
.PARAMETER SkipInstall
    Quando informado, apenas valida as ferramentas já instaladas sem efetuar novas instalações.
#>
[CmdletBinding()]
param(
    [switch]$SkipInstall
)

$ErrorActionPreference = "Stop"

# Executa comandos nativos que escrevem em stderr (como java -version) sem acionar erro fatal no PowerShell 5.1
function Invoke-NativeCommand {
    param(
        [Parameter(Mandatory = $true)]
        [string]$FilePath,
        [string[]]$Arguments = @()
    )

    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = & $FilePath @Arguments 2>&1
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }

    return [PSCustomObject]@{
        ExitCode = $exitCode
        Output   = ($output | Out-String).Trim()
    }
}

# Verifica se há um JDK 25 instalado e retorna o diretório raiz correspondente
function Find-Jdk25Home {
    $candidates = @()
    if ($env:JAVA_HOME) {
        $candidates += $env:JAVA_HOME
    }
    $programFilesDirs = @($env:ProgramFiles, "${env:ProgramFiles(x86)}") | Where-Object { $_ }
    foreach ($baseDir in $programFilesDirs) {
        $adoptiumPath = Join-Path $baseDir "Eclipse Adoptium"
        if (Test-Path $adoptiumPath) {
            Get-ChildItem -Path $adoptiumPath -Directory -Filter "jdk-25*" | ForEach-Object {
                $candidates += $_.FullName
            }
        }
    }

    foreach ($dir in ($candidates | Select-Object -Unique)) {
        $javaExe = Join-Path $dir "bin\java.exe"
        if (Test-Path $javaExe) {
            $res = Invoke-NativeCommand -FilePath $javaExe -Arguments @("-version")
            if ($res.ExitCode -eq 0 -and $res.Output -match 'version "25(\.|")') {
                return $dir
            }
        }
    }

    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd) {
        $res = Invoke-NativeCommand -FilePath $javaCmd.Source -Arguments @("-version")
        if ($res.ExitCode -eq 0 -and $res.Output -match 'version "25(\.|")') {
            return (Split-Path (Split-Path $javaCmd.Source -Parent) -Parent)
        }
    }

    return $null
}

# Instala o JDK 25 via winget caso não esteja presente
function Ensure-Jdk25 {
    Write-Host "==> Verificando JDK 25 LTS..." -ForegroundColor Cyan
    $jdkHome = Find-Jdk25Home

    if (-not $jdkHome -and -not $SkipInstall) {
        if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
            throw "winget não encontrado. Instale o App Installer na Microsoft Store ou instale o Eclipse Temurin JDK 25 manualmente."
        }
        Write-Host "Instalando EclipseAdoptium.Temurin.25.JDK via winget..." -ForegroundColor Yellow
        $install = Invoke-NativeCommand -FilePath "winget" -Arguments @(
            "install", "--id", "EclipseAdoptium.Temurin.25.JDK",
            "--exact", "--silent", "--accept-package-agreements", "--accept-source-agreements"
        )
        if ($install.ExitCode -ne 0) {
            throw "Falha ao instalar JDK 25 via winget:`n$($install.Output)"
        }
        $jdkHome = Find-Jdk25Home
    }

    if (-not $jdkHome) {
        throw "JDK 25 não encontrado. Execute novamente sem -SkipInstall para instalar."
    }

    # Configura JAVA_HOME para a sessão atual e para o usuário
    $env:JAVA_HOME = $jdkHome
    [Environment]::SetEnvironmentVariable("JAVA_HOME", $jdkHome, "User")
    $binPath = Join-Path $jdkHome "bin"
    if ($env:Path -notlike "*$binPath*") {
        $env:Path = "$binPath;$env:Path"
    }

    $javaVersion = Invoke-NativeCommand -FilePath (Join-Path $binPath "java.exe") -Arguments @("-version")
    Write-Host "OK: JAVA_HOME=$jdkHome" -ForegroundColor Green
    Write-Host $javaVersion.Output
}

# Consulta o manifesto oficial do Kiri (https://runkiri.com/downloads.js) e instala o .msi da arquitetura atual
function Ensure-Kiri {
    Write-Host "`n==> Verificando Kiri (Docker CLI + contexto kiri)..." -ForegroundColor Cyan
    $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
    $hasKiriContext = $false

    if ($dockerCmd) {
        $ctx = Invoke-NativeCommand -FilePath $dockerCmd.Source -Arguments @("context", "ls", "--format", "{{.Name}}")
        if ($ctx.ExitCode -eq 0 -and ($ctx.Output -split "`r?`n") -contains "kiri") {
            $hasKiriContext = $true
        }
    }

    if (-not $hasKiriContext -and -not $SkipInstall) {
        $arch = if ($env:PROCESSOR_ARCHITECTURE -eq "ARM64") { "windows-arm64" } else { "windows-x86_64" }
        Write-Host "Consultando manifesto oficial do Kiri para $arch..." -ForegroundColor Yellow

        $manifest = (Invoke-WebRequest -Uri "https://runkiri.com/downloads.js" -UseBasicParsing).Content
        $pattern = "https://[^`"']+${arch}[^`"']*\.msi"
        $match = [regex]::Match($manifest, $pattern)
        if (-not $match.Success) {
            throw "Não foi possível localizar o instalador .msi do Kiri para $arch em https://runkiri.com/downloads.js."
        }

        $msiUrl = $match.Value
        $msiPath = Join-Path $env:TEMP "kiri-installer.msi"
        Write-Host "Baixando $msiUrl..." -ForegroundColor Yellow
        Invoke-WebRequest -Uri $msiUrl -OutFile $msiPath -UseBasicParsing

        Write-Host "Instalando Kiri via msiexec..." -ForegroundColor Yellow
        $proc = Start-Process -FilePath "msiexec.exe" -ArgumentList "/i", "`"$msiPath`"", "/passive", "/norestart" -Wait -PassThru
        if ($proc.ExitCode -ne 0) {
            throw "Falha na instalação do Kiri (código $($proc.ExitCode))."
        }
        Remove-Item -Path $msiPath -Force -ErrorAction SilentlyContinue
    }

    $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
    if (-not $dockerCmd) {
        throw "CLI 'docker' do Kiri não encontrado no PATH. Abra um novo terminal ou execute sem -SkipInstall."
    }

    $dockerVersion = Invoke-NativeCommand -FilePath $dockerCmd.Source -Arguments @("--version")
    $contexts = Invoke-NativeCommand -FilePath $dockerCmd.Source -Arguments @("context", "ls")
    Write-Host "OK: $($dockerVersion.Output)" -ForegroundColor Green
    Write-Host $contexts.Output
}

Ensure-Jdk25
Ensure-Kiri
Write-Host "`nAmbiente Windows validado com sucesso!" -ForegroundColor Green
