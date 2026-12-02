# Fault test chaos-one-node-B-pilot-3proc-20261202-220937

Design **B**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13037, fault=15039, victims_out_of_pool=17062, victims_ready_again=40375, pipeline_done=60378}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 451 | 451 | 0 | 0 | 30.05 | 16.83 | 98.62 | 222.64 |
| during | 760 | 760 | 0 | 0 | 30.05 | 171.18 | 1276.44 | 3042.32 |
| after | 600 | 600 | 0 | 0 | 30.05 | 4.38 | 5.77 | 122.11 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {local-w3=25653} ms.

## Detection and takeover

{local-w3={pool_leave_after_ms=1983, declared_dead_after_ms=2991, alive_again_after_ms=21106, pool_join_after_ms=25151, gateway_stops_routing_after_ms=746}}

Tasks taken over: 4 (details in summary.json).

## Integrity

{index={acknowledged_updates=400, per_backend={local-w1={missing=0, wrong_word_count=0, present=400}, local-w2={missing=0, wrong_word_count=0, present=400}, local-w3={missing=0, wrong_word_count=0, present=400}}, books_missing_somewhere=0, missing_ids=[]}, query_results_equal_reference=true, documents={acknowledged=400, with_all_2_copies=358, under_replicated=42, temporarily_inaccessible=0, lost=0, lost_ids=[]}, tasks_not_indexed={}, no_data_loss_observed=true}
