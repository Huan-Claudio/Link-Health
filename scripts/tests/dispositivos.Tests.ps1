Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot '..\dispositivos.ps1')
$script:checks = 0
function Assert-Equal($Expected, $Actual) {
    if ($Expected -ne $Actual) { throw "Destino incorreto: esperado '$Expected', recebido '$Actual'." }
    $script:checks++
}
function Assert-Rejected([string]$Listing, [string]$Serial, [bool]$PhoneOnly, [string]$Message) {
    $failure = $null
    try { $null = Resolve-AdbDevice $Listing $Serial $PhoneOnly } catch { $failure = $_.Exception.Message }
    if (-not $failure -or $failure -notlike "*$Message*") { throw "Falha esperada contendo '$Message'; recebida: $failure" }
    $script:checks++
}
$emulator = "List of devices attached`nemulator-5554`tdevice"
$waiting = "$emulator`nPHONE123`tunauthorized"
$bothReady = "$emulator`nPHONE123`tdevice"
Assert-Rejected $waiting '' $false 'nao autorizado'
Assert-Rejected $waiting '' $true 'nao autorizado'
Assert-Rejected $waiting 'PHONE123' $false 'nao autorizado'
Assert-Equal 'emulator-5554' (Resolve-AdbDevice $waiting 'emulator-5554' $false)
Assert-Rejected $bothReady '' $false 'mais de um'
Assert-Equal 'PHONE123' (Resolve-AdbDevice $bothReady '' $true)
Assert-Equal 'PHONE123' (Resolve-AdbDevice $bothReady 'PHONE123' $true)
Assert-Equal 'emulator-5554' (Resolve-AdbDevice $emulator '' $false)
Assert-Rejected $emulator '' $true 'Nenhum celular'
Assert-Rejected $emulator 'emulator-5554' $true 'celular fisico'
Assert-Rejected 'List of devices attached' '' $true 'Nenhum celular'
Assert-Equal $null (Resolve-AdbDevice 'List of devices attached' '' $false)
Assert-Rejected 'PHONE123 offline' '' $false 'offline'
Assert-Rejected $emulator 'PHONE123' $false 'nao esta conectado'
Assert-Equal '192.168.1.5:3333' (Resolve-AdbDevice '192.168.1.5:3333 device' '' $true)
Write-Host "$script:checks verificacoes de selecao de dispositivo aprovadas."
