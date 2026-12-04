param([string]$OutputFile = 'data/verification/review.env')

$ErrorActionPreference = 'Stop'
if (Test-Path -LiteralPath $OutputFile) {
    throw "The environment file already exists. Reuse it or choose another OutputFile; existing credentials were preserved."
}
$outputPath = [IO.Path]::GetFullPath($OutputFile)
New-Item -ItemType Directory -Path (Split-Path -Parent $outputPath) -Force | Out-Null
$values = @('DB_NAME=printmate_review', 'DB_USERNAME=printmate_review', 'SERVER_PORT=8095',
    'ADMIN_AUTO_CREATE=true', 'OPERATOR_AUTO_CREATE=true')
foreach ($key in @('DB_PASSWORD','ADMIN_PASSWORD','OPERATOR_PASSWORD','GRAFANA_ADMIN_PASSWORD')) {
    $values += $key + '=' + [guid]::NewGuid().ToString('N')
}
[IO.File]::WriteAllLines($outputPath, $values, [Text.UTF8Encoding]::new($false))
Write-Output "Created $outputPath with generated test passwords. Keep it private and reuse it with the review volumes."
