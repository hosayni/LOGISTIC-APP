param(
    [Parameter(Mandatory=$true)][string]$Jwt,
    [Parameter(Mandatory=$true)][long]$ShipmentId,
    [long]$VehicleId = 1,
    [string]$BaseUrl = 'http://localhost:8080/api/tracking'
)
$ErrorActionPreference = 'Stop'
for ($i = 0; $i -lt 20; $i++) {
    $body = @{
        shipmentId = $ShipmentId
        vehicleId = $VehicleId
        lat = 33.5731 + $i * 0.0004
        lng = -7.5898 + $i * 0.0004
        speedKmh = 35
        recordedAt = [DateTime]::UtcNow.ToString('o')
    } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "$BaseUrl/telemetry" -Headers @{ Authorization = "Bearer $Jwt" } -ContentType 'application/json' -Body $body
    Write-Host "GPS sample $($i + 1) accepted"
    Start-Sleep -Seconds 2
}
