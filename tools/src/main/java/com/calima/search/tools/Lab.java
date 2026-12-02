package com.calima.search.tools;

import com.calima.search.common.Config;
import java.util.Arrays;

/**
 * The lab tool: every experiment of Stage 3 is one command, run from the infrastructure machine.
 *
 * <pre>
 *   java -jar tools/target/tools.jar &lt;command&gt; [KEY=value ...]
 * </pre>
 * Run without arguments for the list of commands.
 */
public final class Lab {

    private static final String USAGE = """
            Usage: java -jar tools/target/tools.jar <command> [KEY=value ...]

            Setup
              fetch-corpus   Download the real books of workload/corpus_ids.txt into CORPUS_DIR (once)
              mock           Run the local Gutenberg stand-in (PORT=7900, CORPUS_DIR, MAX_BOOK_ID)
              expected       Compute the reference answers for the query set over books 1..BOOKS

            Cluster
              status         Workers, hosts, roles, readiness and the gateway's routing pool
              roles          Change a worker's roles: WORKER=<id> ROLES=ingest,index,search
              reset          Clear tasks, index log, datalakes and indexes (between independent runs)
              submit         Submit books: BOOKS=400 (ids 1..400) or FROM=1 TO=400

            Experiments (each writes results/runs/<run_id>/)
              matrix         Node-by-task matrix: every worker ingests, indexes and serves a search
              trace          Discovery trace: an instance joins, one leaves, a recovered one serves again
              bench          Benchmark: ingestion, indexing, search, mixed load, freshness, resources
              chaos          Fault test under load: SCENARIO=one-node|two-nodes|three-nodes FAULT=halt|manual
              integrity      Reconcile acknowledged documents and updates with what the nodes hold
              recover-index  Index again the books an integrity check found missing (design B after a limit test)

            Common settings (defaults in brackets)
              COORDINATOR_URL [http://localhost:7000]  GATEWAY_URL [http://localhost:8080]
              GATEWAY_ADMIN_URL [http://localhost:8081]  RESULTS_DIR [results/runs]  LABEL [a name for this configuration]
              ADMIN_TOKEN [calima-lab]  CORPUS_DIR [workload/corpus]  QUERIES [workload/queries.txt]
            See README.md and docs/GUIA_LABORATORIO.md for the full procedure.
            """;

    private Lab() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println(USAGE);
            return;
        }
        Config config = Config.load(Arrays.copyOfRange(args, 1, args.length));
        switch (args[0]) {
            case "mock" -> MockGutenberg.start(config);
            case "fetch-corpus" -> FetchCorpus.run(config);
            case "expected" -> Reference.command(config);
            case "status" -> new Cluster(config).printStatus();
            case "roles" -> new Cluster(config).changeRoles(config.get("WORKER", null), config.getList("ROLES", ""));
            case "reset" -> new Cluster(config).resetAll(true);
            case "submit" -> new Cluster(config).submitCommand(config);
            case "matrix" -> Matrix.run(config);
            case "trace" -> Trace.run(config);
            case "bench" -> Bench.run(config);
            case "chaos" -> Chaos.run(config);
            case "integrity" -> Integrity.command(config);
            case "recover-index" -> Integrity.recover(config);
            default -> {
                System.out.println("Unknown command: " + args[0] + "\n");
                System.out.println(USAGE);
                System.exit(2);
            }
        }
    }
}
