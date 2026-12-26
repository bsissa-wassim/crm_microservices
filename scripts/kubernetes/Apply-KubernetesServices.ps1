# Apply deployments sequentially to limit temporary memory usage.
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$out=Join-Path $root '.local/k8s-lab'
$results=New-Object System.Collections.Generic.List[object]
& kubectl --context docker-desktop apply -f (Join-Path $out 'migration/crm-native-config.yaml')
if($LASTEXITCODE -ne 0){throw 'ConfigMap update failed'}
foreach($name in @('config-server','user-service','plan-service','customer-service','contract-service','billing-service','notification-service','gateway-server')){
    & kubectl --context docker-desktop apply -f (Join-Path $out ('migration/'+$name+'.yaml'))
    if($LASTEXITCODE -ne 0){throw ('Deployment update failed: '+$name)}
    & kubectl --context docker-desktop -n crm-lab rollout status ('deployment/'+$name) --timeout=120s
    if($LASTEXITCODE -ne 0){throw ('Rollout incomplete: '+$name+'. Eureka remains available; inspect pods before continuing.')}
    $results.Add(@{service=$name;readyUtc=[DateTime]::UtcNow.ToString('o')})
    $results | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $out 'dns-migration.json')
}
Write-Output 'Applications migrated to Kubernetes Services. Eureka is retained until the business checks pass.'
