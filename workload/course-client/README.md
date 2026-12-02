# Course load-testing client

`load-test.jar` and `Main.java` are the search-engine client distributed in the virtual campus
(version for JDK 9+), kept unchanged. It sends `GET <base>/documents/<w1>[+<w2>]` with one or two
common English words, adds a thread every minute up to 8, then halves its pause, and prints the
requests, mean latency and exceptions of each minute.

    java -jar workload/course-client/load-test.jar http://<INFRA>:8080

The gateway translates `/documents/w1+w2` into the search API (`/search?q=w1 w2&limit=10`).
