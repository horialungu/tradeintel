<#
  Walks through the Story 1 acceptance criteria against the running stack (docker compose up -d first).
  Uses the files in sample-docs/ (two PDFs: one with a table, one with two columns, plus three text files).
#>
param([string]$Base = "http://localhost:8080")
$root = Split-Path $PSScriptRoot -Parent
$key = & "$PSScriptRoot\login.ps1" -Base $Base   # JWT of the administrator account
$h = @{ Authorization = "Bearer $key" }
function Upload($path, $commodity) {
  curl.exe -s -H "Authorization: Bearer $key" -F "file=@$path" --form-string "commodity=$commodity" --form-string "category=reference" `
    --form-string "country=global" --form-string "sourceName=sample" --form-string "publicationYear=2024" "$Base/api/documents"
}
function Step($t) { "`n=== $t" }
# Windows PowerShell 5.1 unrolls JSON arrays oddly in pipelines, so parse into a variable first.
function GetJson($path) { $x = curl.exe -s -H "Authorization: Bearer $key" "$Base$path"; $x | ConvertFrom-Json }

Step "Task 1: ingest every sample file (PDFs with a table and with two columns, plus text)"
Get-ChildItem "$root\sample-docs" -File | ForEach-Object { "$($_.Name): " + (Upload $_.FullName 'demo') }

Step "Task 1: the same files again create no duplicates (expect SKIPPED_UNCHANGED)"
Get-ChildItem "$root\sample-docs" -File | ForEach-Object { "$($_.Name): " + ((Upload $_.FullName 'demo') | ConvertFrom-Json).status }

Step "Task 1: 20 random chunks for manual inspection (two-column PDF) - text must read correctly"
$docs = GetJson "/api/documents"
$col = $docs | Where-Object { $_.fileName -eq 'two-column-market-review.pdf' }
$chunks = GetJson "/api/documents/$($col.docId)/chunks?limit=20"; $chunks | ForEach-Object { "[page $($_.page), chunk $($_.chunk_index), v$($_.version)] " + ($_.doc_content -replace '\s+', ' ') }

Step "Task 2: a changed file is detected by checksum and replaces the old chunks"
$tmp = Join-Path $env:TEMP 'gti-demo'; New-Item -ItemType Directory -Force $tmp | Out-Null
Copy-Item "$root\sample-docs\copper-price-drivers.txt" $tmp -Force
Add-Content "$tmp\copper-price-drivers.txt" "`nAn extra paragraph added to show that an update replaces the previous version."
"update: " + (Upload "$tmp\copper-price-drivers.txt" 'copper')
"restore original: " + (Upload "$root\sample-docs\copper-price-drivers.txt" 'copper')

Step "Task 4: manifest (doc_id, checksum, version, timestamp, embedding model, chunk count)"
$m = GetJson "/api/documents"; $m | Select-Object docId, fileName, version, chunkCount, embeddingModel, ingestedAt, @{n='checksum';e={$_.checksum.Substring(0,12)}} | Format-Table -AutoSize | Out-String

Step "Task 4: reconciliation (manifest vs vector database)"
& "$PSScriptRoot\reconcile.ps1" -Base $Base

Step "Task 3: delete a document, then check that a query no longer finds it and that no vectors are left over"
$inco = $docs | Where-Object { $_.fileName -eq 'incoterms-explained.txt' }
(Invoke-RestMethod "$Base/api/documents/$($inco.docId)" -Method Delete -Headers $h).message
$s = Invoke-RestMethod "$Base/api/rag/search" -Method Post -Headers $h -ContentType 'application/json' -Body (@{ query = 'What does FOB mean?' } | ConvertTo-Json)
"search after delete -> grounded=$($s.grounded), passages from incoterms: " + (@($s.passages | Where-Object { $_.source -eq 'incoterms-explained.txt' }).Count)
"delete a non-existent document: " + (Invoke-RestMethod "$Base/api/documents/doc-000000000000" -Method Delete -Headers $h).message
& "$PSScriptRoot\reconcile.ps1" -Base $Base
"(re-uploading the file that was deleted)"; Upload "$root\sample-docs\incoterms-explained.txt" 'trade' | Out-Null