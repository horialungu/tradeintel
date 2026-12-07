<#
  Logs in as the administrator from .env and returns the JWT. Used by the other scripts:
      $token = & "$PSScriptRoot\login.ps1" -Base http://localhost:8080
#>
param([string]$Base = "http://localhost:8080")
$root = Split-Path $PSScriptRoot -Parent
function EnvValue($name) { ((Get-Content "$root\.env" | Where-Object { $_ -match "^$name=" }) -split '=', 2)[1] }
$body = @{ username = (EnvValue 'ADMIN_USERNAME'); password = (EnvValue 'ADMIN_PASSWORD') } | ConvertTo-Json
(Invoke-RestMethod "$Base/api/auth/login" -Method Post -ContentType 'application/json' -Body $body).token