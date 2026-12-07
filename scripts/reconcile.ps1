<#
  Reconciliation: compares the ingestion manifest with the vector database.
  Exit code 0 = zero drift (every manifest document has exactly its chunk count in Qdrant, no orphaned vectors).
  Usage:  .\scripts\reconcile.ps1            (reads GATEWAY_API_KEY from .env, talks to http://localhost:8080)
#>
param([string]$Base = "http://localhost:8080")
$root = Split-Path $PSScriptRoot -Parent
$key = ((Get-Content "$root\.env" | Where-Object { $_ -match '^GATEWAY_API_KEY=' }) -split '=', 2)[1]
$r = Invoke-RestMethod "$Base/api/documents/reconcile" -Headers @{ 'X-API-Key' = $key }
"documents in manifest      : $($r.documentsInManifest)"
"documents in vector store  : $($r.documentsInVectorStore)"
"chunk-count drift          : $($r.drift.Count)"
$r.drift | ForEach-Object { "   $($_.docId) $($_.fileName): manifest says $($_.expectedChunks), Qdrant has $($_.actualChunks)" }
"orphaned vector doc ids    : $($r.orphanDocIds.Count)"
$r.orphanDocIds | ForEach-Object { "   $_" }
if ($r.zeroDrift) { "RESULT: zero drift"; exit 0 } else { "RESULT: DRIFT FOUND"; exit 1 }