param([string]$BaseUrl='http://127.0.0.1:18080',[ValidateSet('eureka','kubernetes')][string]$Discovery='kubernetes')
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$values=@{};Get-Content (Join-Path $root '.env.v1')|ForEach-Object{if($_ -match '^([^#=]+)=(.*)$'){$values[$matches[1]]=$matches[2]}}
$auth=Invoke-RestMethod -Uri "$BaseUrl/api/auth/login-with-email" -Method Post -ContentType application/json -TimeoutSec 20 -Body (@{email=$values['CRM_BOOTSTRAP_ADMIN_EMAIL'];password=$values['CRM_BOOTSTRAP_ADMIN_PASSWORD']}|ConvertTo-Json)
$headers=@{Authorization=('Bearer '+$auth.token)}
function Kube { & kubectl --context docker-desktop -n crm-lab @args; if($LASTEXITCODE -ne 0){throw 'kubectl failed'} }
$probes=New-Object System.Collections.Generic.List[object]
try {
    Kube scale deployment/customer-service --replicas=2 | Out-Null
    Kube rollout status deployment/customer-service --timeout=120s | Out-Null
    $before=(Kube get pods -l app=customer-service -o json | ConvertFrom-Json).items
    $victim=$before[0].metadata.name
    $started=[DateTime]::UtcNow.ToString('o')
    Kube delete pod $victim --wait=false | Out-Null
    for($i=0;$i -lt 15;$i++) {
        $status=0
        try {$r=Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/api/customers" -Headers $headers -TimeoutSec 10;$status=[int]$r.StatusCode}
        catch{if($_.Exception.Response){$status=[int]$_.Exception.Response.StatusCode}}
        $probes.Add(@{utc=[DateTime]::UtcNow.ToString('o');status=$status})
        Start-Sleep -Seconds 2
    }
    Kube rollout status deployment/customer-service --timeout=120s | Out-Null
    $after=(Kube get pods -l app=customer-service -o json | ConvertFrom-Json).items
    $proof=@{experiment='pod-replacement-with-two-replicas';discovery=$Discovery;startedUtc=$started;deletedPod=$victim;podsBefore=@($before|ForEach-Object{$_.metadata.name});podsAfter=@($after|ForEach-Object{$_.metadata.name});probes=$probes;failedProbes=@($probes|Where-Object{$_.status -ne 200}).Count;finishedUtc=[DateTime]::UtcNow.ToString('o');limitation='Single node; requests in flight and endpoint propagation can still cause transient errors.'}
    $proof|ConvertTo-Json -Depth 8|Set-Content (Join-Path $root ('.local/k8s-lab/replicas-'+$Discovery+'.json'))
    Write-Output ('Customer pod replaced; '+$proof.failedProbes+' failed probes out of '+$probes.Count+'. See report for observed status codes.')
} finally {Kube scale deployment/customer-service --replicas=1 | Out-Null}
