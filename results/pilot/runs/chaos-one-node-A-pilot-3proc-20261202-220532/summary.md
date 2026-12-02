# Fault test chaos-one-node-A-pilot-3proc-20261202-220532

Design **A**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13039, fault=15066, victims_out_of_pool=17308, victims_ready_again=65562, pipeline_done=85566}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 451 | 451 | 0 | 0 | 30.07 | 9.43 | 30.83 | 180.19 |
| during | 1516 | 1516 | 0 | 0 | 30.03 | 7.28 | 14.67 | 560.01 |
| after | 600 | 600 | 0 | 0 | 30.05 | 4.84 | 6.75 | 32.63 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {local-w3=50617} ms.

## Detection and takeover

{local-w3={pool_leave_after_ms=2019, declared_dead_after_ms=3045, alive_again_after_ms=21219, pool_join_after_ms=50472, gateway_stops_routing_after_ms=748}}

Tasks taken over: 4 (details in summary.json).

## Integrity

{index={acknowledged_updates=400, per_backend={local-w1={present=400, missing=0, wrong_word_count=0}, local-w2={present=400, missing=0, wrong_word_count=0}, local-w3={present=400, missing=0, wrong_word_count=0}}, books_missing_somewhere=0, missing_ids=[]}, query_results_equal_reference=true, documents={acknowledged=400, with_all_2_copies=345, under_replicated=55, temporarily_inaccessible=0, lost=0, lost_ids=[]}, tasks_not_indexed={}, no_data_loss_observed=true}
