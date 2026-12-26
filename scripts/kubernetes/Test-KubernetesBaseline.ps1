param([string]$BaseUrl='http://127.0.0.1:18080',[string]$MailpitUrl='http://127.0.0.1:18025',[ValidateSet('baseline','kubernetes','dapr')][string]$Mode='baseline')
$ErrorActionPreference='Stop'
if($Mode -eq 'dapr') {
    foreach($service in @('billing-service','contract-service','notification-service')) {
        $pods=(& kubectl --context docker-desktop -n crm-lab get pods -l ('app='+$service) -o json | ConvertFrom-Json).items
        $ready=@($pods | Where-Object { $_.metadata.deletionTimestamp -eq $null -and @($_.status.containerStatuses).Count -eq 2 -and @($_.status.containerStatuses | Where-Object { -not $_.ready }).Count -eq 0 })
        if($LASTEXITCODE -ne 0 -or $ready.Count -ne 1 -or @($pods | Where-Object { $_.metadata.deletionTimestamp -eq $null }).Count -ne 1) { throw ('Dapr experiment requires a completed rollout and one 2/2 pod for '+$service) }
    }
}

$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$values=@{}
Get-Content (Join-Path $root '.env.v1') | ForEach-Object { if ($_ -match '^([^#=]+)=(.*)$') { $values[$matches[1].Trim()]=$matches[2] } }
$runId=[DateTime]::UtcNow.ToString('yyyyMMddHHmmss')
$checks=New-Object System.Collections.Generic.List[object]
function Call-Api($Method,$Path,$Body,$Headers=@{}) {
    $timer=[System.Diagnostics.Stopwatch]::StartNew()
    $args=@{Uri=($BaseUrl+$Path);Method=$Method;Headers=$Headers;UseBasicParsing=$true;TimeoutSec=45;ErrorAction='Stop'}
    if ($null -ne $Body) { $args.ContentType='application/json';$args.Body=($Body | ConvertTo-Json -Depth 8 -Compress) }
    try { $result=Invoke-WebRequest @args }
    catch {
        $status=if($_.Exception.Response){[int]$_.Exception.Response.StatusCode}else{0}
        throw ('Smoke failed: '+$Method+' '+$Path+'; HTTP '+$status)
    }
    $timer.Stop()
    $checks.Add(@{path=$Path;method=$Method;status=[int]$result.StatusCode;elapsedMs=$timer.ElapsedMilliseconds})
    if ($result.Content) { return ($result.Content | ConvertFrom-Json) }
}
function Expect-Refusal($Method,$Path,$Body,$Headers,$Expected) {
    $args=@{Uri=($BaseUrl+$Path);Method=$Method;Headers=$Headers;UseBasicParsing=$true;TimeoutSec=20;ErrorAction='Stop'}
    if ($null -ne $Body) { $args.ContentType='application/json';$args.Body=($Body | ConvertTo-Json -Compress) }
    $status=0
    try { $result=Invoke-WebRequest @args; $status=[int]$result.StatusCode }
    catch { if ($_.Exception.Response) { $status=[int]$_.Exception.Response.StatusCode } else { throw } }
    if ($Expected -notcontains $status) { throw ('Unexpected authorization status '+$status+' for '+$Path) }
    $checks.Add(@{path=$Path;method=$Method;status=$status;check='access-refused'})
}
$auth=Call-Api 'POST' '/api/auth/login-with-email' @{email=$values['CRM_BOOTSTRAP_ADMIN_EMAIL'];password=$values['CRM_BOOTSTRAP_ADMIN_PASSWORD']}
if (-not $auth.token -or $auth.roles -notcontains 'ROLE_ADMIN') { throw 'Administrator login failed' }
$adminHeaders=@{Authorization=('Bearer '+$auth.token)}
$advisor=@{username=('conseiller'+$runId);email=('conseiller-'+$runId+'@example.com');password=('Conseiller1@'+$runId);role='CUSTOMER_REPRESENTATIVE'}
$account=Call-Api 'POST' '/api/auth/register' $advisor $adminHeaders
$advisorAuth=Call-Api 'POST' '/api/auth/login-with-email' @{email=$advisor.email;password=$advisor.password}
$advisorHeaders=@{Authorization=('Bearer '+$advisorAuth.token)}
Expect-Refusal 'GET' '/api/customers' $null @{} @(401,403)
Expect-Refusal 'POST' '/api/auth/register' $advisor $advisorHeaders @(403)
$email='lab-'+$runId+'@example.com'
$customer=Call-Api 'POST' '/api/customers' @{firstName='Demo';lastName='Client';email=$email;phone=('+90555'+(Get-Random -Minimum 1000000 -Maximum 9999999));address='10 Demonstration Street Istanbul'} $advisorHeaders
$basicPlan=Call-Api 'POST' '/api/basic-plans' @{name=('Fibre Lab '+$runId);description='Offre Internet de demonstration Kubernetes';planType='INTERNET'} $advisorHeaders
$plan=Call-Api 'POST' '/api/plans' @{basicPlanId=$basicPlan.id;price=50;durationInMonths=12} $advisorHeaders
$today=[DateTime]::UtcNow.Date
$contract=Call-Api 'POST' '/api/contracts' @{customerId=$customer.id;planId=$plan.id;startDate=$today.ToString('yyyy-MM-dd');endDate=$today.AddMonths(12).ToString('yyyy-MM-dd')} $advisorHeaders
$bill=Call-Api 'POST' ('/api/billings/'+$customer.id+'/'+$contract.id) $null $advisorHeaders
$delivered=$false
for ($i=0;$i -lt 15;$i++) {
    $mail=Invoke-RestMethod -Uri ($MailpitUrl+'/api/v1/messages') -TimeoutSec 10
    $matching=@($mail.messages | Where-Object { $_.Subject -eq 'new bill created' -and @($_.To | Where-Object { $_.Address -eq $email }).Count -gt 0 })
    if ($matching.Count -gt 0) { $delivered=$true;break }
    Start-Sleep -Seconds 2
}
if (-not $delivered) { throw 'Invoice persisted but matching email not observed within 30 seconds' }
$report=@{runId=$runId;finishedUtc=[DateTime]::UtcNow.ToString('o');mode=$Mode;checks=$checks;emailReceived=$delivered;customerId=$customer.id;basicPlanId=$basicPlan.id;planId=$plan.id;contractId=$contract.id;billId=$bill.id}
$report | ConvertTo-Json -Depth 8 | Set-Content (Join-Path $root ('.local/k8s-lab/'+$Mode+'-smoke.json'))
Write-Output ('Smoke checks passed ('+$Mode+'): '+$checks.Count+' API checks; invoice '+$bill.id+'; matching email received. No tokens or passwords saved in report.')
