# Fault test chaos-one-node-A-pilot-3proc-20261202-214247

Design **A**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13030, fault=15063, victims_out_of_pool=17289, victims_ready_again=63674, pipeline_done=83675}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 452 | 452 | 0 | 0 | 30.07 | 7.24 | 24.99 | 193.83 |
| during | 1458 | 1458 | 0 | 0 | 30.03 | 5.28 | 9.12 | 492.54 |
| after | 600 | 600 | 0 | 0 | 30.05 | 4.15 | 5.73 | 25.48 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {local-w3=48956} ms.

## Detection and takeover

{local-w3={pool_leave_after_ms=2046, declared_dead_after_ms=3051, alive_again_after_ms=22255, pool_join_after_ms=48490, gateway_stops_routing_after_ms=740}}

Tasks taken over: 4 (details in summary.json).

## Integrity

{documents={acknowledged=400, with_all_2_copies=334, under_replicated=66, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true, index={acknowledged_updates=400, per_backend={local-w1={missing=0, present=400, wrong_word_count=0}, local-w2={missing=0, present=400, wrong_word_count=0}, local-w3={missing=0, present=400, wrong_word_count=0}}, books_missing_somewhere=0, missing_ids=[]}, no_data_loss_observed=true, tasks_not_indexed={}}
