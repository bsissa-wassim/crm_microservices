param([string]$MailpitUrl='http://127.0.0.1:18025')
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$out=Join-Path $root '.local/k8s-lab'
$pod=(& kubectl --context docker-desktop -n crm-lab get pods -l app=notification-service -o json | ConvertFrom-Json).items | Where-Object { $_.metadata.deletionTimestamp -eq $null -and @($_.status.containerStatuses).Count -eq 2 -and @($_.status.containerStatuses | Where-Object { -not $_.ready }).Count -eq 0 } | Select-Object -First 1
if(-not $pod){throw 'A ready Dapr Notification pod is required'}
$forward=$null
function Post-Event($Body,$Headers){
    try{$r=Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:18090/internal/events/email' -Method Post -ContentType application/json -Body $Body -Headers $Headers -TimeoutSec 15;return [int]$r.StatusCode}
    catch{if($_.Exception.Response){return [int]$_.Exception.Response.StatusCode};throw}
}
try{
    $forward=Start-Process -FilePath kubectl -ArgumentList @('--context','docker-desktop','-n','crm-lab','port-forward',('pod/'+$pod.metadata.name),'13501:3500','18090:8090','--address=127.0.0.1') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $out 'security-forward.out') -RedirectStandardError (Join-Path $out 'security-forward.err')
    Start-Sleep -Seconds 1
    $id=[guid]::NewGuid().ToString()
    $aclStatus=0
    try{$r=Invoke-WebRequest -UseBasicParsing -Uri ('http://127.0.0.1:13501/v1.0/invoke/contractservice/method/api/contracts/'+$id+'/detailed') -TimeoutSec 15;$aclStatus=[int]$r.StatusCode}
    catch{if($_.Exception.Response){$aclStatus=[int]$_.Exception.Response.StatusCode}else{throw}}
    if($aclStatus -ne 403){throw ('Expected Dapr ACL 403 for Notification -> Contract; received '+$aclStatus)}
    $email='dedup-'+$id+'@example.com'
    $body=@{specversion='1.0';id=$id;source='crm-lab-redelivery-check';type='crm.email.test';datacontenttype='application/json';data=@{email=$email;subject='Dapr redelivery check';message='Same CloudEvent delivered twice.'}}|ConvertTo-Json -Depth 6 -Compress
    $missingTokenStatus=Post-Event $body @{}
    if(@(401,403) -notcontains $missingTokenStatus){throw 'Notification accepted an event without its app token'}
    $appToken=& python -c "import sys,yaml; print(yaml.safe_load(open(sys.argv[1]))['stringData']['token'])" (Join-Path $out 'dapr-app-token.yaml')
    if($LASTEXITCODE -ne 0 -or -not $appToken){throw 'App token unavailable'}
    $headers=@{'dapr-api-token'=$appToken}
    $first=Post-Event $body $headers
    $second=Post-Event $body $headers
    if($first -ne 200 -or $second -ne 200){throw ('CloudEvent redelivery failed: '+$first+', '+$second)}
    $messages=Invoke-RestMethod -Uri ($MailpitUrl+'/api/v1/messages') -TimeoutSec 10
    $count=@($messages.messages | Where-Object { $_.Subject -eq 'Dapr redelivery check' -and @($_.To | Where-Object { $_.Address -eq $email }).Count -gt 0 }).Count
    if($count -ne 1){throw ('Expected one email for two identical CloudEvents; observed '+$count)}
    @{finishedUtc=[DateTime]::UtcNow.ToString('o');aclNotificationToContract=$aclStatus;missingAppToken=$missingTokenStatus;redeliveryStatuses=@($first,$second);matchingEmails=$count;limitation='Redis deduplication does not guarantee exactly-once SMTP delivery across a crash.'}|ConvertTo-Json -Depth 6|Set-Content (Join-Path $out 'dapr-security.json')
    Write-Output 'Dapr ACL denies Notification -> Contract; missing app token denied; two identical CloudEvents produced one email.'
}finally{
    if($forward -and -not $forward.HasExited){Stop-Process -Id $forward.Id -ErrorAction SilentlyContinue}
    $appToken=$null
}
