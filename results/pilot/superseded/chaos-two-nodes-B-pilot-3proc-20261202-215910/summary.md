# Fault test chaos-two-nodes-B-pilot-3proc-20261202-215910

Design **B**, scenario **two-nodes** (2 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w2, local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13061, fault=15103, victims_out_of_pool=16678, victims_ready_again=41009, pipeline_done=61013}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 451 | 451 | 0 | 0 | 30.05 | 13.33 | 89.59 | 241.95 |
| during | 778 | 773 | 5 | 0 | 29.91 | 17.98 | 23.83 | 879.68 |
| after | 601 | 601 | 0 | 0 | 30.06 | 20.67 | 86.01 | 643.37 |

Continuously available: **false**; failed requests 5; longest period with no successful answer 0 s; victims serve again after {local-w2=25910, local-w3=25946} ms.

## Detection and takeover

{local-w2={pool_leave_after_ms=1471, declared_dead_after_ms=2485, alive_again_after_ms=21640, pool_join_after_ms=25685, gateway_stops_routing_after_ms=832}, local-w3={pool_leave_after_ms=1471, declared_dead_after_ms=2485, alive_again_after_ms=21640, pool_join_after_ms=25685, gateway_stops_routing_after_ms=811}}

Tasks taken over: 8 (details in summary.json).

## Integrity

{no_data_loss_observed=false, index={acknowledged_updates=400, per_backend={local-w1={wrong_word_count=0, present=360, missing=40}, local-w2={wrong_word_count=0, present=360, missing=40}, local-w3={wrong_word_count=0, present=360, missing=40}}, books_missing_somewhere=40, missing_ids=[64, 68, 69, 71, 72, 137, 10, 75, 139, 12, 140, 17, 81, 84, 85, 22, 86, 24, 26, 92, 93, 30, 32, 98, 100, 38, 39, 106, 43, 46, 47, 50, 51, 53, 120, 57, 58, 59, 124, 126]}, query_results_equal_reference=false, documents={acknowledged=400, with_all_2_copies=174, under_replicated=226, temporarily_inaccessible=0, lost=0, lost_ids=[]}, tasks_not_indexed={}}
