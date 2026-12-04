param(
    [string]$BaseUri = 'http://localhost:8095',
    [string]$PrometheusUri = 'http://localhost:9095',
    [string]$GrafanaUri = 'http://localhost:3005',
    [string]$EnvironmentFile = 'data/verification/review.env',
    [switch]$RestartReviewContainers
)

# This smoke test creates synthetic data. Default ports/container names target only
# the isolated review stack described in docs/DOCKER.md, never the main database.
$ErrorActionPreference = 'Stop'
$configuration = @{}
foreach ($line in Get-Content -LiteralPath $EnvironmentFile) {
    if ($line -match '^([^#=]+)=(.*)$') { $configuration[$matches[1]] = $matches[2] }
}

function Assert-Check([bool]$Condition, [string]$Message) {
    if (-not $Condition) { throw $Message }
    Write-Output "PASS: $Message"
}

function Get-Csrf($Session, [string]$Path = '/login') {
    $page = Invoke-WebRequest "$BaseUri$Path" -WebSession $Session -TimeoutSec 15
    $token = [regex]::Match($page.Content, 'name="_csrf" content="([^"]+)"').Groups[1].Value
    if (-not $token) { throw 'The response did not supply a CSRF token.' }
    return [Net.WebUtility]::HtmlDecode($token)
}

function Connect-Account([string]$Email, [string]$Password, [string]$LandingPage) {
    $session = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
    $token = Get-Csrf $session
    Invoke-WebRequest "$BaseUri/login" -Method Post -WebSession $session -Body @{
        email = $Email; password = $Password; _csrf = $token
    } -TimeoutSec 20 | Out-Null
    $token = Get-Csrf $session $LandingPage
    return [pscustomobject]@{ Session = $session; Headers = @{ 'X-CSRF-TOKEN' = $token } }
}

function Send-Json($Account, [string]$Path, $Body, [string]$Method = 'POST') {
    $parameters = @{
        Uri = "$BaseUri$Path"; Method = $Method; WebSession = $Account.Session
        Headers = $Account.Headers; TimeoutSec = 20
    }
    if ($null -ne $Body) { $parameters.ContentType = 'application/json'; $parameters.Body = $Body | ConvertTo-Json -Compress }
    return Invoke-RestMethod @parameters
}

function Wait-App {
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        try {
            $page = Invoke-WebRequest "$BaseUri/" -TimeoutSec 3
            if ($page.StatusCode -eq 200) { return }
        } catch { }
        Start-Sleep -Seconds 2
    }
    throw 'The application did not become ready within the smoke-test timeout.'
}

# A dependency-free, valid seven-page PDF fixture with no personal content.
$pdfPath = [IO.Path]::GetFullPath('target/compose-review.pdf')
New-Item -ItemType Directory -Path (Split-Path -Parent $pdfPath) -Force | Out-Null
$pdfObjects = [Collections.Generic.List[string]]::new()
$pdfObjects.Add('<< /Type /Catalog /Pages 2 0 R >>')
$pdfObjects.Add('<< /Type /Pages /Kids [3 0 R 4 0 R 5 0 R 6 0 R 7 0 R 8 0 R 9 0 R] /Count 7 >>')
for ($page = 0; $page -lt 7; $page++) { $pdfObjects.Add('<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >>') }
$pdf = [Text.StringBuilder]::new("%PDF-1.4`n")
$offsets = [Collections.Generic.List[int]]::new()
for ($index = 0; $index -lt $pdfObjects.Count; $index++) {
    $offsets.Add($pdf.Length)
    [void]$pdf.Append("$($index + 1) 0 obj`n$($pdfObjects[$index])`nendobj`n")
}
$xref = $pdf.Length
[void]$pdf.Append("xref`n0 10`n0000000000 65535 f `n")
foreach ($offset in $offsets) { [void]$pdf.Append($offset.ToString('D10') + " 00000 n `n") }
[void]$pdf.Append("trailer`n<< /Size 10 /Root 1 0 R >>`nstartxref`n$xref`n%%EOF`n")
[IO.File]::WriteAllBytes($pdfPath, [Text.Encoding]::ASCII.GetBytes($pdf.ToString()))

Wait-App
$customerEmail = 'compose-review-' + [guid]::NewGuid().ToString('N') + '@example.com'
$customerPassword = [guid]::NewGuid().ToString('N')
$registrationSession = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
$registrationToken = Get-Csrf $registrationSession '/register'
$registration = Invoke-RestMethod "$BaseUri/api/auth/register" -Method Post -WebSession $registrationSession -Headers @{
    'X-CSRF-TOKEN' = $registrationToken
} -ContentType 'application/json' -Body (@{fullName='Compose Review';email=$customerEmail;password=$customerPassword} | ConvertTo-Json -Compress)
Assert-Check ($registration.data.role -eq 'CUSTOMER') 'Customer registration on PostgreSQL'
$customer = Connect-Account $customerEmail $customerPassword '/customer/orders/new'
$upload = Invoke-RestMethod "$BaseUri/api/documents" -Method Post -WebSession $customer.Session -Headers $customer.Headers -Form @{file = Get-Item -LiteralPath $pdfPath}
Assert-Check ($upload.data.pageCount -eq 7) 'Real PDF upload counts seven pages'
$settings = @{colorMode='BLACK_AND_WHITE';paperSize='A4';printSides='SINGLE_SIDED';pageStart=2;pageEnd=4;copies=2;totalPdfPages=7}
$quote = Send-Json $customer '/api/pricing/quote' $settings
Assert-Check ([decimal]$quote.data.totalPrice -eq 18) 'Server quote is 18 BDT for pages 2-4 and two copies'
$settings.Remove('totalPdfPages'); $settings.documentId = $upload.data.id
$placed = Send-Json $customer '/api/orders' $settings
$orderId = [long]$placed.data.id
Assert-Check ($placed.data.orderStatus -eq 'PENDING') 'Order placement'

$operatorEmail = if ($configuration.OPERATOR_EMAIL) { $configuration.OPERATOR_EMAIL } else { 'operator@printmate.com' }
$operator = Connect-Account $operatorEmail $configuration.OPERATOR_PASSWORD '/operator/dashboard'
foreach ($action in @('accept','start-printing','ready')) {
    $result = Send-Json $operator "/api/operator/orders/$orderId/$action" $null
    Assert-Check $result.success "Operator action $action"
}
$code = $result.data.pickupCode
$completed = Send-Json $operator "/api/operator/orders/$orderId/verify-pickup" @{pickupCode=$code}
Assert-Check $completed.success 'Pickup verification and cash settlement'
$notifications = Invoke-RestMethod "$BaseUri/api/notifications" -WebSession $customer.Session
Assert-Check (@($notifications.data | Where-Object { $_.message.Contains($code) }).Count -eq 1) 'Customer receives pickup notification'
$adminEmail = if ($configuration.ADMIN_EMAIL) { $configuration.ADMIN_EMAIL } else { 'admin@printmate.com' }
$admin = Connect-Account $adminEmail $configuration.ADMIN_PASSWORD '/admin/dashboard'
$report = Invoke-RestMethod "$BaseUri/api/admin/reports/daily" -WebSession $admin.Session
Assert-Check (@($report.data.orders | Where-Object id -eq $orderId).Count -eq 1) 'Daily report contains completed paid order'

if ($RestartReviewContainers) {
    docker restart printmate-review-postgres printmate-review-app | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not restart the isolated review containers.' }
    Wait-App
    $customer = Connect-Account $customerEmail $customerPassword '/customer/orders'
}
$persisted = Invoke-RestMethod "$BaseUri/api/orders/$orderId" -WebSession $customer.Session
$orderCheck = if ($RestartReviewContainers) { 'Order and payment survive container restart' } else { 'Stored order is completed and paid' }
Assert-Check ($persisted.data.orderStatus -eq 'COMPLETED' -and $persisted.data.paymentStatus -eq 'PAID') $orderCheck
$downloadPath = [IO.Path]::GetFullPath('target/compose-review-download.pdf')
Invoke-WebRequest "$BaseUri/api/documents/$($upload.data.id)/download" -WebSession $customer.Session -OutFile $downloadPath
$documentCheck = if ($RestartReviewContainers) { 'Stored PDF survives restart without changing bytes' } else { 'Stored PDF download preserves the original bytes' }
Assert-Check ((Get-FileHash $pdfPath).Hash -eq (Get-FileHash $downloadPath).Hash) $documentCheck

$scrapeUp = $false
for ($attempt = 0; $attempt -lt 15; $attempt++) {
    $targets = Invoke-RestMethod "$PrometheusUri/api/v1/targets" -TimeoutSec 5
    $scrapeUp = @($targets.data.activeTargets | Where-Object { $_.labels.job -eq 'printmate-app' -and $_.health -eq 'up' }).Count -eq 1
    if ($scrapeUp) { break }
    Start-Sleep -Seconds 2
}
Assert-Check $scrapeUp 'Prometheus scrapes the application successfully'
$grafanaUser = if ($configuration.GRAFANA_ADMIN_USER) { $configuration.GRAFANA_ADMIN_USER } else { 'admin' }
$authorization = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($grafanaUser + ':' + $configuration.GRAFANA_ADMIN_PASSWORD))
$grafanaHeaders = @{ Authorization = 'Basic ' + $authorization }
$dataSource = Invoke-RestMethod "$GrafanaUri/api/datasources/uid/Prometheus/health" -Headers $grafanaHeaders -TimeoutSec 10
Assert-Check ($dataSource.status -eq 'OK') 'Grafana datasource connects to Prometheus'
$dashboard = Invoke-RestMethod "$GrafanaUri/api/dashboards/uid/printmate-overview" -Headers $grafanaHeaders
Assert-Check ($dashboard.dashboard.panels.Count -ge 10) 'Grafana dashboard is provisioned with its panels'
Write-Output "Verified order $orderId, PostgreSQL persistence, document storage, Prometheus, and Grafana."
