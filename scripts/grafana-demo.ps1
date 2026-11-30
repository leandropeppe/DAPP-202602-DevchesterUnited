[CmdletBinding()]
param(
    [string]$BaseUrl = "http://localhost:18080"
)

# Demostracion interactiva de Market Economic Intelligence.
# Compatible con Windows PowerShell 5.1 y PowerShell 7+. No reintenta compras.

$ErrorActionPreference = "Stop"

$script:ProjectRoot = Split-Path -Parent $PSScriptRoot
$script:ComposeFile = Join-Path $script:ProjectRoot "backend/docker/observability-compose.yml"
$script:CollectorService = "collector-probe"
$script:MetricsUrl = "http://backend:8081/actuator/prometheus"
$script:DemoQuantity = 1
$script:MetricNames = @(
    "devchester_market_purchases_total",
    "devchester_market_tokens_traded_total",
    "devchester_market_trade_volume_total"
)

function Write-DemoHeader {
    param([string]$Message)
    Write-Host ""
    Write-Host ("=" * 72) -ForegroundColor Cyan
    Write-Host $Message -ForegroundColor Cyan
    Write-Host ("=" * 72) -ForegroundColor Cyan
}

function Write-DemoSuccess {
    param([string]$Message)
    Write-Host "OK  $Message" -ForegroundColor Green
}

function Write-DemoWait {
    param([string]$Message)
    Write-Host "AVISO  $Message" -ForegroundColor Yellow
}

function Write-DemoError {
    param([string]$Message)
    Write-Host "ERROR  $Message" -ForegroundColor Red
}

function Stop-Demo {
    param([string]$Message)
    throw $Message
}

function Assert-Condition {
    param(
        [bool]$Condition,
        [string]$Message
    )

    if (-not $Condition) {
        Stop-Demo $Message
    }
}

function ConvertTo-DecimalInvariant {
    param(
        [AllowNull()]
        [object]$Value,
        [string]$Description
    )

    if ($null -eq $Value) {
        Stop-Demo "La propiedad '$Description' esta ausente; no se puede convertir un valor nulo a decimal."
    }

    $typeName = $Value.GetType().FullName
    if ($Value -is [System.IFormattable]) {
        $text = $Value.ToString($null, [System.Globalization.CultureInfo]::InvariantCulture)
    } else {
        $text = ([string]$Value).Trim()
    }
    $parsed = [decimal]0
    $style = [System.Globalization.NumberStyles]::Float
    $culture = [System.Globalization.CultureInfo]::InvariantCulture
    if ([string]::IsNullOrWhiteSpace($text) -or
            -not [decimal]::TryParse($text, $style, $culture, [ref]$parsed)) {
        Stop-Demo "La propiedad '$Description' recibio el tipo '$typeName' y no contiene un decimal JSON/Prometheus valido."
    }
    return $parsed
}

function ConvertTo-Int64Invariant {
    param(
        [AllowNull()]
        [object]$Value,
        [string]$Description
    )

    if ($null -eq $Value) {
        Stop-Demo "La propiedad '$Description' esta ausente; no se puede convertir un valor nulo a entero."
    }

    $typeName = $Value.GetType().FullName
    if ($Value -is [System.IFormattable]) {
        $text = $Value.ToString($null, [System.Globalization.CultureInfo]::InvariantCulture)
    } else {
        $text = ([string]$Value).Trim()
    }
    $parsed = [long]0
    $style = [System.Globalization.NumberStyles]::Integer
    $culture = [System.Globalization.CultureInfo]::InvariantCulture
    if ([string]::IsNullOrWhiteSpace($text) -or
            -not [long]::TryParse($text, $style, $culture, [ref]$parsed)) {
        Stop-Demo "La propiedad '$Description' recibio el tipo '$typeName' y no contiene un entero JSON valido."
    }
    return $parsed
}

function Get-PropertyValue {
    param(
        [object]$Object,
        [string]$Name,
        [string]$Description
    )

    if ($null -eq $Object -or $null -eq $Object.PSObject.Properties[$Name]) {
        Stop-Demo "$Description no contiene '$Name'."
    }
    return $Object.PSObject.Properties[$Name].Value
}

function Get-SafeHttpErrorDetail {
    param([object]$Response)

    if ($null -eq $Response) {
        return ""
    }

    $content = $null
    try {
        # PowerShell 7 expone HttpResponseMessage.Content; Windows PowerShell 5.1,
        # HttpWebResponse.GetResponseStream(). Solo se procesa JSON de error conocido.
        if ($null -ne $Response.PSObject.Properties["Content"] -and $null -ne $Response.Content) {
            $content = $Response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        } elseif ($null -ne $Response.PSObject.Methods["GetResponseStream"]) {
            $stream = $Response.GetResponseStream()
            if ($null -ne $stream) {
                $reader = New-Object System.IO.StreamReader($stream)
                try { $content = $reader.ReadToEnd() } finally { $reader.Dispose(); $stream.Dispose() }
            }
        }
    } catch {
        return ""
    }

    if ([string]::IsNullOrWhiteSpace($content)) {
        return ""
    }

    try {
        $errorBody = $content | ConvertFrom-Json
    } catch {
        return ""
    }

    $details = @()
    if ($null -ne $errorBody.message -and -not [string]::IsNullOrWhiteSpace([string]$errorBody.message)) {
        $message = ([string]$errorBody.message -replace "[\r\n]+", " ").Trim()
        $details += $message.Substring(0, [Math]::Min($message.Length, 240))
    }
    if ($null -ne $errorBody.errors) {
        foreach ($validationError in @($errorBody.errors) | Select-Object -First 5) {
            if ($null -eq $validationError) { continue }
            $field = ([string]$validationError.field -replace "[^a-zA-Z0-9_-]", "").Trim()
            $issue = ([string]$validationError.issue -replace "[\r\n]+", " ").Trim()
            if (-not [string]::IsNullOrWhiteSpace($field) -and -not [string]::IsNullOrWhiteSpace($issue)) {
                $details += ("{0}: {1}" -f $field, $issue.Substring(0, [Math]::Min($issue.Length, 240)))
            }
        }
    }
    return ($details -join "; ")
}

function Invoke-ApiRequest {
    param(
        [string]$Stage,
        [string]$Name,
        [string]$Method,
        [string]$Uri,
        [hashtable]$Headers,
        [object]$Payload,
        [int[]]$ExpectedStatus = @(200)
    )

    $request = @{
        Uri = $Uri
        Method = $Method
        ErrorAction = "Stop"
    }
    if ($PSVersionTable.PSVersion.Major -lt 6) {
        $request.UseBasicParsing = $true
    }
    if ($null -ne $Headers) {
        $request.Headers = $Headers
    }
    if ($null -ne $Payload) {
        $request.ContentType = "application/json"
        $request.Body = ($Payload | ConvertTo-Json -Depth 8 -Compress)
    }

    try {
        $response = Invoke-WebRequest @request
    } catch {
        $status = $null
        $safeDetail = ""
        if ($null -ne $_.Exception.Response) {
            $httpResponse = $_.Exception.Response
            try { $status = [int]$httpResponse.StatusCode } catch { $status = $null }
            $safeDetail = Get-SafeHttpErrorDetail $httpResponse
        }
        $statusText = if ($null -eq $status) { "sin respuesta HTTP" } else { "HTTP $status" }
        $detailText = if ([string]::IsNullOrWhiteSpace($safeDetail)) { "" } else { " Detalle seguro: $safeDetail." }
        Stop-Demo "${Stage}: $Name no pudo completarse ($statusText).$detailText No se reintento la solicitud."
    }

    if ($ExpectedStatus -notcontains [int]$response.StatusCode) {
        Stop-Demo "${Stage}: $Name devolvio HTTP $($response.StatusCode); se esperaba $($ExpectedStatus -join ', ')."
    }

    try {
        $body = $response.Content | ConvertFrom-Json
    } catch {
        Stop-Demo "${Stage}: $Name no devolvio JSON valido."
    }
    if ($null -eq $body -or $body.status -ne "success" -or $null -eq $body.data) {
        Stop-Demo "${Stage}: $Name no devolvio el envelope funcional esperado."
    }
    return $body.data
}

function Test-BackendAvailability {
    $uri = "$BaseUrl/api/v1/market/players?page=1&limit=1"
    $request = @{ Uri = $uri; Method = "GET"; ErrorAction = "Stop" }
    if ($PSVersionTable.PSVersion.Major -lt 6) {
        $request.UseBasicParsing = $true
    }

    try {
        $response = Invoke-WebRequest @request
        Assert-Condition ($response.StatusCode -ge 200 -and $response.StatusCode -lt 500) "El backend respondio con HTTP $($response.StatusCode)."
    } catch {
        $status = $null
        if ($null -ne $_.Exception.Response) {
            try { $status = [int]$_.Exception.Response.StatusCode } catch { $status = $null }
        }
        if ($status -notin @(401, 403)) {
            Stop-Demo "No se pudo verificar la disponibilidad de $BaseUrl."
        }
    }
    Write-DemoSuccess "Backend disponible en $BaseUrl."
}

function Get-CollectorMetricsText {
    Assert-Condition (Test-Path -LiteralPath $script:ComposeFile) "No existe el Compose de observabilidad: $script:ComposeFile"
    Assert-Condition ($null -ne (Get-Command docker -ErrorAction SilentlyContinue)) "Docker no esta disponible en PATH."

    $output = @(& docker compose -f $script:ComposeFile exec -T $script:CollectorService curl `
        --silent --show-error --fail --connect-timeout 5 --max-time 10 $script:MetricsUrl 2>&1)
    if ($LASTEXITCODE -ne 0) {
        Stop-Demo "collector-probe no pudo consultar Actuator. Verifique que Docker Compose y el servicio collector-probe esten en ejecucion."
    }

    $metrics = ($output -join "`n").Trim()
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($metrics)) "Actuator devolvio metricas vacias al collector-probe."
    return $metrics
}

function Get-PrometheusCounter {
    param(
        [string]$Metrics,
        [string]$MetricName,
        [ValidateSet("primary", "p2p")][string]$Market
    )

    $escapedMetric = [regex]::Escape($MetricName)
    $escapedMarket = [regex]::Escape($Market)
    $lines = @($Metrics -split "`r?`n" | Where-Object {
        $_ -match "^${escapedMetric}\{[^}]*market=\`"${escapedMarket}\`"[^}]*\}\s+"
    })
    Assert-Condition ($lines.Count -eq 1) "No se encontro una unica serie $MetricName para market=$Market."

    $valueMatch = [regex]::Match($lines[0], "\}\s+(?<value>[-+]?\d+(?:\.\d+)?(?:[eE][-+]?\d+)?)")
    Assert-Condition $valueMatch.Success "La serie $MetricName para market=$Market no contiene un valor numerico."
    return ConvertTo-DecimalInvariant $valueMatch.Groups["value"].Value "$MetricName/$Market"
}

function Get-EconomicCounters {
    $metrics = Get-CollectorMetricsText
    return [pscustomobject]@{
        PurchasesPrimary = Get-PrometheusCounter $metrics "devchester_market_purchases_total" "primary"
        PurchasesP2p = Get-PrometheusCounter $metrics "devchester_market_purchases_total" "p2p"
        TokensPrimary = Get-PrometheusCounter $metrics "devchester_market_tokens_traded_total" "primary"
        TokensP2p = Get-PrometheusCounter $metrics "devchester_market_tokens_traded_total" "p2p"
        VolumePrimary = Get-PrometheusCounter $metrics "devchester_market_trade_volume_total" "primary"
        VolumeP2p = Get-PrometheusCounter $metrics "devchester_market_trade_volume_total" "p2p"
    }
}

function Show-EconomicCounters {
    param(
        [object]$Counters,
        [string]$Title
    )

    Write-Host $Title -ForegroundColor Cyan
    @(
        [pscustomobject]@{ Indicador = "Compras"; Primary = $Counters.PurchasesPrimary; P2P = $Counters.PurchasesP2p }
        [pscustomobject]@{ Indicador = "Tokens negociados"; Primary = $Counters.TokensPrimary; P2P = $Counters.TokensP2p }
        [pscustomobject]@{ Indicador = "Volumen (creditos virtuales)"; Primary = $Counters.VolumePrimary; P2P = $Counters.VolumeP2p }
    ) | Format-Table -AutoSize | Out-Host
}

function Get-CounterDelta {
    param([object]$Start, [object]$End)

    return [pscustomobject]@{
        PurchasesPrimary = $End.PurchasesPrimary - $Start.PurchasesPrimary
        PurchasesP2p = $End.PurchasesP2p - $Start.PurchasesP2p
        TokensPrimary = $End.TokensPrimary - $Start.TokensPrimary
        TokensP2p = $End.TokensP2p - $Start.TokensP2p
        VolumePrimary = $End.VolumePrimary - $Start.VolumePrimary
        VolumeP2p = $End.VolumeP2p - $Start.VolumeP2p
    }
}

function Test-DecimalEquals {
    param([decimal]$Actual, [decimal]$Expected)
    return [System.Math]::Abs([decimal]($Actual - $Expected)) -le [decimal]0.000001
}

function Get-VerificationRows {
    param(
        [object]$Initial,
        [object]$Final,
        [object]$ExpectedIncrease
    )

    $definitions = @(
        @{ Label = "Compras"; Market = "primary"; Property = "PurchasesPrimary"; Unit = "compras" }
        @{ Label = "Compras"; Market = "p2p"; Property = "PurchasesP2p"; Unit = "compras" }
        @{ Label = "Tokens negociados"; Market = "primary"; Property = "TokensPrimary"; Unit = "tokens" }
        @{ Label = "Tokens negociados"; Market = "p2p"; Property = "TokensP2p"; Unit = "tokens" }
        @{ Label = "Volumen negociado"; Market = "primary"; Property = "VolumePrimary"; Unit = "creditos virtuales" }
        @{ Label = "Volumen negociado"; Market = "p2p"; Property = "VolumeP2p"; Unit = "creditos virtuales" }
    )

    $rows = @()
    foreach ($definition in $definitions) {
        $property = $definition.Property
        $initialValue = [decimal]$Initial.$property
        $finalValue = [decimal]$Final.$property
        $expected = [decimal]$ExpectedIncrease.$property
        $observed = $finalValue - $initialValue
        $rows += [pscustomobject]@{
            Indicador = $definition.Label
            Mercado = $definition.Market
            Inicial = $initialValue
            Final = $finalValue
            Esperado = "$expected $($definition.Unit)"
            Observado = "$observed $($definition.Unit)"
            Resultado = if (Test-DecimalEquals $observed $expected) { "PASS" } else { "FAIL" }
        }
    }
    return $rows
}

function Show-VerificationRows {
    param([object[]]$Rows, [string]$Title)
    Write-Host $Title -ForegroundColor Cyan
    $Rows | Format-Table -AutoSize | Out-Host
    foreach ($row in $Rows) {
        if ($row.Resultado -eq "PASS") {
            Write-DemoSuccess "$($row.Indicador) / $($row.Mercado): $($row.Resultado)"
        } else {
            Write-DemoError "$($row.Indicador) / $($row.Mercado): $($row.Resultado)"
        }
    }
}

function Wait-For-Prometheus {
    param([string]$Reason)
    Write-DemoWait "$Reason Se esperaran 30 segundos (dos ciclos de scrape de 15 s)."
    Start-Sleep -Seconds 30
}

function Wait-For-User {
    param([string]$Message)
    Write-DemoWait $Message
    $null = Read-Host "Presione ENTER para continuar"
}

function New-DemoRun {
    $suffix = (Get-Date).ToUniversalTime().ToString("yyyyMMddHHmmssfff") + (Get-Random -Minimum 10000 -Maximum 99999)
    $password = "DemoA${suffix}z9"
    # La politica strict admite exclusivamente [a-z0-9] y un maximo de 30 caracteres.
    # Los prefijos de tres caracteres dejan los usernames en 25 caracteres para este sufijo.
    $run = [pscustomobject]@{
        Suffix = $suffix
        Password = $password
        BuyerUsername = "gdb$suffix"
        BuyerEmail = "gdb$suffix@example.test"
        SellerUsername = "gds$suffix"
        SellerEmail = "gds$suffix@example.test"
        SellerSeedKey = "grafana-$suffix-seller-seed"
        BuyerPrimaryKey = "grafana-$suffix-buyer-primary"
        P2pOfferKey = "grafana-$suffix-p2p-offer"
        P2pPurchaseKey = "grafana-$suffix-p2p-purchase"
    }
    foreach ($username in @($run.BuyerUsername, $run.SellerUsername)) {
        Assert-Condition ($username -match "^[a-z0-9]{3,30}$") "El generador produjo un username incompatible con la politica strict."
    }
    foreach ($email in @($run.BuyerEmail, $run.SellerEmail)) {
        Assert-Condition ($email.Length -le 254 -and $email -match "^[^@\s]+@[^@\s]+\.[^@\s]+$") "El generador produjo un email invalido."
    }
    Assert-Condition ($run.Password.Length -ge 8 -and $run.Password.Length -le 72 -and
        $run.Password -match "[A-Z]" -and $run.Password -match "[a-z]" -and $run.Password -match "\d") "El generador produjo una contrasena incompatible."
    return $run
}

function Test-CurrentMarketQuote {
    param([object]$Player)

    if ($null -eq $Player -or [string]::IsNullOrWhiteSpace([string]$Player.quote_id) -or
            $null -eq $Player.quote_version -or $null -eq $Player.price_per_token -or
            [string]$Player.quote_availability -ne "CURRENT" -or
            [string]$Player.quote_status -ne "VALID" -or $null -eq $Player.valid_from) {
        return $false
    }
    try {
        $now = [DateTimeOffset]::UtcNow
        $validFrom = [DateTimeOffset]::Parse([string]$Player.valid_from,
            [System.Globalization.CultureInfo]::InvariantCulture)
        if ($now -lt $validFrom) { return $false }
        if ($null -ne $Player.valid_until) {
            $validUntil = [DateTimeOffset]::Parse([string]$Player.valid_until,
                [System.Globalization.CultureInfo]::InvariantCulture)
            if ($now -ge $validUntil) { return $false }
        }
        return $true
    } catch {
        return $false
    }
}

function Get-DemoPlayerSelection {
    param(
        [object[]]$Players,
        [decimal]$BuyerCredit,
        [decimal]$SellerCredit,
        [long]$RequiredTokens
    )

    $operable = @($Players | Where-Object { $null -ne $_ -and $_.operable -eq $true })
    $withQuote = @($Players | Where-Object {
        $null -ne $_ -and -not [string]::IsNullOrWhiteSpace([string]$_.quote_id) -and
        $null -ne $_.quote_version -and $null -ne $_.price_per_token
    })
    $operableWithCurrentQuote = @($operable | Where-Object { Test-CurrentMarketQuote $_ })
    $inventorySufficient = @()
    $sellerCreditCompatible = @()
    $buyerPrimaryCompatible = @()
    $buyerCombinedCompatible = @()
    $eligible = @()

    foreach ($player in $Players) {
        if ($null -eq $player) { continue }

        # Los jugadores sin cotizacion actual pueden tener campos nulos por contrato.
        # Se excluyen como candidatos, sin convertir esos nulos a cero.
        if ($player.operable -ne $true -or -not (Test-CurrentMarketQuote $player)) { continue }

        $availableTokens = ConvertTo-Int64Invariant $player.tokens_available "data.players[].tokens_available"
        $candidatePrice = ConvertTo-DecimalInvariant $player.price_per_token "data.players[].price_per_token"
        $quoteVersion = ConvertTo-Int64Invariant $player.quote_version "data.players[].quote_version"
        if ($availableTokens -lt $RequiredTokens -or $candidatePrice -le 0 -or $quoteVersion -le 0) { continue }
        $inventorySufficient += $player
        if (($candidatePrice * 2) -gt $SellerCredit) { continue }
        $sellerCreditCompatible += $player
        if ($candidatePrice -gt $BuyerCredit) { continue }
        $buyerPrimaryCompatible += $player
        # Para reutilizar el mismo jugador: el comprador debe poder afrontar una compra
        # primaria y una P2P de un token a la cotizacion actual; el importe P2P final
        # sigue validandose contra la cotizacion oficial al confirmar.
        if (($candidatePrice * 2) -gt $BuyerCredit) { continue }
        $buyerCombinedCompatible += $player
        $eligible += $player
    }

    $validPrices = @($operableWithCurrentQuote | ForEach-Object {
        ConvertTo-DecimalInvariant $_.price_per_token "data.players[].price_per_token"
    })
    return [pscustomobject]@{
        Player = @($eligible | Select-Object -First 1)[0]
        TotalPlayers = $Players.Count
        Operable = $operable.Count
        WithQuote = $withQuote.Count
        WithCurrentQuote = $operableWithCurrentQuote.Count
        InventorySufficient = $inventorySufficient.Count
        SellerCreditCompatible = $sellerCreditCompatible.Count
        BuyerPrimaryCompatible = $buyerPrimaryCompatible.Count
        BuyerCombinedCompatible = $buyerCombinedCompatible.Count
        Eligible = $eligible.Count
        MinimumPrice = if ($validPrices.Count -gt 0) { ($validPrices | Measure-Object -Minimum).Minimum } else { $null }
        MaximumPrice = if ($validPrices.Count -gt 0) { ($validPrices | Measure-Object -Maximum).Maximum } else { $null }
    }
}

function Get-AllMarketPlayers {
    param([hashtable]$Headers)

    $firstPage = Invoke-ApiRequest "Preparacion" "catalogo de mercado (pagina 1)" "GET" `
        "$BaseUrl/api/v1/market/players?page=1&limit=100" $Headers $null
    $pagination = Get-PropertyValue $firstPage "pagination" "Catalogo de mercado"
    $totalPages = ConvertTo-Int64Invariant (Get-PropertyValue $pagination "total_pages" "Paginacion del catalogo") "data.pagination.total_pages"
    $totalRecords = ConvertTo-Int64Invariant (Get-PropertyValue $pagination "total_records" "Paginacion del catalogo") "data.pagination.total_records"
    Assert-Condition ($totalPages -ge 1) "La paginacion del catalogo informa una cantidad de paginas invalida."

    $players = @(Get-PropertyValue $firstPage "players" "Catalogo de mercado")
    for ($page = 2; $page -le $totalPages; $page++) {
        $nextPage = Invoke-ApiRequest "Preparacion" "catalogo de mercado (pagina $page)" "GET" `
            "$BaseUrl/api/v1/market/players?page=$page&limit=100" $Headers $null
        $players += @(Get-PropertyValue $nextPage "players" "Catalogo de mercado")
    }
    return [pscustomobject]@{ Players = $players; PagesConsulted = $totalPages; TotalRecords = $totalRecords }
}

function Show-PlayerSelectionDiagnostics {
    param(
        [object]$Selection,
        [long]$PagesConsulted,
        [long]$TotalRecords,
        [decimal]$BuyerCredit,
        [decimal]$SellerCredit
    )

    Write-Host "Diagnostico de disponibilidad del catalogo:" -ForegroundColor Yellow
    @(
        [pscustomobject]@{ Medida = "Registros declarados / recibidos"; Valor = "$TotalRecords / $($Selection.TotalPlayers)" }
        [pscustomobject]@{ Medida = "Paginas consultadas"; Valor = $PagesConsulted }
        [pscustomobject]@{ Medida = "Jugadores operables"; Valor = $Selection.Operable }
        [pscustomobject]@{ Medida = "Jugadores con cotizacion"; Valor = $Selection.WithQuote }
        [pscustomobject]@{ Medida = "Operables con cotizacion vigente"; Valor = $Selection.WithCurrentQuote }
        [pscustomobject]@{ Medida = "Inventario suficiente (>= 3)"; Valor = $Selection.InventorySufficient }
        [pscustomobject]@{ Medida = "Precio compatible vendedor (2 tokens)"; Valor = $Selection.SellerCreditCompatible }
        [pscustomobject]@{ Medida = "Precio compatible comprador (primaria)"; Valor = $Selection.BuyerPrimaryCompatible }
        [pscustomobject]@{ Medida = "Precio compatible comprador (primaria + P2P)"; Valor = $Selection.BuyerCombinedCompatible }
        [pscustomobject]@{ Medida = "Precio minimo/maximo vigente"; Valor = if ($null -eq $Selection.MinimumPrice) { "sin cotizaciones vigentes" } else { "$($Selection.MinimumPrice) / $($Selection.MaximumPrice) creditos virtuales" } }
        [pscustomobject]@{ Medida = "Creditos comprador / vendedor"; Valor = "$BuyerCredit / $SellerCredit" }
        [pscustomobject]@{ Medida = "Candidatos elegibles"; Valor = $Selection.Eligible }
    ) | Format-Table -AutoSize | Out-Host
}

function Invoke-Demo {
    Write-DemoHeader "G04-F - Demostracion Grafana / Market Economic Intelligence"
    Write-Host "API: $BaseUrl" -ForegroundColor Cyan
    Write-Host "Grafana: http://127.0.0.1:3000" -ForegroundColor Cyan
    Write-Host "No se mostraran contrasenas ni JWT. No se reintentan compras." -ForegroundColor Yellow

    $run = New-DemoRun

    Write-DemoHeader "ETAPA 1 - PREPARACION"
    Test-BackendAvailability

    $registerBuyer = Invoke-ApiRequest "Preparacion" "registro de comprador" "POST" "$BaseUrl/api/v1/auth/register" $null @{
        username = $run.BuyerUsername; email = $run.BuyerEmail; password = $run.Password
    } @(201)
    Assert-Condition (-not [string]::IsNullOrWhiteSpace([string](Get-PropertyValue $registerBuyer "id" "Registro comprador"))) "El comprador no recibio identificador."

    $registerSeller = Invoke-ApiRequest "Preparacion" "registro de vendedor" "POST" "$BaseUrl/api/v1/auth/register" $null @{
        username = $run.SellerUsername; email = $run.SellerEmail; password = $run.Password
    } @(201)
    Assert-Condition (-not [string]::IsNullOrWhiteSpace([string](Get-PropertyValue $registerSeller "id" "Registro vendedor"))) "El vendedor no recibio identificador."
    Write-DemoSuccess "Usuarios sinteticos exclusivos registrados."

    $buyerLogin = Invoke-ApiRequest "Preparacion" "autenticacion de comprador" "POST" "$BaseUrl/api/v1/auth/login" $null @{
        username = $run.BuyerUsername; password = $run.Password
    }
    $sellerLogin = Invoke-ApiRequest "Preparacion" "autenticacion de vendedor" "POST" "$BaseUrl/api/v1/auth/login" $null @{
        username = $run.SellerUsername; password = $run.Password
    }
    $buyerJwt = [string](Get-PropertyValue $buyerLogin "access_token" "Login comprador")
    $sellerJwt = [string](Get-PropertyValue $sellerLogin "access_token" "Login vendedor")
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($buyerJwt)) "No se recibio JWT de comprador."
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($sellerJwt)) "No se recibio JWT de vendedor."
    $buyerHeaders = @{ Authorization = "Bearer $buyerJwt" }
    $sellerHeaders = @{ Authorization = "Bearer $sellerJwt" }
    Write-DemoSuccess "Autenticacion completada (credenciales ocultas)."

    $buyerBalance = Invoke-ApiRequest "Preparacion" "saldo de comprador" "GET" "$BaseUrl/api/v1/market/balance" $buyerHeaders $null
    $sellerBalance = Invoke-ApiRequest "Preparacion" "saldo de vendedor" "GET" "$BaseUrl/api/v1/market/balance" $sellerHeaders $null
    $buyerCredit = ConvertTo-DecimalInvariant (Get-PropertyValue $buyerBalance "balance" "Saldo comprador") "data.balance (comprador)"
    $sellerCredit = ConvertTo-DecimalInvariant (Get-PropertyValue $sellerBalance "balance" "Saldo vendedor") "data.balance (vendedor)"
    Assert-Condition ($buyerCredit -gt 0 -and $sellerCredit -gt 0) "Los creditos iniciales no estan disponibles para ambos usuarios."
    Write-DemoSuccess "Creditos iniciales verificados para comprador y vendedor."

    $catalog = Get-AllMarketPlayers $buyerHeaders
    $selection = Get-DemoPlayerSelection $catalog.Players $buyerCredit $sellerCredit ($script:DemoQuantity * 3)
    if ($null -eq $selection.Player) {
        Show-PlayerSelectionDiagnostics $selection $catalog.PagesConsulted $catalog.TotalRecords $buyerCredit $sellerCredit
        Stop-Demo "No existe un jugador operable con inventario, cotizacion vigente y credito suficientes."
    }
    $selectedPlayer = $selection.Player
    $playerId = ([string]$selectedPlayer.id) -replace "^ply_", ""
    $seedQuoteId = [string]$selectedPlayer.quote_id
    $seedQuoteVersion = ConvertTo-Int64Invariant $selectedPlayer.quote_version "data.players[].quote_version (compra auxiliar)"
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($playerId)) "El jugador seleccionado no tiene identificador valido."
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($seedQuoteId) -and $seedQuoteVersion -gt 0) "El jugador seleccionado no tiene una cotizacion inicial utilizable."
    Write-DemoSuccess "Jugador operable seleccionado; sus identificadores permanecen ocultos."

    $seedPurchase = Invoke-ApiRequest "Preparacion" "compra auxiliar del vendedor" "POST" "$BaseUrl/api/v1/market/purchases" (@{
        Authorization = "Bearer $sellerJwt"; "Idempotency-Key" = $run.SellerSeedKey
    }) @{
        player_id = $playerId; quantity = 2; quote_id = $seedQuoteId; quote_version = $seedQuoteVersion
    }
    Assert-Condition (([string](Get-PropertyValue $seedPurchase "status" "Compra auxiliar")) -eq "CONFIRMED") "La compra auxiliar no quedo confirmada."
    Assert-Condition (-not [string]::IsNullOrWhiteSpace([string](Get-PropertyValue $seedPurchase "transaction_id" "Compra auxiliar"))) "La compra auxiliar no recibio identificador de transaccion."
    $seedQuantity = ConvertTo-DecimalInvariant (Get-PropertyValue $seedPurchase "quantity" "Compra auxiliar") "data.quantity (compra auxiliar)"
    $seedTotal = ConvertTo-DecimalInvariant (Get-PropertyValue $seedPurchase "total_amount" "Compra auxiliar") "data.total_amount (compra auxiliar)"
    Assert-Condition ($seedQuantity -eq 2) "La compra auxiliar no confirmo los dos tokens requeridos."
    Write-DemoSuccess "Compra auxiliar confirmada: $seedQuantity tokens; $seedTotal creditos virtuales."

    Wait-For-Prometheus "La compra auxiliar queda fuera de la linea base de la demostracion."
    $baseline = Get-EconomicCounters
    Show-EconomicCounters $baseline "Linea base leida desde Actuator mediante collector-probe:"
    Write-DemoSuccess "Preparacion exitosa. La compra auxiliar ya esta incluida en la linea base."
    Wait-For-User "Abra Grafana y, si es posible, fije un intervalo posterior a la compra auxiliar antes de continuar."

    Write-DemoHeader "ETAPA 2 - COMPRA PRIMARIA"
    $primaryQuote = Invoke-ApiRequest "Compra primaria" "cotizacion vigente" "GET" "$BaseUrl/api/v1/market/players/$playerId" $buyerHeaders $null
    Assert-Condition ((Get-PropertyValue $primaryQuote "operable" "Cotizacion primaria") -eq $true) "El jugador ya no esta operable para compra primaria."
    $primaryQuoteId = [string](Get-PropertyValue $primaryQuote "quote_id" "Cotizacion primaria")
    $primaryQuoteVersion = ConvertTo-Int64Invariant (Get-PropertyValue $primaryQuote "quote_version" "Cotizacion primaria") "data.quote_version (cotizacion primaria)"
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($primaryQuoteId) -and $primaryQuoteVersion -gt 0) "La respuesta primaria no contiene una cotizacion utilizable."

    $primaryPurchase = Invoke-ApiRequest "Compra primaria" "confirmacion de compra" "POST" "$BaseUrl/api/v1/market/purchases" (@{
        Authorization = "Bearer $buyerJwt"; "Idempotency-Key" = $run.BuyerPrimaryKey
    }) @{
        player_id = $playerId; quantity = $script:DemoQuantity; quote_id = $primaryQuoteId; quote_version = $primaryQuoteVersion
    }
    Assert-Condition (([string](Get-PropertyValue $primaryPurchase "status" "Compra primaria")) -eq "CONFIRMED") "La compra primaria no quedo confirmada."
    Assert-Condition (-not [string]::IsNullOrWhiteSpace([string](Get-PropertyValue $primaryPurchase "transaction_id" "Compra primaria"))) "La compra primaria no recibio identificador de transaccion."
    $primaryQuantity = ConvertTo-DecimalInvariant (Get-PropertyValue $primaryPurchase "quantity" "Compra primaria") "data.quantity (compra primaria)"
    $primaryTotal = ConvertTo-DecimalInvariant (Get-PropertyValue $primaryPurchase "total_amount" "Compra primaria") "data.total_amount (compra primaria)"
    Assert-Condition ($primaryQuantity -eq $script:DemoQuantity) "La compra primaria confirmo una cantidad distinta de la solicitada."
    Write-DemoSuccess "Compra primaria confirmada: $primaryQuantity token(es); $primaryTotal creditos virtuales."

    $afterPrimary = Get-EconomicCounters
    $primaryExpected = [pscustomobject]@{
        PurchasesPrimary = [decimal]1; PurchasesP2p = [decimal]0
        TokensPrimary = $primaryQuantity; TokensP2p = [decimal]0
        VolumePrimary = $primaryTotal; VolumeP2p = [decimal]0
    }
    $primaryRows = Get-VerificationRows $baseline $afterPrimary $primaryExpected
    Show-VerificationRows $primaryRows "Delta desde la linea base despues de la compra primaria:"
    Wait-For-Prometheus "Observe en Grafana los paneles del mercado primario."
    Wait-For-User "La etapa primaria esta terminada."

    Write-DemoHeader "ETAPA 3 - COMPRA P2P"
    $offer = Invoke-ApiRequest "Compra P2P" "publicacion de oferta" "POST" "$BaseUrl/api/v1/market/p2p/offers" (@{
        Authorization = "Bearer $sellerJwt"; "Idempotency-Key" = $run.P2pOfferKey
    }) @{
        player_id = $playerId; quantity = $script:DemoQuantity
    }
    $offerId = [string](Get-PropertyValue $offer "offer_id" "Oferta P2P")
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($offerId)) "La oferta P2P no recibio identificador."
    $reservedQuantity = ConvertTo-DecimalInvariant (Get-PropertyValue $offer "reserved_quantity" "Oferta P2P") "data.reserved_quantity (oferta P2P)"
    Assert-Condition ($reservedQuantity -eq $script:DemoQuantity) "La oferta P2P no reservo la cantidad requerida."
    Write-DemoSuccess "Oferta P2P publicada y reservada."

    $offerBook = Invoke-ApiRequest "Compra P2P" "cotizacion oficial de oferta" "GET" "$BaseUrl/api/v1/market/p2p/offers?playerId=$playerId&status=PURCHASABLE&mine=false&page=1&limit=100" $buyerHeaders $null
    $offers = @(Get-PropertyValue $offerBook "offers" "Libro P2P")
    $purchasableOffer = $offers | Where-Object {
        ([string]$_.offer_id -eq $offerId) -and $_.purchasable -eq $true -and $null -ne $_.quote
    } | Select-Object -First 1
    Assert-Condition ($null -ne $purchasableOffer) "La oferta publicada no esta disponible como comprable para el comprador."
    $p2pQuoteId = [string](Get-PropertyValue $purchasableOffer.quote "quote_id" "Cotizacion P2P")
    $p2pQuoteVersion = ConvertTo-Int64Invariant (Get-PropertyValue $purchasableOffer.quote "version" "Cotizacion P2P") "data.offers[].quote.version (cotizacion P2P)"
    Assert-Condition (-not [string]::IsNullOrWhiteSpace($p2pQuoteId) -and $p2pQuoteVersion -gt 0) "La oferta P2P no contiene una cotizacion utilizable."

    $p2pPurchase = Invoke-ApiRequest "Compra P2P" "confirmacion de compra" "POST" "$BaseUrl/api/v1/market/p2p/offers/$offerId/purchases" (@{
        Authorization = "Bearer $buyerJwt"; "Idempotency-Key" = $run.P2pPurchaseKey
    }) @{
        quantity = $script:DemoQuantity; quote_id = $p2pQuoteId; quote_version = $p2pQuoteVersion
    }
    Assert-Condition (([string](Get-PropertyValue $p2pPurchase "operation_status" "Compra P2P")) -eq "CONFIRMED") "La compra P2P no quedo confirmada."
    Assert-Condition (-not [string]::IsNullOrWhiteSpace([string](Get-PropertyValue $p2pPurchase "trade_id" "Compra P2P"))) "La compra P2P no recibio identificador de transaccion."
    $p2pQuantity = ConvertTo-DecimalInvariant (Get-PropertyValue $p2pPurchase "quantity" "Compra P2P") "data.quantity (compra P2P)"
    $p2pTotal = ConvertTo-DecimalInvariant (Get-PropertyValue $p2pPurchase "total_amount" "Compra P2P") "data.total_amount (compra P2P)"
    Assert-Condition ($p2pQuantity -eq $script:DemoQuantity) "La compra P2P confirmo una cantidad distinta de la solicitada."
    Write-DemoSuccess "Compra P2P confirmada: $p2pQuantity token(es); $p2pTotal creditos virtuales."

    $afterP2p = Get-EconomicCounters
    $p2pExpected = [pscustomobject]@{
        PurchasesPrimary = [decimal]0; PurchasesP2p = [decimal]1
        TokensPrimary = [decimal]0; TokensP2p = $p2pQuantity
        VolumePrimary = [decimal]0; VolumeP2p = $p2pTotal
    }
    $p2pRows = Get-VerificationRows $afterPrimary $afterP2p $p2pExpected
    Show-VerificationRows $p2pRows "Delta desde la etapa primaria despues de la compra P2P:"
    Wait-For-Prometheus "Observe en Grafana los paneles P2P y la actividad temporal."

    Write-DemoHeader "ETAPA 4 - RESUMEN FINAL"
    $finalCounters = Get-EconomicCounters
    $totalExpected = [pscustomobject]@{
        PurchasesPrimary = [decimal]1; PurchasesP2p = [decimal]1
        TokensPrimary = $primaryQuantity; TokensP2p = $p2pQuantity
        VolumePrimary = $primaryTotal; VolumeP2p = $p2pTotal
    }
    $finalRows = Get-VerificationRows $baseline $finalCounters $totalExpected
    Show-VerificationRows $finalRows "Resumen desde la linea base (las compras auxiliares estan excluidas):"
    Write-Host ""
    Write-Host "Compra auxiliar de preparacion (no pertenece a la demostracion): $seedQuantity tokens; $seedTotal creditos virtuales." -ForegroundColor Yellow
    Write-Host "Las compras demostradas son una primaria y una P2P. Los creditos virtuales no representan moneda real." -ForegroundColor Yellow
    Write-Host "Grafana: http://127.0.0.1:3000" -ForegroundColor Cyan
    Write-Host "Seleccione un intervalo que incluya ambas compras demostradas; si es posible, inicie el rango despues de la compra auxiliar." -ForegroundColor Yellow
    Write-Host "Los paneles usan increase y rate: los bordes del intervalo y el scrape de 15 s pueden producir extrapolaciones." -ForegroundColor Yellow

    if (@($finalRows | Where-Object { $_.Resultado -eq "FAIL" }).Count -gt 0) {
        Stop-Demo "Una o mas verificaciones de contadores no coinciden. Revise el resumen y la disponibilidad de Actuator."
    }
    Write-DemoSuccess "Demostracion completada: todas las verificaciones observadas son PASS."
}

try {
    Invoke-Demo
} catch {
    Write-DemoError $_.Exception.Message
    exit 1
}
