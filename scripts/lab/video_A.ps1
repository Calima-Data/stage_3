# Guion del video, parte del diseno A. Ejecutar con video_A.bat (doble clic) mientras se graba la pantalla.
$ErrorActionPreference = 'Continue'
Set-Location C:\stage3lab\stage3
$Host.UI.RawUI.WindowTitle = '[Stage 3] Search Engine Project - Calima Data (ULPGC)'
function L { & java -jar tools/target/tools.jar @args }
function Caption($t) { Write-Host ''; Write-Host ">>> $t" -ForegroundColor Yellow }
function Next($t) { Write-Host ''; Read-Host "[Pulsa Enter] $t" | Out-Null }
function Pool {
    $b = (Invoke-RestMethod http://localhost:8081/admin/pool).backends
    Write-Host "  Grupo de busqueda del gateway ($($b.Count) instancias READY):" -ForegroundColor Cyan
    foreach ($x in $b) { Write-Host ("    {0,-5} {1}" -f $x.worker_id, $x.url) -ForegroundColor Cyan }
}
function InPool($id) { ((Invoke-RestMethod http://localhost:8081/admin/pool).backends | Where-Object { $_.worker_id -eq $id }) -ne $null }

Clear-Host
Write-Host '[Stage 3] Search Engine Project - Calima Data (ULPGC)' -ForegroundColor Green
Caption 'El buscador del Stage 2 desplegado en un cluster de PCs del laboratorio.'
Caption 'Diseno A: cada replica de busqueda guarda una copia COMPLETA del indice (SQLite), alimentada por un log versionado del coordinador.'
Caption 'Diseno B: un unico indice repartido por terminos en la RAM de todos los workers (Hazelcast), con 1 backup por particion.'
Next 'para ver el despliegue'

Caption 'DISENO A desplegado: 4 workers en 4 PCs fisicos distintos (columna url = IP de cada PC).'
Caption 'Este portatil es la infraestructura: coordinador (cola de tareas + registro con health checks) y gateway.'
L status
Next 'para lanzar carga'

Caption 'Carga representativa: el cliente de carga de la asignatura contra el gateway, durante 70 s.'
$before = (Invoke-RestMethod http://localhost:8081/admin/stats).served_by
$p = Start-Process java -ArgumentList '-jar', 'workload/course-client/load-test.jar', 'http://localhost:8080' -NoNewWindow -PassThru
Start-Sleep -Seconds 70
Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
$after = (Invoke-RestMethod http://localhost:8081/admin/stats).served_by
Caption 'Busquedas atendidas por cada worker durante la carga (reparto del gateway):'
foreach ($id in 'pc1', 'pc2', 'pc3', 'pc4') { Write-Host ("    {0}: {1}" -f $id, ([long]$after.$id - [long]$before.$id)) -ForegroundColor Cyan }
Next 'para la demostracion de descubrimiento y readiness'

Caption 'Descubrimiento y readiness: el gateway solo envia busquedas a instancias READY del registro.'
Pool
Caption 'Quitamos a pc2 el rol de busqueda (sigue ingiriendo e indexando):'
L roles WORKER=pc2 "ROLES=ingest,index"
Start-Sleep -Seconds 3
Pool
Caption 'pc2 ha salido del grupo. Le devolvemos el rol de busqueda:'
L roles WORKER=pc2 "ROLES=ingest,index,search"
for ($i = 0; ($i -lt 30) -and -not (InPool 'pc2'); $i++) { Start-Sleep -Seconds 1 }
Pool
Caption 'pc2 ha pasado su readiness check y vuelve a recibir busquedas.'
Next 'para el fallo real (cable de red de PC4)'

Caption 'FALLO REAL CON CARGA ACTIVA: vamos a desconectar el cable de red de PC4 (10.22.146.90).'
Write-Host '  1) Primero indexa 150 libros (1-2 min).' -ForegroundColor White
Write-Host '  2) Cuando salga "Disconnect now": DESENCHUFA el cable de PC4 y pulsa Enter aqui.' -ForegroundColor White
Write-Host '  3) Cuando salga "Reconnect": ENCHUFA el cable de PC4 y pulsa Enter aqui.' -ForegroundColor White
L chaos LABEL=video SCENARIO=one-node FAULT=manual
Caption 'Recuperacion: esperamos a que pc4 vuelva al grupo ...'
for ($i = 0; ($i -lt 90) -and -not (InPool 'pc4'); $i++) { Start-Sleep -Seconds 1 }
L status
Caption 'Fin de la parte del diseno A.'
Read-Host '[Pulsa Enter para cerrar]' | Out-Null
