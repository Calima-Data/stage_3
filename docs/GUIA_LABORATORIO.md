# Guía del laboratorio — Stage 3 (Calima Data)

Esta guía es para el grupo. Explica qué hay que hacer en los ordenadores de clase, en qué orden,
con qué comandos y qué grabar para el vídeo. Todo el código está hecho y probado en un solo
ordenador; lo que falta solo se puede hacer en el laboratorio.

## 0. ¿Hay que ir a los ordenadores de clase? Sí

El enunciado lo exige en varios puntos:

- Cada servicio debe tener **al menos dos instancias en ordenadores físicos distintos** («varios contenedores en un ordenador no demuestran despliegue entre máquinas»).
- Los fallos se provocan **en el despliegue del laboratorio**, con la carga en marcha.
- El vídeo es «una demostración en el laboratorio usando el hardware asignado».
- El README debe explicar cómo desplegar cada diseño **en las máquinas del laboratorio**.

Los resultados de `results/pilot/` se hicieron en un portátil (varios procesos en una máquina). Sirven para comprobar que todo funciona y como referencia, **pero no sustituyen a los del laboratorio**.

## 1. Antes de ir (en casa, 30 minutos)

1. **Crear el repositorio** `https://github.com/Calima-Data/stage_3` (vacío, sin README) y subir la carpeta `stage3`:
   ```bash
   cd stage3
   git remote add origin https://github.com/Calima-Data/stage_3.git
   git push -u origin main
   ```
   Git pedirá iniciar sesión en GitHub (el token antiguo está revocado). **No pongáis tokens dentro de la URL.**
2. **Compilar y empaquetar** para el USB (por si en clase no hay Maven o internet):
   ```bash
   mvn clean package -DskipTests
   python scripts/make_dist.py        # crea dist/stage3-lab.zip (~150 MB, incluye el corpus)
   ```
   Copiad `dist/stage3-lab.zip` a un pendrive.
3. **Repartir los ordenadores.** Lo ideal son **5 PCs**: 1 de infraestructura y 4 workers. Con 4 PCs: 1 de infraestructura y 3 workers (entonces las configuraciones son 1, 2 y 3 nodos). Apuntad en una hoja qué PC es cada uno y su IP.
4. Reservad unas **3 horas**: 1 h por diseño, más preparación y vídeo.

## 2. Preparar cada PC del laboratorio (10 minutos)

En **cada** PC:

1. Abrid una terminal (PowerShell en Windows o terminal en Linux) y comprobad Java: `java -version` → tiene que ser **17 o superior**.
   - Si no hay Java 17: descargad el ZIP de *Temurin JDK 17* (adoptium.net), descomprimidlo en el escritorio y usad la ruta completa, por ejemplo `C:\Users\...\jdk-17\bin\java.exe` en lugar de `java`. No hace falta instalarlo ni ser administrador.
2. Descomprimid `stage3-lab.zip` en el **disco local** (`C:\stage3` en Windows o `/tmp/stage3` en Linux). **No** lo pongáis en OneDrive ni en una unidad de red: SQLite necesita disco local.
3. Entrad en la carpeta: `cd C:\stage3\stage3` (o `cd /tmp/stage3/stage3`).
4. Apuntad la IP del PC: `ipconfig` en Windows (dirección IPv4) o `ip a` en Linux.

Llamaremos **INFRA** a la IP del PC de infraestructura.

## 3. Diseño A — arrancar el clúster

**PC de infraestructura: 4 terminales**, cada una desde la carpeta `stage3`:

```bash
java -jar tools/target/tools.jar mock
java -DCONFIG=deploy/designA/coordinator.properties -jar coordinator/target/coordinator.jar
java -DCONFIG=deploy/designA/gateway.properties -jar gateway/target/gateway.jar
java -jar tools/target/tools.jar status          # esta queda libre para los comandos de las pruebas
```

**Cada PC worker: 1 terminal**, cambiando `<INFRA>` por la IP de la infraestructura:

```bash
java -DCONFIG=deploy/designA/worker.properties -jar worker/target/worker.jar supervise INFRA_HOST=<INFRA>
```

**Comprobación** (en el PC de infraestructura): `java -jar tools/target/tools.jar status`

- Tienen que salir **todos los workers**, cada uno con la **IP de su PC**, `alive true`, `pool true` y `ready`.
- Si un worker no aparece o sale `alive false`, el cortafuegos está bloqueando el puerto 7100: mirad la sección 9.
- Si un worker aparece con `127.0.0.1`, añadid `ADVERTISE_HOST=<su IP>` a su comando.

> Truco: para no escribir tanto, en el PC de infraestructura usad `L="java -jar tools/target/tools.jar"` en Linux/Git Bash, o `function L { java -jar tools/target/tools.jar @args }` en PowerShell. Abajo se escribe `L` para abreviar.

## 4. Diseño A — experimentos (unos 50 minutos)

Ejecutadlos **en este orden** desde el PC de infraestructura. Cada uno imprime un resumen y guarda todo en `results/runs/<run_id>/`. `LABEL` es el número de nodos que hay en marcha.

| # | Comando | Tiempo | Qué demuestra |
|---|---|---|---|
| 1 | `L matrix LABEL=4nodes` | 2 min | Cada worker ingesta, indexa y busca (matriz nodo × tarea) |
| 2 | `L trace LABEL=4nodes DOWN_S=20` | 2 min | Una instancia entra, otra cae y sale del grupo, y vuelve a servir |
| 3 | `L bench LABEL=4nodes` | 8–10 min | Benchmark con 4 nodos |
| 4 | Parad el worker del PC4 (Ctrl+C) → `L bench LABEL=3nodes` | 8 min | Escalado: 3 nodos |
| 5 | Parad el worker del PC3 → `L bench LABEL=2nodes` | 8 min | Escalado: 2 nodos |
| 6 | Parad el worker del PC2 → `L bench LABEL=1node` | 8 min | Baseline: 1 nodo |
| 7 | Arrancad otra vez los workers de PC2, PC3 y PC4; comprobad con `L status` | 1 min | |
| 8 | `L chaos LABEL=4nodes SCENARIO=one-node` | 4 min | Cae 1 nodo con carga activa (obligatorio) |
| 9 | `L chaos LABEL=4nodes SCENARIO=one-node` | 4 min | Repetición (restaurar y repetir) |
| 10 | `L chaos LABEL=4nodes SCENARIO=two-nodes` | 4 min | Caen 2 nodos a la vez |
| 11 | `L chaos LABEL=4nodes SCENARIO=three-nodes` | 4 min | Prueba límite: solo sobrevive 1 |

Notas:

- **No apaguéis nada durante un benchmark.** Cada benchmark empieza vaciando los datos (`reset`), así que las ejecuciones son independientes.
- En el caos con `FAULT=halt` (por defecto), el propio programa para los workers víctima y su supervisor los vuelve a arrancar a los 40 s. **No toquéis esos PCs.**
- Si algo se cuelga más de 15 minutos, cortadlo con Ctrl+C, ejecutad `L reset` y repetid ese paso.

## 5. Diseño B — cambiar de diseño y repetir

1. **Parad todo**: Ctrl+C en todas las terminales de todos los PCs (workers, gateway y coordinador; el *mock* puede seguir).
2. Arrancad lo mismo cambiando `designA` por `designB` en las tres rutas `-DCONFIG=`. **Arrancad los workers de uno en uno, con unos 5 segundos entre cada uno**, para que se unan al mismo clúster Hazelcast.
3. Comprobad con `L status`. Para ver dónde vive el índice, en el navegador o con curl: `http://<IP de un worker>:7100/internal/hz/placement`. Salen las particiones de cada miembro y sus backups.
4. Repetid los pasos 1 a 11 de la tabla anterior. Al terminar el paso 10 (`two-nodes`), ejecutad además:
   ```bash
   L recover-index LABEL=4nodes
   ```
   En B, perder 2 nodos a la vez con 1 backup **puede perder particiones del índice** (es el resultado que hay que explicar). Este comando las vuelve a indexar desde el datalake y lo deja documentado.

## 6. El vídeo (4–7 minutos, máximo 10)

Grabad la pantalla del PC de infraestructura con OBS o con la Xbox Game Bar (Win+G), y con el móvil los momentos físicos (el cable). Título: **[Stage 3] Search Engine Project – Calima Data (ULPGC)**. Subidlo a YouTube como **«No listado»** y poned el enlace en el README y en el informe.

| Minuto | Qué se ve | Cómo |
|---|---|---|
| 0:00–0:30 | Presentación: qué es el sistema y cuáles son los dos diseños | Diapositiva o diagrama `docs/figures/design_a.svg` |
| 0:30–1:15 | Diseño A desplegado: `L status` con los workers en PCs distintos (IPs distintas) | Terminal |
| 1:15–1:45 | Carga representativa: `L bench ...` en marcha, o el cliente del profesor: `java -jar workload/course-client/load-test.jar http://<INFRA>:8080` | Terminal |
| 1:45–2:30 | Descubrimiento y readiness: `L roles WORKER=<id> ROLES=ingest,index` (sale del grupo) y luego `ROLES=ingest,index,search` (vuelve), con `http://<INFRA>:8081/admin/pool` en el navegador | Terminal y navegador |
| 2:30–4:00 | **Fallo controlado**: `L chaos LABEL=video SCENARIO=one-node FAULT=manual`. Cuando lo pida, **desenchufad el cable de red** de un PC worker (grabadlo con el móvil) y pulsad Enter. Se ve que las búsquedas siguen respondiendo. A los 40 s pide reconectarlo: enchufad y pulsad Enter | Terminal y móvil |
| 4:00–4:40 | Recuperación y datos: el resumen del caos (`Continuously available`, `Integrity ... no_data_loss_observed=true`) | Terminal |
| 4:40–5:40 | Diseño B: `L status`, `/internal/hz/placement` (particiones y backups por miembro) y un `chaos` de un nodo con su resumen | Terminal y navegador |
| 5:40–6:15 | Conclusión: qué diseño se recomienda y por qué (una frase con los números) | Voz |

Narrad o poned subtítulos diciendo **el run ID** que se ve en pantalla (lo imprime cada comando).

## 7. Al terminar en el laboratorio

1. En el PC de infraestructura, toda la carpeta `results/` contiene los resultados. **Copiadla al pendrive** o subidla directamente:
   ```bash
   git add results && git commit -m "Lab results" && git push
   ```
2. Copiad también los logs de los workers (`data/worker/...` no hace falta; basta con `results/`).
3. En casa: `python scripts/plot_results.py`. Genera `results/figures/` con las gráficas, `tables.md` (las tablas A frente a B con run IDs) y `runs_used.csv`.
4. Copiad las tablas de `results/figures/tables.md` en la sección 5 de `docs/REPORT.md`, revisad las conclusiones de la sección 6 con los números del laboratorio y generad el PDF:
   ```bash
   python scripts/build_pdf.py docs/REPORT.md
   ```
5. Subid **un único PDF** al campus virtual (lo sube solo una persona) con el enlace al repo y al vídeo.

## 8. Qué mirar en los resultados (para el informe)

- **Ingesta e indexado** (`pipeline`): documentos por segundo con 1, 2, 3 y 4 nodos. ¿Escala? En A el log del coordinador serializa las publicaciones; en B escriben todos los miembros en paralelo.
- **Búsqueda** (`search`): consultas por segundo, p95 y máximo por número de nodos y clientes. En A cada consulta es local; en B viaja por la red al dueño de cada término.
- **Búsqueda mientras se indexa** (`mixed`): cuánto cae el rendimiento. Es la corrección del profesor del Stage 2: contadlo tal cual sale.
- **Frescura** (`freshness`): A tarda lo que la réplica más lenta en aplicar el log; B publica a la vez para todos.
- **Recursos**: en A cada réplica guarda el índice entero (MB × nodos); en B el índice se reparte y se duplica una vez (backup).
- **Caos**: peticiones fallidas, segundos sin servicio, tiempo de detección (`declared_dead_after_ms`), tareas recogidas por otro worker (`tasks_taken_over`) y la integridad. En B con dos nodos caídos se espera pérdida en el índice (prueba límite), recuperable con `recover-index`.

## 9. Problemas frecuentes

| Síntoma | Causa y solución |
|---|---|
| `java -version` muestra 8 u 11 | Usad un JDK 17 portable (sección 2) |
| Un worker no aparece en `status`, o sale `alive false` | El cortafuegos de Windows bloquea el puerto. Si al arrancar sale la ventana «Permitir acceso», aceptadla. Probad desde la infraestructura: `curl http://<IP worker>:7100/health`. Si no hay permisos de administrador, pedid al profesor que abra los puertos 7000, 7100, 5701 y 8080, o usad PCs con Linux |
| El worker aparece con `127.0.0.1` | Añadid `ADVERTISE_HOST=<IP del PC>` a su comando |
| `Address already in use` | Ya hay un proceso usando ese puerto: cerrad la terminal anterior. En la infraestructura podéis usar otro puerto para el gateway (`PORT=8090`), pero entonces añadid `GATEWAY_URL=http://localhost:8090` a cada comando `L` |
| En B, los workers forman clústeres separados (`/internal/hz/placement` muestra un solo miembro) | Arrancadlos de uno en uno, o pasad a todos `HZ_MEMBERS=<ip1>:5701,<ip2>:5701,<ip3>:5701,<ip4>:5701` |
| `design_mismatch` al arrancar un worker | Ese worker usa otro diseño que el coordinador: revisad `designA`/`designB` en `-DCONFIG` |
| El benchmark se queda en «Pipeline» | Comprobad que el mock está arrancado (`http://<INFRA>:7900/1`) y con `L status` que los workers tienen el rol `ingest` |

## 10. Defensa oral (individual, 4 minutos cada uno)

Cada uno presenta **su parte** y **una decisión o un resultado**. Un reparto posible:

| Persona | Parte | Decisión o resultado a defender |
|---|---|---|
| 1 | Coordinador: cola de tareas, tokens y leases, liberación de tareas al morir un worker | Por qué un worker que llega tarde no puede corromper nada (token + ficheros por checksum) |
| 2 | Diseño A: log versionado y réplicas SQLite, regla de readiness | Coste de N copias frente a búsqueda local; frescura |
| 3 | Diseño B: Hazelcast, particiones por término, entry processors, backups | Qué pasa al perder 1 nodo y al perder 2 (prueba límite) |
| 4 | Gateway, descubrimiento, benchmarks y caos | Cómo se mide la disponibilidad y la integridad por separado; la recomendación final |

Preguntas que seguramente harán, con la idea de la respuesta:

- *¿Qué pasa si se cae el coordinador?* Las búsquedas siguen (el gateway mantiene su último grupo y las réplicas su índice), pero no se reparten tareas nuevas ni cambia el enrutado. Es un punto único de fallo declarado (DECISIONS D9).
- *¿Cómo sabe un indexador que un documento está listo?* Solo recibe tareas en estado INGESTED, que se escribe después de guardar las dos copias.
- *¿Cómo se evita indexar dos veces?* Una tarea tiene un solo dueño (claim con lease); una actualización repetida es idempotente (mismo checksum → no cambia nada).
- *¿Por qué A y B dan exactamente los mismos resultados?* El ranking es el mismo código (`SearchLogic`) y se comprueba contra una referencia antes de medir (`equivalence.json`).
- *¿Qué cambiaría la decisión?* Por ejemplo: un índice que no cabe en un disco (favorece B), muchas más consultas que actualizaciones (favorece A), o necesitar frescura inmediata (favorece B).
