# Execute com powershell.exe -NoProfile -File scripts\tests\rede-local.Tests.ps1
# Nao inicia processos, nao altera a rede e nao precisa de Pester/administrador.
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot '..\rede-local.ps1')
$script:checks = 0
function Assert-True([bool]$Condition, [string]$Message) {
    if (-not $Condition) { throw $Message }
    $script:checks++
}
function Assert-Throws([scriptblock]$Action) {
    $failed = $false
    try { & $Action | Out-Null } catch { $failed = $true }
    Assert-True $failed 'Era esperado rejeitar a configuracao invalida/ambigua.'
}
function Network([string]$Ip, [int]$Index, [string]$Alias = 'Wi-Fi', [string]$Status = 'Up') {
    [PSCustomObject]@{ IPv4Address = @([PSCustomObject]@{IPAddress=$Ip}); InterfaceIndex=$Index
        InterfaceAlias=$Alias; NetAdapter=[PSCustomObject]@{Status=$Status}; IPv4DefaultGateway='gateway' }
}
function Get-NetIPConfiguration { $script:testNetworks }
function Get-NetConnectionProfile {
    [CmdletBinding()]param([int]$InterfaceIndex)
    [PSCustomObject]@{NetworkCategory='Private'}
}
foreach ($valid in @('192.168.1.6','10.0.2.2','172.16.0.1','172.31.255.254')) {
    Assert-True (Test-LanIPv4 $valid) "IPv4 privado rejeitado: $valid"
}
foreach ($invalid in @('127.0.0.1','0.0.0.0','169.254.1.1','8.8.8.8','172.15.1.1','172.32.1.1',
    '192.168.1.999','::1','localhost','192.168.1.6; comando','http://192.168.1.6','')) {
    Assert-True (-not (Test-LanIPv4 $invalid)) "Endereco inadequado aceito: $invalid"
}
$script:testNetworks = @((Network '192.168.1.6' 9), (Network '172.27.0.1' 35 'vEthernet (WSL)'))
Assert-True ((Resolve-LanAddress '').IPAddress -eq '192.168.1.6') 'Selecionou interface virtual.'
Assert-Throws { Resolve-LanAddress '192.168.1.100' } # outro dispositivo, nao o computador
$script:testNetworks += Network '10.1.1.2' 6 'Ethernet'
Assert-Throws { Resolve-LanAddress '' }
Assert-True ((Resolve-LanAddress '10.1.1.2').InterfaceIndex -eq 6) 'Override nao foi respeitado.'
$state = [PSCustomObject]@{apiAddress='0.0.0.0';apiPort=18087}
Assert-True ((Get-AppBackendUrl $state $true '192.168.1.6') -eq 'http://192.168.1.6:18087') 'Porta dinamica perdida.'
Assert-True ((Get-AppBackendUrl $state $false '') -eq 'http://127.0.0.1:8080') 'Modo ADB foi alterado.'
$state.apiAddress = '127.0.0.1'
Assert-Throws { Get-AppBackendUrl $state $true '192.168.1.6' }
$script:testNetworks = @((Network '192.168.1.6' 9 'Wi-Fi' 'Down'))
Assert-Throws { Resolve-LanAddress '' }
Write-Host "$script:checks verificacoes de rede aprovadas. Nenhuma configuracao do Windows foi alterada."
