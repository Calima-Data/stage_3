# Guion del video, parte del diseno B. Ejecutar con video_B.bat (doble clic) mientras se graba la pantalla.
$ErrorActionPreference = 'Continue'
Set-Location C:\stage3lab\stage3
$Host.UI.RawUI.WindowTitle = '[Stage 3] Search Engine Project - Calima Data (ULPGC)'
function L { & java -jar tools/target/tools.jar @args }
function Caption($t) { Write-Host ''; Write-Host ">>> $t" -ForegroundColor Yellow }
function Next($t) { Write-Host ''; Read-Host "[Pulsa Enter] $t" | Out-Null }
function Placement {
    $p = Invoke-RestMethod http://10.22.146.87:7100/internal/hz/placement
    Write-Host ("  {0} particiones, {1} backup por particion. Reparto por miembro (IP:puerto):" -f $p.partitions, $p.backups_per_partition) -ForegroundColor Cyan
    foreach ($m in $p.members) { Write-Host ("    {0,-22} propias {1,4}   backups {2,4}" -f $m.member, $m.owned, $m.backups) -ForegroundColor Cyan }
}
function InPool($id) { ((Invoke-RestMethod http://localhost:8081/admin/pool).backends | Where-Object { $_.worker_id -eq $id }) -ne $null }

Clear-Host
Write-Host '[Stage 3] Search Engine Project - Calima Data (ULPGC) - Diseno B' -ForegroundColor Green
Caption 'DISENO B: el indice es un mapa Hazelcast repartido por terminos en la RAM de los 4 workers.'
L status
Next 'para ver donde vive el indice'

Caption 'Colocacion del indice: cada PC es dueno de una parte de las particiones y guarda el backup de otras.'
Placement
Next 'para el fallo con carga activa'

Caption 'FALLO CON CARGA ACTIVA: parada controlada del worker de PC4; su supervisor lo rearranca a los 40 s.'
Caption 'Hazelcast promueve los backups de PC4 en los demas miembros y las busquedas siguen respondiendo.'
L chaos LABEL=video SCENARIO=one-node
Caption 'Recuperacion: esperamos a que pc4 vuelva ...'
for ($i = 0; ($i -lt 90) -and -not (InPool 'pc4'); $i++) { Start-Sleep -Seconds 1 }
L status
Caption 'Las particiones se reparten otra vez entre los 4 miembros:'
Placement
Caption 'Fin de la parte del diseno B.'
Read-Host '[Pulsa Enter para cerrar]' | Out-Null
