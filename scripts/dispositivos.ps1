# Selecao explicita do destino. Nunca troca um celular nao autorizado por um emulador.
function Resolve-AdbDevice([string]$Output, [string]$RequestedSerial, [bool]$PhoneOnly) {
    $entries = @(foreach ($line in $Output -split '\r?\n') {
        if ($line -match '^(\S+)\s+(device|unauthorized|offline)(\s|$)') {
            [PSCustomObject]@{ Serial = $Matches[1]; Status = $Matches[2] }
        }
    })
    if ($RequestedSerial) {
        $requested = @($entries | Where-Object { $_.Serial -eq $RequestedSerial })
        if (-not $requested.Count) { throw "O dispositivo $RequestedSerial nao esta conectado. Confira cabo/Depuracao USB." }
        if ($PhoneOnly -and $RequestedSerial -match '^emulator-\d+$') {
            throw 'Use o serial do celular fisico com -Celular, nao o serial do emulador.'
        }
        $entries = $requested
    } elseif ($PhoneOnly) {
        $entries = @($entries | Where-Object { $_.Serial -notmatch '^emulator-\d+$' })
    }
    $unauthorized = @($entries | Where-Object { $_.Status -eq 'unauthorized' })
    if ($unauthorized.Count) {
        throw "Celular nao autorizado ($($unauthorized.Serial -join ', ')). Desbloqueie o aparelho e aceite 'Permitir depuracao USB?'. Se o aviso nao aparecer, desconecte/reconecte o USB; em Opcoes do desenvolvedor, revogue as autorizacoes de depuracao USB e tente novamente. Nenhum aplicativo foi instalado."
    }
    $offlineDevices = @($entries | Where-Object { $_.Status -eq 'offline' })
    if ($offlineDevices.Count) {
        throw "Dispositivo offline ($($offlineDevices.Serial -join ', ')). Reconecte o celular ou reinicie o emulador. Para escolher outro dispositivo pronto, use -Serial <serial>."
    }
    $ready = @($entries | Where-Object { $_.Status -eq 'device' })
    if ($ready.Count -gt 1) {
        throw "Ha mais de um dispositivo. Use .\testar.cmd app -Rede -Celular ou -Serial <serial>. Disponiveis: $($ready.Serial -join ', ')"
    }
    if ($ready.Count -eq 1) { return $ready[0].Serial }
    if ($PhoneOnly) { throw 'Nenhum celular autorizado foi encontrado. Confira Depuracao USB, o cabo de dados e a autorizacao na tela do aparelho. O emulador nao sera aberto com -Celular.' }
    return $null # modo normal continua podendo abrir um emulador quando nao ha dispositivo
}
