# Funcoes sem efeitos na rede/firewall. Compativel com Windows PowerShell 5.1.
function Test-LanIPv4([string]$Address) {
    if ($Address -notmatch '^\d{1,3}(\.\d{1,3}){3}$') { return $false }
    $parsed = $null
    if (-not [Net.IPAddress]::TryParse($Address, [ref]$parsed)) { return $false }
    $bytes = $parsed.GetAddressBytes()
    return $bytes.Length -eq 4 -and ($bytes[0] -eq 10 -or
        ($bytes[0] -eq 172 -and $bytes[1] -ge 16 -and $bytes[1] -le 31) -or
        ($bytes[0] -eq 192 -and $bytes[1] -eq 168))
}

function Resolve-LanAddress([string]$Address) {
    if ($Address -and -not (Test-LanIPv4 $Address)) {
        throw 'Endereco deve ser o IPv4 privado do computador nesta rede (10.x, 172.16-31.x ou 192.168.x).'
    }
    $candidates = @(foreach ($config in Get-NetIPConfiguration) {
        if ($config.NetAdapter.Status -ne 'Up') { continue }
        if (-not $Address -and ($config.InterfaceAlias -match 'vEthernet|WSL|VMware|VirtualBox|Bluetooth|VPN|Docker' -or
            -not $config.IPv4DefaultGateway)) { continue }
        foreach ($ip in $config.IPv4Address) {
            if ((Test-LanIPv4 $ip.IPAddress) -and (-not $Address -or $Address -eq $ip.IPAddress)) {
                $profile = Get-NetConnectionProfile -InterfaceIndex $config.InterfaceIndex -ErrorAction SilentlyContinue
                [PSCustomObject]@{
                    IPAddress = $ip.IPAddress; InterfaceIndex = $config.InterfaceIndex
                    InterfaceAlias = $config.InterfaceAlias
                    Category = if ($profile) { [string]$profile.NetworkCategory } else { 'Desconhecida' }
                }
            }
        }
    })
    if ($candidates.Count -eq 0) { throw 'IPv4 local nao encontrado. Conecte o PC ao Wi-Fi/Ethernet e confira ipconfig; use -Endereco <IPv4-do-PC> se necessario.' }
    if ($candidates.Count -gt 1) { throw "Mais de uma rede ativa ($($candidates.IPAddress -join ', ')). Escolha a mesma do celular com -Endereco <IPv4-do-PC>." }
    return $candidates[0]
}

function Get-AppBackendUrl($State, [bool]$UseLan, [string]$Address) {
    if (-not $UseLan) { return 'http://127.0.0.1:8080' }
    if ($State.apiAddress -ne '0.0.0.0') { throw 'API restrita ao computador. Execute .\testar.cmd api -Rede antes de gerar/instalar o APK de rede.' }
    $network = Resolve-LanAddress $Address
    return "http://$($network.IPAddress):$($State.apiPort)"
}

function Show-LanInstructions($State, [string]$Address) {
    $network = Resolve-LanAddress $Address
    $url = "http://$($network.IPAddress):$($State.apiPort)"
    Write-Host "Rede: $($network.InterfaceAlias) | Perfil: $($network.Category) | URL: $url"
    Write-Host "No navegador do celular: $url/api/v1/health"
    Write-Host 'HTTP 401 nesse endereco confirma que chegou a API (a rota exige autenticacao). Nao informe a chave administrativa no celular.'
    Write-Host 'No Windows, em PowerShell COMO ADMINISTRADOR, se esta for sua rede de confianca:'
    if ($network.Category -ne 'Private') {
        Write-Host "  Set-NetConnectionProfile -InterfaceIndex $($network.InterfaceIndex) -NetworkCategory Private"
    }
    $rule = "LinkHealth-Testes-$script:Instance"
    Write-Host 'Libere apenas a API para a sub-rede local. Se a regra ja existir, confira-a antes de criar outra:'
    Write-Host "  Get-NetFirewallRule -Name '$rule' -ErrorAction SilentlyContinue"
    Write-Host "  New-NetFirewallRule -Name '$rule' -DisplayName 'Link Health - API de testes' -Direction Inbound -Action Allow -Protocol TCP -LocalPort $($State.apiPort) -Profile Private -RemoteAddress LocalSubnet"
    Write-Host 'Nenhuma regra de firewall ou categoria de rede e alterada automaticamente. Nao abra a porta do PostgreSQL.'
}
