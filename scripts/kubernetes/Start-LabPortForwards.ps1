param([string]$Namespace='crm-lab')
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$out=Join-Path $root '.local/k8s-lab'
$forwards=@(@{name='gateway';service='gateway-server';mapping='18080:8080'},@{name='mailpit';service='mailpit';mapping='18025:8025'},@{name='prometheus';service='prometheus';mapping='19090:9090'},@{name='grafana';service='grafana';mapping='13000:3000'})
foreach($f in $forwards){
    $port=[int]($f.mapping -split ':')[0]
    $listener=Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if($listener){
        $healthy=$false
        $path=switch($f.name){'gateway' {'/actuator/health'} 'prometheus' {'/-/ready'} 'grafana' {'/api/health'} default {'/'}}
        try{$response=Invoke-WebRequest -UseBasicParsing -Uri ('http://127.0.0.1:'+$port+$path) -TimeoutSec 3;$healthy=$response.StatusCode -eq 200}catch{}
        if($healthy){Write-Output ($f.name+': http://127.0.0.1:'+$port+' already available.');continue}
        foreach($owner in @($listener.OwningProcess | Select-Object -Unique)){
            $processInfo=Get-CimInstance Win32_Process -Filter ('ProcessId = '+$owner)
            if(-not $processInfo){continue} # The previous forward may have exited during the health probe.
            if($processInfo.Name -ne 'kubectl.exe' -or -not $processInfo.CommandLine.Contains('docker-desktop') -or -not $processInfo.CommandLine.Contains('svc/'+$f.service)){
                throw ('Port '+$port+' is occupied by an unrelated process; it was left unchanged.')
            }
            Stop-Process -Id $owner -ErrorAction Stop
        }
    }
    $d=& kubectl --context docker-desktop -n $Namespace get deployment $f.service -o json | ConvertFrom-Json
    if($LASTEXITCODE -ne 0 -or $d.status.availableReplicas -lt 1){Write-Output ($f.name+': waiting for a ready pod.');continue}
    $process=Start-Process -FilePath kubectl -ArgumentList @('--context','docker-desktop','-n',$Namespace,'port-forward',('svc/'+$f.service),$f.mapping,'--address=127.0.0.1') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $out ($f.name+'-forward.out')) -RedirectStandardError (Join-Path $out ($f.name+'-forward.err'))
    @{pid=$process.Id;service=$f.service;mapping=$f.mapping}|ConvertTo-Json|Set-Content (Join-Path $out ($f.name+'-forward.json'))
    Start-Sleep -Milliseconds 700
    Write-Output ($f.name+': http://127.0.0.1:'+$port)
}
