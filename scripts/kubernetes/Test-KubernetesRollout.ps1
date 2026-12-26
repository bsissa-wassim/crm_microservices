param([string]$BaseUrl='http://127.0.0.1:18080')
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
function Kube { & kubectl --context docker-desktop -n crm-lab @args; if($LASTEXITCODE -ne 0){throw 'kubectl failed'} }
$deployment=Kube get deployment billing-service -o json | ConvertFrom-Json
$original=$deployment.spec.template.spec.containers[0].image
$revision=$deployment.metadata.annotations.'deployment.kubernetes.io/revision'
if($deployment.status.availableReplicas -ne 1 -or $deployment.status.updatedReplicas -ne 1 -or $deployment.status.replicas -ne 1 -or $original -ne 'crm_microservices/billing-service:dapr-v1'){throw 'Requires a completed Dapr v1 rollout with exactly one ready Billing pod'}
$baseline=Get-Content (Join-Path $root '.local/k8s-lab/baseline-smoke.json') -Raw | ConvertFrom-Json
$values=@{};Get-Content (Join-Path $root '.env.v1')|ForEach-Object{if($_ -match '^([^#=]+)=(.*)$'){$values[$matches[1]]=$matches[2]}}
$auth=Invoke-RestMethod -Uri "$BaseUrl/api/auth/login-with-email" -Method Post -ContentType application/json -TimeoutSec 20 -Body (@{email=$values['CRM_BOOTSTRAP_ADMIN_EMAIL'];password=$values['CRM_BOOTSTRAP_ADMIN_PASSWORD']}|ConvertTo-Json)
$headers=@{Authorization=('Bearer '+$auth.token)}
function Probe {
    $path='/api/billings/'+$baseline.customerId+'/'+$baseline.contractId
    for($i=0;$i -lt 12;$i++){
        try{$r=Invoke-WebRequest -UseBasicParsing -Uri ($BaseUrl+$path) -Method Post -Headers $headers -TimeoutSec 20;if($r.StatusCode -eq 201){return 201}}catch{}
        Start-Sleep -Seconds 5
    }
    throw 'Invoice creation did not recover after the rollout'
}
$report=@{startedUtc=[DateTime]::UtcNow.ToString('o');originalImage=$original;originalRevision=$revision;newImage='crm_microservices/billing-service:dapr-v2';change='Remove JWT fragment from Feign logs'}
try{
    Kube set image deployment/billing-service billing-service=crm_microservices/billing-service:dapr-v2 | Out-Null
    Kube rollout status deployment/billing-service --timeout=180s | Out-Null
    $report.v2Status=Probe
    $pods=Kube get pods -l app=billing-service -o json | ConvertFrom-Json
    $report.v2ImageIds=@($pods.items | ForEach-Object{$_.status.containerStatuses | Where-Object{$_.name -eq 'billing-service'} | ForEach-Object{$_.imageID}})
    Kube rollout undo deployment/billing-service ('--to-revision='+$revision) | Out-Null
    Kube rollout status deployment/billing-service --timeout=180s | Out-Null
    $report.rollbackStatus=Probe
    $report.rollbackObservedUtc=[DateTime]::UtcNow.ToString('o')
    # Finish on the version that avoids logging a JWT fragment.
    Kube set image deployment/billing-service billing-service=crm_microservices/billing-service:dapr-v2 | Out-Null
    Kube rollout status deployment/billing-service --timeout=180s | Out-Null
    $report.finalStatus=Probe
    $report.finalImage='crm_microservices/billing-service:dapr-v2'
    $report | ConvertTo-Json -Depth 8 | Set-Content (Join-Path $root '.local/k8s-lab/rollout-experiment.json')
    Write-Output 'Billing v2, rollback v1 and final v2 validated by invoice HTTP 201.'
}catch{
    Kube set image deployment/billing-service ('billing-service='+$original) | Out-Null
    throw
}
