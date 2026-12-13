# Course load-testing client

`Main.java` is the search-engine client distributed in the virtual campus (version for JDK 9+),
unchanged. It sends `GET <base>/documents/<w1>[+<w2>]` with one or two common English words, adds a
thread every minute up to 8, then halves its pause, and prints the requests, mean latency and
exceptions of each minute.

    java -jar workload/course-client/load-test.jar http://<INFRA>:8080

The gateway translates `/documents/w1+w2` into the search API (`/search?q=w1 w2&limit=10`).

## Why `load-test.jar` was recompiled

The jar shipped in both campus zips (`out/artifacts/search_engine_client_jar/load-test.jar`, dated
2023-01-16) was built from an older `Main.java` that reads its word list with `sun.misc.IOUtils`.
That class does not exist in JDK 9 and later, so on the lab's JDK 17 the jar stops at start-up with
`NoClassDefFoundError: sun/misc/IOUtils` (this happened in the lab session of 2026-12-11; see
`results/lab/runs/` and the report). The JDK 9+ source in the same zip already uses
`InputStream.readAllBytes()`, so the jar here is that unchanged source compiled again against the
jsoup classes of the original jar:

    javac --release 9 -cp load-test.jar -d classes Main.java
    jar uf load-test.jar -C classes org/example

Checked against a one-worker cluster: 565 requests in the first minute, 0 exceptions.
