# Fault test chaos-two-nodes-A-4nodes-20261211-130923

Design **A**, scenario **two-nodes** (2 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc3, pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18065, fault=20066, victims_out_of_pool=22549, victims_ready_again=91734, pipeline_done=121738}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.04 | 5.85 | 9.3 | 44.18 |
| during | 2867 | 2867 | 0 | 0 | 40.02 | 34.57 | 8.23 | 2335.51 |
| after | 1200 | 1200 | 0 | 0 | 40.04 | 5.21 | 6.67 | 20.45 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {pc3=71777, pc4=64052} ms.

## Detection and takeover

{pc3={pool_leave_after_ms=1974, declared_dead_after_ms=2981, alive_again_after_ms=50383, pool_join_after_ms=71609, gateway_stops_routing_after_ms=1007}, pc4={pool_leave_after_ms=1974, declared_dead_after_ms=2981, alive_again_after_ms=49368, pool_join_after_ms=63527, gateway_stops_routing_after_ms=1203}}

Tasks taken over: 8 (details in summary.json).

## Integrity

{index={acknowledged_updates=450, per_backend={pc1={present=450, wrong_word_count=0, missing=0}, pc2={present=450, wrong_word_count=0, missing=0}, pc3={present=450, wrong_word_count=0, missing=0}, pc4={present=450, wrong_word_count=0, missing=0}}, books_missing_somewhere=0, missing_ids=[]}, no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=441, under_replicated=9, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true}
