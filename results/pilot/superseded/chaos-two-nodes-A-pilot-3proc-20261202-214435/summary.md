# Fault test chaos-two-nodes-A-pilot-3proc-20261202-214435

Design **A**, scenario **two-nodes** (2 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w2, local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13031, fault=15032, victims_out_of_pool=17138, victims_ready_again=67495, pipeline_done=87497}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 450 | 450 | 0 | 0 | 30.02 | 5.24 | 15.95 | 89.36 |
| during | 1575 | 1570 | 5 | 0 | 29.95 | 4.81 | 5.5 | 509.66 |
| after | 600 | 600 | 0 | 0 | 30.05 | 4.61 | 6.32 | 30.25 |

Continuously available: **false**; failed requests 5; longest period with no successful answer 0 s; victims serve again after {local-w2=52490, local-w3=52524} ms.

## Detection and takeover

{local-w2={pool_leave_after_ms=1908, declared_dead_after_ms=2919, alive_again_after_ms=22103, pool_join_after_ms=52348, gateway_stops_routing_after_ms=741}, local-w3={pool_leave_after_ms=1908, declared_dead_after_ms=2919, alive_again_after_ms=22103, pool_join_after_ms=52348, gateway_stops_routing_after_ms=736}}

Tasks taken over: 8 (details in summary.json).

## Integrity

{index={acknowledged_updates=400, per_backend={local-w1={present=400, wrong_word_count=0, missing=0}, local-w2={present=400, wrong_word_count=0, missing=0}, local-w3={present=400, wrong_word_count=0, missing=0}}, books_missing_somewhere=0, missing_ids=[]}, no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=400, with_all_2_copies=212, under_replicated=188, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true}
