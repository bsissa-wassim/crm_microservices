param([string]$BaseUrl='http://127.0.0.1:18080',[string]$MailpitUrl='http://127.0.0.1:18025',[ValidateSet('baseline','dapr')][string]$Mode='baseline')
$ErrorActionPreference='Stop'
if($Mode -eq 'dapr') {
    foreach($service in @('billing-service','contract-service','notification-service')) {
        $pods=(& kubectl --context docker-desktop -n crm-lab get pods -l ('app='+$service) -o json | ConvertFrom-Json).items
        $ready=@($pods | Where-Object { $_.metadata.deletionTimestamp -eq $null -and @($_.status.containerStatuses).Count -eq 2 -and @($_.status.containerStatuses | Where-Object { -not $_.ready }).Count -eq 0 })
        if($LASTEXITCODE -ne 0 -or $ready.Count -ne 1 -or @($pods | Where-Object { $_.metadata.deletionTimestamp -eq $null }).Count -ne 1) { throw ('Dapr experiment requires a completed rollout and one 2/2 pod for '+$service) }
    }
}

$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$report=Get-Content (Join-Path $root '.local/k8s-lab/baseline-smoke.json') -Raw | ConvertFrom-Json
$values=@{}
Get-Content (Join-Path $root '.env.v1') | ForEach-Object {if($_ -match '^([^#=]+)=(.*)$'){$values[$matches[1]]=$matches[2]}}
$auth=Invoke-RestMethod -Uri "$BaseUrl/api/auth/login-with-email" -Method Post -ContentType application/json -Body (@{email=$values['CRM_BOOTSTRAP_ADMIN_EMAIL'];password=$values['CRM_BOOTSTRAP_ADMIN_PASSWORD']}|ConvertTo-Json)
$headers=@{Authorization=('Bearer '+$auth.token)}
$path='/api/billings/'+$report.customerId+'/'+$report.contractId
$results=New-Object System.Collections.Generic.List[object]
function Kube { & kubectl --context docker-desktop -n crm-lab @args; if($LASTEXITCODE -ne 0){throw 'kubectl failed'} }
function Utc { [DateTime]::UtcNow.ToString('o') }
function Invoice {
    $timer=[Diagnostics.Stopwatch]::StartNew()
    try { $r=Invoke-WebRequest -Uri ($BaseUrl+$path) -Method Post -Headers $headers -TimeoutSec 20 -UseBasicParsing; return @{status=[int]$r.StatusCode;elapsedMs=$timer.ElapsedMilliseconds} }
    catch {if($_.Exception.Response){return @{status=[int]$_.Exception.Response.StatusCode;elapsedMs=$timer.ElapsedMilliseconds}};return @{status=0;elapsedMs=$timer.ElapsedMilliseconds}}
}
function MailCount { $r=Invoke-RestMethod -Uri "$MailpitUrl/api/v1/messages" -TimeoutSec 10; [int]$r.total }
try {
    $start=Utc
    Kube scale deployment/contract-service --replicas=0 | Out-Null
    Kube wait --for=delete pod -l app=contract-service --timeout=45s | Out-Null
    $failure=Invoice
    $firstFailure=Utc
    if($failure.status -ge 200 -and $failure.status -lt 300){throw 'Expected invoice failure while Contract is stopped'}
    Write-Output ('Contract stopped: invoice HTTP '+$failure.status+' in '+$failure.elapsedMs+' ms')
    $intervention=Utc
    Kube scale deployment/contract-service --replicas=1 | Out-Null
    $recovered=$false
    for($i=0;$i -lt 45;$i++){Start-Sleep -Seconds 2; $probe=Invoice; if($probe.status -eq 201){$recovered=$true;break}}
    if(-not $recovered){throw 'Contract did not recover within the observation window'}
    $end=Utc
    $mttr=([DateTime]::Parse($end)-[DateTime]::Parse($firstFailure)).TotalSeconds
    $results.Add(@{experiment='contract-outage';mode=$Mode;startedUtc=$start;failureObservedUtc=$firstFailure;interventionUtc=$intervention;recoveredUtc=$end;failure=$failure;recoverySeconds=$mttr;recoveryStatus=$probe.status})
    [pscustomobject]@{experience_id=($Mode+'-contract-'+[DateTime]::UtcNow.ToString('yyyyMMddHHmmss'));service='contract-service';categorie='panne-injectee';debut_observation_utc=$start;premiere_erreur_utc=$firstFailure;alerte_utc='';intervention_utc=$intervention;retablissement_confirme_utc=$end;fin_observation_utc=$end;impact='Creation facture indisponible';preuve=('.local/k8s-lab/experiments-'+$Mode+'.json')}|Export-Csv (Join-Path $root 'docs/incidents.csv') -NoTypeInformation -Append
    Write-Output ('Contract recovered: HTTP 201; observed recovery '+[Math]::Round($mttr,1)+' seconds')
    Start-Sleep -Seconds 4
    Kube scale deployment/notification-service --replicas=0 | Out-Null
    Kube wait --for=delete pod -l app=notification-service --timeout=45s | Out-Null
    $before=MailCount
    $created=Invoice
    if($created.status -ne 201){throw 'Invoice must remain available while Notification is stopped'}
    Start-Sleep -Seconds 5
    $during=MailCount
    if($during -ne $before){throw 'Unexpected email delivered during stopped Notification'}
    $resume=Utc
    Kube scale deployment/notification-service --replicas=1 | Out-Null
    $delivered=$false
    for($i=0;$i -lt 45;$i++){Start-Sleep -Seconds 2;$after=MailCount;if($after -gt $before){$delivered=$true;break}}
    if(-not $delivered){throw 'Buffered email was not delivered after Notification recovery'}
    $results.Add(@{experiment='notification-outage';mode=$Mode;invoiceStatus=$created.status;mailBefore=$before;mailWhileStopped=$during;mailAfter=$after;resumedUtc=$resume;deliveryObservedUtc=(Utc)})
    Write-Output 'Notification outage: invoice HTTP 201; no email while stopped; buffered email received after recovery.'
} finally {
    Kube scale deployment/contract-service --replicas=1 | Out-Null
    Kube scale deployment/notification-service --replicas=1 | Out-Null
    $results | ConvertTo-Json -Depth 8 | Set-Content (Join-Path $root ('.local/k8s-lab/experiments-'+$Mode+'.json'))
}
