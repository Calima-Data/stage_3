# Stage 3 lab agent (Calima Data). Prepares this PC once, then keeps its worker in the state that the
# INFRA laptop publishes at /control/<id>.txt: A, B or off. Started with:  irm http://<infra>:8000/<id>.txt | iex
$Id = '__ID__'
$Infra = '__INFRA__'
$Base = "http://${Infra}:8000"
$Jdk = 'jdk-17.0.20.101-hotspot'

function Say($m) { Write-Host ("[{0}] {1}" -f (Get-Date -Format HH:mm:ss), $m) }
function Unpack($zip) {
    if (Get-Command tar.exe -ErrorAction SilentlyContinue) { tar.exe -xf $zip } else { Expand-Archive -Path $zip -DestinationPath . -Force }
}

Say "Agente $Id - no cierres esta ventana ni hagas clic dentro"
try {
    Add-Type -Namespace Lab -Name Power -MemberDefinition '[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint f);' -ErrorAction Stop
    [void][Lab.Power]::SetThreadExecutionState([uint32]2147483651)
    Say 'Suspension del PC desactivada mientras corre el agente'
} catch { Say 'Aviso: no se pudo desactivar la suspension del PC' }

$Root = 'C:\stage3'
try {
    New-Item -ItemType Directory -Force $Root -ErrorAction Stop | Out-Null
    Set-Content -Path "$Root\probe.tmp" -Value 'x' -ErrorAction Stop
    Remove-Item "$Root\probe.tmp"
} catch {
    $Root = Join-Path $env:LOCALAPPDATA 'stage3'
    New-Item -ItemType Directory -Force $Root | Out-Null
}
Set-Location $Root
Say "Carpeta de trabajo: $Root"

if (-not (Test-Path "$Root\$Jdk\bin\java.exe")) {
    Say 'Descargando Java 17 (190 MB) ...'
    curl.exe -s -f -o jdk.zip "$Base/jdk.zip"
    Unpack 'jdk.zip'
    Remove-Item jdk.zip -ErrorAction SilentlyContinue
}
if (-not (Test-Path "$Root\stage3\worker\target\worker.jar")) {
    Say 'Descargando el paquete stage3 (116 MB) ...'
    curl.exe -s -f -o stage3-lab.zip "$Base/stage3-lab.zip"
    Unpack 'stage3-lab.zip'
    Remove-Item stage3-lab.zip -ErrorAction SilentlyContinue
}
$Java = "$Root\$Jdk\bin\java.exe"
if (-not (Test-Path $Java) -or -not (Test-Path "$Root\stage3\worker\target\worker.jar")) {
    Say 'ERROR: no se pudo descargar o descomprimir. Avisa en el portatil.'
    return
}
Set-Location "$Root\stage3"
Say 'Listo. Esperando ordenes del portatil ...'

$current = ''
$proc = $null
$n = 0
while ($true) {
    $reply = curl.exe -s -f --max-time 3 "$Base/control/$Id.txt" 2>$null
    if ($LASTEXITCODE -eq 0 -and $reply) { $want = ($reply | Out-String).Trim() } else { $want = $current }
    $running = ($proc -ne $null) -and (-not $proc.HasExited)
    $active = ($want -eq 'A') -or ($want -eq 'B')
    if (($want -ne $current) -or ($active -and -not $running)) {
        if ($running) {
            Say "Parando el worker (diseno $current)"
            taskkill.exe /F /T /PID $proc.Id | Out-Null
            Start-Sleep -Seconds 1
        }
        $proc = $null
        if ($active) {
            $n++
            $jargs = @("-DCONFIG=deploy/design$want/worker.properties", '-jar', 'worker/target/worker.jar', 'supervise',
                       "INFRA_HOST=$Infra", "WORKER_ID=$Id")
            Say "Arrancando el worker $Id con el diseno $want (log: $Root\worker-$n.log)"
            $proc = Start-Process -FilePath $Java -ArgumentList $jargs -NoNewWindow -PassThru `
                -RedirectStandardOutput "$Root\worker-$n.log" -RedirectStandardError "$Root\worker-$n.err"
        } else {
            Say "Worker parado ($want)"
        }
        $current = $want
    }
    Start-Sleep -Seconds 2
}
