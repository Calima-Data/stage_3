# Plan del Stage 3 (Calima Data)

## Qué pide el enunciado (resumen)

- Los tres servicios (crawling/ingesta, indexado, búsqueda) con **≥2 instancias en ordenadores físicos distintos**, en **dos diseños distintos** que se comparan.
- **Workers intercambiables**: cualquier worker puede ingestar, indexar y buscar; cambiar de rol sin tocar código; matriz nodo × tarea con evidencias (ids de tarea/petición).
- **Descubrimiento automático + readiness**: las búsquedas solo van a instancias listas; trazar alta, baja y recuperación de una instancia.
- **Benchmark comparativo** (ingesta docs/s, indexado docs/s, búsqueda qps/media/p95/máx/errores, frescura del índice, CPU/memoria/red por nodo, recuperación) con baseline + ≥3 configuraciones de escalado.
- **Caos**: tumbar 1 nodo (obligatorio) y 2 nodos a la vez, con carga activa; disponibilidad e integridad por separado.
- **Recomendar un diseño** con datos.
- Entregables: informe PDF, repo `Calima-Data/stage_3`, vídeo de 4–7 min **grabado en el laboratorio**, y defensa oral individual.

**Sí, hay que ir a los ordenadores de clase**: el despliegue en varias máquinas, el caos, los benchmarks de verdad y el vídeo se hacen allí. Aquí se deja todo programado, probado en un solo ordenador y automatizado, para que en el laboratorio solo haya que arrancar procesos y lanzar comandos.

## Los dos zips del campus

Son el cliente de carga del profesor (versión Java 8 y Java 9+; mismo programa). Lanza `GET {url}/documents/palabra1+palabra2` con palabras comunes del inglés y sube la carga cada minuto. **Sí sirve para el Stage 3**: el gateway acepta esa ruta para que el profesor pueda probar nuestro clúster con su herramienta.

## Correcciones del Stage 2 que se arrastran

1. Un rebuild podía borrar un libro publicado después de su lista previa → en Stage 3 no hay rebuild desde lista: las réplicas A reproducen un log ordenado y B reindexa con reencolado (no borra).
2. Un dueño de ingesta caducado podía sobrescribir los ficheros del ganador → ficheros direccionados por contenido (sha256 en el nombre) + finalización protegida con token.
3. El parser de IDs del control cambiaba números (1.5→1) o fallaba en bordes (bucle infinito con `to = 2147483647`) → parser estricto y bucle con `long`.
4. Los cuerpos HTTP podían superar el timeout en Java 17 → plazo total con `sendAsync(...).get(timeout)`.
5. Informe: "Search es independiente de las escrituras" era falso (−24 % con carga mixta) → en Stage 3 se mide búsqueda con y sin indexado en paralelo en ambos diseños y se informa tal cual.

## Decisiones (siempre la opción más sencilla que cumple)

| Tema | Decisión | Por qué |
|---|---|---|
| Lenguaje | Java 17, como el Stage 2 | Se reutiliza el código; en el laboratorio solo hace falta Java |
| Infraestructura | Coordinador y gateway propios en Java (equivalen a Consul + Nginx) | No hay que instalar nada con permisos de administrador en el laboratorio; funciona igual en Windows y Linux |
| Worker | Un único `worker.jar` con roles `ingest,index,search` configurables y cambiables en caliente | Cumple los "workers intercambiables" de forma directa |
| Coordinación | Cola de tareas *pull* en el coordinador (SQLite), con *claims*, *leases* y token; si un worker deja de responder, sus tareas se liberan | Es la evolución del Control Module del Stage 2 |
| Documentos | Datalake local en cada worker, **2 copias en nodos distintos** y servido por HTTP a quien indexa | Sin carpetas compartidas ni copias manuales |
| **Diseño A** | Cada réplica de búsqueda tiene **su índice SQLite completo**; los indexadores publican actualizaciones versionadas en un log del coordinador y cada réplica las aplica | Es el ejemplo A del enunciado y el SQLite del Stage 2 |
| **Diseño B** | Índice **distribuido en memoria con Hazelcast** embebido en los workers (particiones por término + 1 backup) | Es el ejemplo B del enunciado |
| Readiness | A: lista si ha aplicado toda actualización publicada hace más de 5 s. B: lista si está unida al clúster Hazelcast y lo lee | "Refleja la capacidad de servir el estado de índice requerido" |
| Fallos | Parada controlada del proceso (`halt`) mediante un supervisor que lo vuelve a arrancar pasado un tiempo; la desconexión de cable se hace a mano en el vídeo | Experimentos repetibles y automáticos |
| Benchmarks | Una herramienta `lab.jar` que ejecuta todo, guarda los CSV en bruto con *run id* y mide la frescura con libros "marcador" | En el laboratorio, un comando por configuración |
| Escalado | Baseline de 1 nodo y configuraciones de 2, 3 y 4 nodos físicos (por diseño) | "Baseline + ≥3 configuraciones" |
| Caché | Desactivada en los benchmarks de ambos diseños | Comparación justa |

## Pasos de ejecución

1. Crear `stage3/` (repo nuevo, código en la raíz como el stage1), copiando y adaptando el código del Stage 2.
2. Módulos: `common`, `core` (parser, metadatos, ranking BM25 común), `coordinator`, `gateway`, `worker` (A y B), `tools` (Gutenberg simulado, `lab` CLI).
3. Corregir los 4 fallos del profesor, con un test de regresión cada uno.
4. Tests JUnit, incluido "A y B devuelven exactamente lo mismo".
5. Clúster local (varios procesos en este PC) para probar ambos diseños: matriz, readiness, caos e integridad.
6. Benchmark piloto en local (etiquetado como *pilot*, no sustituye al laboratorio).
7. README (inglés), DECISIONS, informe con estructura completa y huecos que se rellenan con los resultados del laboratorio, script de gráficas.
8. `docs/GUIA_LABORATORIO.md` (español): paso a paso en clase, guion del vídeo y preparación de la defensa.
