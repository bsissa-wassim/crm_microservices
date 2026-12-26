param(
    [string]$BaseUrl='http://127.0.0.1:18080',
    [ValidateRange(2,5)][int]$Sessions=3,
    [ValidateRange(10,120)][int]$HealthySeconds=20,
    [ValidateRange(1,5)][int]$IntervalSeconds=1
)
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$runId=[DateTime]::UtcNow.ToString('yyyyMMddHHmmss')
$out=Join-Path $root ('.local/reliability/'+$runId)
New-Item -ItemType Directory -Path $out -Force | Out-Null
function Kube { & kubectl --context docker-desktop -n crm-lab @args; if($LASTEXITCODE -ne 0){throw 'kubectl failed'} }
$deployment=Kube get deployment contract-service -o json | ConvertFrom-Json
$initialReplicas=[int]$deployment.spec.replicas
if($initialReplicas -ne 1 -or $deployment.status.readyReplicas -ne 1){throw 'Requires exactly one ready Contract replica'}
$billingPods=(Kube get pods -l app=billing-service -o json | ConvertFrom-Json).items
$billing=$billingPods | Where-Object { $_.metadata.deletionTimestamp -eq $null -and @($_.status.containerStatuses).Count -eq 2 -and @($_.status.containerStatuses|Where-Object{-not $_.ready}).Count -eq 0 } | Select-Object -First 1
if(-not $billing){throw 'Requires a ready Billing pod with Dapr'}
if(Get-NetTCPConnection -LocalPort 18500 -State Listen -ErrorAction SilentlyContinue){throw 'Port 18500 is already occupied; no process changed'}
$fixture=Get-Content (Join-Path $root '.local/k8s-lab/dapr-smoke.json') -Raw | ConvertFrom-Json
$values=@{};Get-Content (Join-Path $root '.env.v1')|ForEach-Object{if($_ -match '^([^#=]+)=(.*)$'){$values[$matches[1]]=$matches[2]}}
$auth=Invoke-RestMethod -Uri "$BaseUrl/api/auth/login-with-email" -Method Post -ContentType application/json -TimeoutSec 15 -Body (@{email=$values['CRM_BOOTSTRAP_ADMIN_EMAIL'];password=$values['CRM_BOOTSTRAP_ADMIN_PASSWORD']}|ConvertTo-Json)
$headers=@{Authorization=('Bearer '+$auth.token)}
$uri='http://127.0.0.1:18500/v1.0/invoke/contractservice/method/api/contracts/'+$fixture.contractId+'/detailed'
$samples=New-Object System.Collections.Generic.List[object]
$cycles=New-Object System.Collections.Generic.List[object]
$forward=$null;$mutated=$false;$complete=$false;$sequence=0
$campaignStart=$null;$campaignEnd=$null
function Probe([int]$Session,[string]$State){
    $start=[DateTime]::UtcNow
    $timer=[Diagnostics.Stopwatch]::StartNew()
    $status=0;$success=$false
    try {
        $response=Invoke-WebRequest -UseBasicParsing -Uri $uri -Headers $headers -TimeoutSec 4
        $status=[int]$response.StatusCode
        $body=$response.Content|ConvertFrom-Json
        $success=($status -eq 200 -and $body.id -eq $fixture.contractId)
    } catch { if($_.Exception.Response){$status=[int]$_.Exception.Response.StatusCode} }
    $timer.Stop();$end=[DateTime]::UtcNow
    $script:sequence++
    $sample=[pscustomobject]@{campaign_id=$runId;session=$Session;sequence=$script:sequence;start_utc=$start.ToString('o');end_utc=$end.ToString('o');status=$status;success=$success;elapsed_ms=$timer.ElapsedMilliseconds;state=$State}
    $samples.Add($sample)
    $sample|Export-Csv (Join-Path $out 'samples.csv') -NoTypeInformation -Append
    return $sample
}
try {
    $forward=Start-Process -FilePath kubectl -ArgumentList @('--context','docker-desktop','-n','crm-lab','port-forward',('pod/'+$billing.metadata.name),'18500:3500','--address=127.0.0.1') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $out 'forward.out') -RedirectStandardError (Join-Path $out 'forward.err')
    Start-Sleep -Seconds 1
    for($i=0;$i -lt 3;$i++){if(-not (Probe 0 'warmup').success){throw 'Initial authenticated Contract read failed'};Start-Sleep -Seconds $IntervalSeconds}
    $campaignStart=[DateTime]::UtcNow
    for($session=1;$session -le $Sessions;$session++){
        $sessionStart=[DateTime]::UtcNow
        $steady=[Diagnostics.Stopwatch]::StartNew()
        while($steady.Elapsed.TotalSeconds -lt $HealthySeconds){
            if(-not (Probe $session 'healthy').success){throw 'Unexpected error before injection; campaign aborted rather than misclassified'}
            Start-Sleep -Seconds $IntervalSeconds
        }
        $faultRequested=[DateTime]::UtcNow
        $mutated=$true;Kube scale deployment/contract-service --replicas=0 | Out-Null
        $deadline=[DateTime]::UtcNow.AddSeconds(45);$failure=$null
        while([DateTime]::UtcNow -lt $deadline){
            $p=Probe $session 'detecting-failure'
            if(-not $p.success){$failure=$p;break}
            Start-Sleep -Seconds $IntervalSeconds
        }
        if(-not $failure){throw 'No failed business request observed after injection'}
        $firstFailure=[DateTime]::Parse($failure.end_utc).ToUniversalTime()
        Write-Output ('Session '+$session+': injected outage observed, HTTP '+$failure.status)
        Start-Sleep -Seconds 3
        $repairRequested=[DateTime]::UtcNow
        Kube scale deployment/contract-service --replicas=$initialReplicas | Out-Null
        $deadline=[DateTime]::UtcNow.AddSeconds(120);$stable=0;$confirmed=$null
        while([DateTime]::UtcNow -lt $deadline){
            $p=Probe $session 'recovering'
            if($p.success){$stable++}else{$stable=0}
            if($stable -ge 3){$confirmed=[DateTime]::Parse($p.end_utc).ToUniversalTime();break}
            Start-Sleep -Seconds $IntervalSeconds
        }
        if(-not $confirmed){throw 'Recovery not confirmed by three consecutive successful business reads'}
        $cycle=[pscustomobject]@{campaign_id=$runId;session=$session;service='contract-service';category='panne-injectee';configuration='kubernetes-dapr';start_utc=$sessionStart.ToString('o');fault_requested_utc=$faultRequested.ToString('o');first_failure_utc=$firstFailure.ToString('o');repair_requested_utc=$repairRequested.ToString('o');recovered_utc=$confirmed.ToString('o');first_failure_status=$failure.status;ttff_seconds=($firstFailure-$sessionStart).TotalSeconds;restoration_seconds=($confirmed-$firstFailure).TotalSeconds;recovery_confirmations=3}
        $cycles.Add($cycle)
        $cycle|Export-Csv (Join-Path $out 'sessions.csv') -NoTypeInformation -Append
        [pscustomobject]@{experience_id=('fiabilite-dapr-'+$runId+'-'+$session);service='contract-service';categorie='panne-injectee';debut_observation_utc=$sessionStart.ToString('o');premiere_erreur_utc=$firstFailure.ToString('o');alerte_utc='';intervention_utc=$repairRequested.ToString('o');retablissement_confirme_utc=$confirmed.ToString('o');fin_observation_utc=$confirmed.ToString('o');impact='Lecture detail contrat via Dapr indisponible';preuve=('.local/reliability/'+$runId+'/report.json')}|Export-Csv (Join-Path $root 'docs/incidents.csv') -NoTypeInformation -Append
        Write-Output ('Session '+$session+': recovery confirmed by 3 HTTP 200 responses; '+[Math]::Round($cycle.restoration_seconds,2)+' seconds')
    }
    $campaignEnd=[DateTime]::UtcNow
    $complete=$true
} finally {
    if($mutated){
        Kube scale deployment/contract-service --replicas=$initialReplicas | Out-Null
        Kube rollout status deployment/contract-service --timeout=90s | Out-Null
    }
    if($forward -and -not $forward.HasExited){Stop-Process -Id $forward.Id -ErrorAction SilentlyContinue}
    $report=@{runId=$runId;complete=$complete;service='contract-service';category='panne-injectee';configuration='kubernetes-dapr';operation='GET contract detailed through Billing Dapr sidecar';intervalSeconds=$IntervalSeconds;requestTimeoutSeconds=4;recoverySuccessesRequired=3;initialReplicas=$initialReplicas;startedUtc=$campaignStart;finishedUtc=$campaignEnd;sessions=@($cycles.ToArray());sampleCount=$samples.Count;contractImage=($deployment.spec.template.spec.containers|Where-Object{$_.name -eq 'contract-service'}).image;billingImage=($billing.spec.containers|Where-Object{$_.name -eq 'billing-service'}).image;scope='Controlled sessions; MTTF adaptation is mean time to first injected failure per session, not asset lifetime or production reliability.'}
    $report | ConvertTo-Json -Depth 8 | Set-Content (Join-Path $out 'report.json')
    $headers=$null;$auth=$null
}
if($complete){Write-Output ('Campaign complete: '+$cycles.Count+' sessions; results in .local/reliability/'+$runId+'; initial replica count restored.')}
