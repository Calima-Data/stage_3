# Stage 3: pasos exactos en el laboratorio

Para abrirla en clase: OneDrive (web), carpeta `UNI/BD/stage3/docs/PASOS_LABORATORIO.md`.

## 0. Reparto y tiempo

| PC | Qué hace | Quién |
|---|---|---|
| **INFRA** | Gutenberg de prueba (mock), coordinador, gateway y **todos los comandos**. Desde él se graba | La persona que dirige |
| **PC1, PC2, PC3, PC4** | Un worker cada uno (`pc1` … `pc4`) | El resto. Solo actúan cuando se diga |

- Hoja en papel con el nombre de cada PC y su IP. Más abajo, `<INFRA>` es la IP del PC de infraestructura.
- Tiempo total: **unas 3 h 15 min** (20 min de preparación, 1 h para el diseño A, 20 min de vídeo y 1 h 10 min para el diseño B).
- **Solo hay 4 PCs** (INFRA más 3 workers): no uséis PC4, poned `3nodes` donde dice `4nodes` y omitid `bench LABEL=3nodes` y el caos `three-nodes`.

**Normas para todos durante la sesión:**
- **No hagáis clic dentro de las ventanas negras.** En Windows, seleccionar texto congela el programa. Si el título de la ventana empieza por «Seleccionar», pulsad **Esc**.
- No cerréis ventanas ni bloqueéis la sesión.
- Durante un benchmark o un caos, **nadie toca los PCs worker** salvo que se pida.

## 1. Antes de ir (en casa)

1. Llevad el paquete: `UNI/BD/stage3/dist/stage3-lab.zip` (116 MB, ya está en OneDrive). Copiadlo también a un **pendrive** por si acaso.
2. Opcional, por si los PCs del laboratorio no tienen Java 17: descargad el **ZIP** de *Temurin JDK 17 – Windows x64* (adoptium.net) y copiadlo al pendrive.
3. No hace falta subir nada a GitHub antes de ir.

## 2. En los 5 PCs (10 min)

Abrid **PowerShell** (tecla Windows y escribid «PowerShell»).

```powershell
java -version
```

- Si dice **17** o un número mayor: seguid.
- Si dice 1.8, 11 o «no se reconoce»: descomprimid el ZIP del JDK en `C:\jdk17` y ejecutad esto en **cada** terminal que abráis en ese PC:
  ```powershell
  $env:Path = (Resolve-Path C:\jdk17\jdk-17*\bin).Path + ";" + $env:Path
  ```

Descargad `stage3-lab.zip` (desde OneDrive o desde el pendrive) a **Descargas** y descomprimidlo en el disco local:

```powershell
New-Item -ItemType Directory -Force C:\stage3
Expand-Archive -Path "$HOME\Downloads\stage3-lab.zip" -DestinationPath C:\stage3
cd C:\stage3\stage3
ipconfig
```

- Si no os deja crear `C:\stage3`, usad `$HOME\stage3` en las tres rutas. **Nunca** lo pongáis en OneDrive ni en una unidad de red.
- Apuntad en la hoja la **Dirección IPv4** del adaptador **Ethernet**. Ignorad las de VirtualBox (`192.168.56.x`), WSL y Hyper-V.

> **PCs con Linux:** `unzip stage3-lab.zip -d /tmp/stage3`, `cd /tmp/stage3/stage3` y `ip a` para ver la IP. Los comandos `java ...` son idénticos. Para `L` usad `L() { java -jar tools/target/tools.jar "$@"; }`.

## 3. Arrancar el DISEÑO A

### 3.1 PC INFRA: 4 ventanas de PowerShell

En **cada una**, primero: `cd C:\stage3\stage3`

| Ventana | Comando (se queda en marcha) |
|---|---|
| T1 mock | `java -jar tools/target/tools.jar mock` |
| T2 coordinador | `java "-DCONFIG=deploy/designA/coordinator.properties" -jar coordinator/target/coordinator.jar` |
| T3 gateway | `java "-DCONFIG=deploy/designA/gateway.properties" -jar gateway/target/gateway.jar` |
| T4 comandos | `function L { java -jar tools/target/tools.jar @args }` |

- Las **comillas** de `"-DCONFIG=..."` son necesarias en PowerShell.
- Si aparece la ventana del cortafuegos de Windows, pulsad **«Permitir acceso»**. Si pide contraseña de administrador, id a la sección 9.
- La función `L` solo existe en T4. Si abrís otra ventana, hay que definirla de nuevo.

**Comprobación de red (obligatoria):** desde el navegador de **cualquier PC worker**, abrid `http://<INFRA>:7900/1`. Tiene que salir el texto de un libro. Si no carga, el cortafuegos del INFRA está bloqueando: id a la sección 9.

### 3.2 Cada PC worker: 1 ventana de PowerShell

```powershell
cd C:\stage3\stage3
java "-DCONFIG=deploy/designA/worker.properties" -jar worker/target/worker.jar supervise INFRA_HOST=<INFRA> WORKER_ID=pc1
```

- En PC2 `WORKER_ID=pc2`, en PC3 `WORKER_ID=pc3` y en PC4 `WORKER_ID=pc4`, **en minúsculas**.
- Ejemplo: `... supervise INFRA_HOST=10.22.1.15 WORKER_ID=pc3`.
- El orden de los nombres importa. Las pruebas de caos paran siempre los últimos: `pc4`; luego `pc3` y `pc4`; luego `pc2`, `pc3` y `pc4`. `pc1` nunca cae.

### 3.3 Comprobación (INFRA, ventana T4)

```powershell
L status
```

Tienen que salir **pc1, pc2, pc3 y pc4**, cada uno con la **IP de su PC** en la columna `url`, `alive true`, `pool true` y `ready`. En «Gateway pool» tienen que aparecer los 4.

Si un worker sale con `alive false` o no aparece, comprobadlo desde T4:

```powershell
Test-NetConnection <IP de ese PC> -Port 7100
```

Tiene que salir `TcpTestSucceeded : True`. Si sale `False`, el cortafuegos de ese PC bloquea el puerto: id a la sección 9.

## 4. Experimentos del DISEÑO A (unos 60 min)

Todos los comandos se escriben en **T4 del INFRA**. Cada uno termina con un resumen y guarda sus datos en `results/runs/<run_id>/`. **Antes de cada paso**, ejecutad `L status` y comprobad que están vivos los workers que tocan.

| # | Quién | Qué hacer exactamente | Duración |
|---|---|---|---|
| 1 | INFRA | `L matrix LABEL=4nodes` | 2 min |
| 2 | INFRA | `L trace LABEL=4nodes DOWN_S=20`. Para y rearranca pc4 él solo: **nadie toca nada** | 2 min |
| 3 | INFRA | `L bench LABEL=4nodes` | 10 min |
| 4 | **PC4** | **Ctrl+C** en su ventana. Se queda parado | — |
| | INFRA | Esperad 10 s y ejecutad `L status` (pc4 tiene que salir `alive false`). Luego `L bench LABEL=3nodes` | 8 min |
| 5 | **PC3** | **Ctrl+C** | — |
| | INFRA | `L status` y después `L bench LABEL=2nodes` | 8 min |
| 6 | **PC2** | **Ctrl+C** | — |
| | INFRA | `L status` y después `L bench LABEL=1node` | 8 min |
| 7 | **PC2, PC3, PC4** | Flecha **↑** y **Enter** (repite el comando de arranque) | — |
| | INFRA | `L status`, hasta que los 4 salgan `alive true` y `ready` | 1 min |
| 8 | INFRA | `L chaos LABEL=4nodes SCENARIO=one-node`. Para pc4 él solo y lo rearranca a los 40 s | 4 min |
| 9 | INFRA | `L status` (los 4 `ready`) y después `L chaos LABEL=4nodes SCENARIO=one-node` (repetición) | 4 min |
| 10 | INFRA | `L status` y después `L chaos LABEL=4nodes SCENARIO=two-nodes` (caen pc3 y pc4) | 4 min |
| 11 | INFRA | `L status` y después `L chaos LABEL=4nodes SCENARIO=three-nodes` (caen pc2, pc3 y pc4) | 4 min |

- **No apaguéis nada durante un benchmark.** Cada benchmark y cada caos empieza vaciando el clúster, así que cada ejecución es independiente.
- En los pasos 2 y 8–11, los workers que se paran los rearranca su supervisor solo. Su ventana muestra `worker stopped on purpose ... restarting`. **No los toquéis.**
- El primer `bench` tarda un poco más al principio: calcula una vez las respuestas de referencia.
- Si algo lleva colgado más de 15 min: **Ctrl+C** en T4, `L reset` y repetid ese paso.

**Si vais justos de tiempo**, saltad los pasos 4 (3nodes) y 9 (repetición). En ese caso, en el paso 5 parad PC3 **y** PC4.

## 5. Vídeo, parte del diseño A (20 min)

Grabad la pantalla del INFRA con **Win+G** (Xbox Game Bar), OBS o, si no hay ninguno, con un móvil. Con otro móvil, grabad el momento de desenchufar el cable. Decid en voz alta el **run ID** que imprime cada comando.

1. **Presentación** (30 s): qué es el sistema y en qué se diferencian A y B.
2. **Despliegue:** `L status` y explicad que hay 4 IPs distintas, una por PC.
3. **Carga:** abrid una 5.ª ventana en el INFRA y ejecutad:
   ```powershell
   cd C:\stage3\stage3
   java -jar workload/course-client/load-test.jar http://localhost:8080
   ```
   Dejadlo 1–2 minutos para que se vean las líneas de cada minuto, y pulsad **Ctrl+C**.
4. **Descubrimiento y readiness:** en el navegador del INFRA, abrid `http://localhost:8081/admin/pool`.
   - `L roles WORKER=pc2 "ROLES=ingest,index"` y recargad la página: pc2 **ya no está** en el grupo.
   - `L roles WORKER=pc2 "ROLES=ingest,index,search"` y recargad: pc2 **vuelve**.
   - Las comillas de `"ROLES=..."` son necesarias: sin ellas, PowerShell rompe la coma.
5. **Fallo real con el cable:** `L chaos LABEL=video SCENARIO=one-node FAULT=manual`
   - Primero indexa 150 libros (1–2 min).
   - Cuando salga `>>> Disconnect now the machine(s) of [pc4]`: el de **PC4 desenchufa el cable de red** (grabadlo con el móvil) y en el INFRA se pulsa **Enter**.
   - Comentad que las búsquedas siguen respondiendo.
   - Cuando salga `>>> Reconnect ...`: **enchufad el cable** de PC4 y pulsad **Enter** en el INFRA.
6. **Recuperación:** enseñad el resumen final: `Continuously available` e `Integrity ... no_data_loss_observed=true`. Después, `L status`: pc4 tiene que volver a `alive true` y `ready` en menos de 1 minuto.
   - Si al minuto no ha vuelto: en PC4, **Ctrl+C**, flecha **↑** y **Enter**.
7. Parad la grabación.

## 6. Cambiar al DISEÑO B (10 min)

1. **Ctrl+C** en: PC1, PC2, PC3, PC4, T3 (gateway) y T2 (coordinador). **T1 (mock) se queda en marcha.**
2. INFRA, en T2:
   ```powershell
   java "-DCONFIG=deploy/designB/coordinator.properties" -jar coordinator/target/coordinator.jar
   ```
3. INFRA, en T3:
   ```powershell
   java "-DCONFIG=deploy/designB/gateway.properties" -jar gateway/target/gateway.jar
   ```
4. Workers **de uno en uno, por orden PC1 → PC2 → PC3 → PC4, dejando 10 segundos entre cada uno**:
   ```powershell
   java "-DCONFIG=deploy/designB/worker.properties" -jar worker/target/worker.jar supervise INFRA_HOST=<INFRA> WORKER_ID=pc1
   ```
   Cambiad `pc1` por `pc2`, `pc3` y `pc4` en cada PC.
5. En T4: `L status` tiene que decir `design B` y mostrar los 4 workers `alive true` y `ready`.
6. Comprobad Hazelcast: en el navegador, abrid `http://<IP de PC1>:7100/internal/hz/placement`. Tienen que salir **4 miembros**.
   - Si sale 1 solo: comprobad desde T4 `Test-NetConnection <IP PCx> -Port 5701` en cada worker.
   - Después parad los 4 workers y arrancadlos otra vez añadiendo al final del comando (todo junto, con las comillas):
     `"HZ_MEMBERS=<IP1>:5701,<IP2>:5701,<IP3>:5701,<IP4>:5701"`

## 7. Experimentos del DISEÑO B (unos 70 min)

Son **exactamente los pasos 1 a 11 de la sección 4**, con las mismas etiquetas. Hay dos diferencias:

- En el paso 7, rearrancad PC2, PC3 y PC4 **de uno en uno, con 10 s entre cada uno**.
- **Justo después del paso 10** (`two-nodes`), ejecutad:
  ```powershell
  L recover-index LABEL=4nodes
  ```
  En B, perder 2 nodos a la vez con 1 backup puede perder trozos del índice. Es el resultado que hay que explicar, y este comando los reconstruye.

**Vídeo, parte del diseño B:** grabad la pantalla durante el **paso 8**.
- Antes de lanzarlo: `L status` y la página `http://<IP PC1>:7100/internal/hz/placement` (particiones y backups de cada miembro).
- Lanzad `L chaos LABEL=4nodes SCENARIO=one-node`. Mientras pc4 está caído, recargad la página de placement: sus particiones pasan a los demás.
- Enseñad el resumen final.
- Cerrad con **una frase**: qué diseño recomendáis y por qué, con los números.

## 8. Al terminar (10 min)

En T4 del INFRA:

```powershell
Compress-Archive -Path results -DestinationPath "$HOME\Desktop\resultados-lab.zip"
```

1. Subid `resultados-lab.zip` a **OneDrive** (navegador → carpeta `UNI/BD/stage3/`) **y** copiadlo al pendrive.
2. Subid también los **vídeos** (o llevadlos en el móvil o el pendrive).
3. Ctrl+C en todas las ventanas de todos los PCs. Opcional: `Remove-Item -Recurse -Force C:\stage3`.
4. En casa: pasadle a Claude `resultados-lab.zip` y el enlace del vídeo. Hace las gráficas, cambia las tablas del piloto en el informe, regenera el PDF y sube el repositorio.

## 9. Si algo falla

| Síntoma | Qué hacer |
|---|---|
| `http://<INFRA>:7900/1` no carga desde un worker, o un worker sale `alive false` | Es el **cortafuegos**. Si al arrancar `java` salió la ventana «Permitir acceso», aceptadla. Si pide administrador, pedid al profesor o al técnico que permita `java`, o que abra los puertos **7000 y 7900** (INFRA) y **7100 y 5701** (workers). Alternativa: arrancad los PCs en **Linux** si el laboratorio lo permite |
| El worker sale con `127.0.0.1` o con una IP rara (`192.168.56.x`) | Añadid al comando del worker `ADVERTISE_HOST=<IP de ese PC>` |
| `Address already in use` | Ya hay algo usando ese puerto: cerrad la ventana anterior. Si es el gateway (8080), arrancadlo añadiendo `PORT=8090` y añadid `GATEWAY_URL=http://localhost:8090` al final de **cada** comando `L` |
| `design_mismatch` al arrancar un worker | Ese worker tiene `designA`/`designB` distinto del coordinador: revisad `-DCONFIG` |
| `Cannot stop N of N workers` en un caos | Hay menos workers vivos de los que deberían: esperad, `L status` y repetid |
| Una ventana se queda congelada | Pulsad **Esc** (alguien hizo clic dentro) |
| El benchmark se queda en «Pipeline» | Comprobad `http://<INFRA>:7900/1` y `L status` (los workers tienen que tener `ingest`). Después **Ctrl+C**, `L reset` y repetid |
| `java` no se reconoce | El paso de `$env:Path` de la sección 2 hay que hacerlo en **cada** ventana nueva |

## 10. Plan B: máquinas virtuales (solo si el cortafuegos de Windows lo bloquea todo)

- **Una VM por PC físico, nunca varias en el mismo PC.** El enunciado exige instancias en ordenadores físicos distintos.
- **Red en «Adaptador puente» (bridged), no en NAT.**
  - Con «NAT», las VMs no aceptan conexiones de fuera y todas tienen la misma IP (`10.0.2.15`).
  - Con «Red NAT», solo se ven las VMs del mismo PC.

Configuración de cada VM (VirtualBox, con la VM apagada):

1. Configuración → Red → Adaptador 1 → Conectado a: **Adaptador puente** → Nombre: la tarjeta **Ethernet** del PC.
2. Avanzadas → Dirección MAC → **botón de regenerar**. Si todas las VMs salen de la misma imagen, tendrían la misma MAC y la misma IP.
3. Recursos: al menos **2 CPU y 3 GB de RAM** (4 GB en la VM del INFRA).

Dentro de cada VM (Linux):

1. Ejecutad `ip a`. La IP tiene que estar en el **mismo rango que la del PC físico**. Si sale `10.0.2.x`, el adaptador sigue en NAT. Si no sale ninguna IP, la red de la universidad no da dirección a las VMs y este plan no sirve.
2. Copiad el zip **al disco de la VM**, no a una carpeta compartida con el PC. Después: `unzip stage3-lab.zip -d ~/stage3` y `cd ~/stage3/stage3`.
3. Si no hay Java 17, descargad el `.tar.gz` de Temurin 17 para Linux x64. Después: `tar xzf OpenJDK17*.tar.gz -C ~` y `export PATH=$(ls -d ~/jdk-17*)/bin:$PATH`. No hace falta `sudo`.
4. Los comandos son los mismos de esta guía, cambiando la ruta del principio y usando `L() { java -jar tools/target/tools.jar "$@"; }`. Las IPs que se apuntan y se usan (`<INFRA>`, `L status`, navegador) son **las de las VMs**.

Para el informe: anotad que cada nodo es una VM Linux (vCPU, RAM) sobre un PC físico distinto, junto con el modelo de ese PC.
