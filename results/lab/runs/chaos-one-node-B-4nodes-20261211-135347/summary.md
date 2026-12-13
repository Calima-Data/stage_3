# Fault test chaos-one-node-B-4nodes-20261211-135347

Design **B**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18033, fault=20035, victims_out_of_pool=22150, victims_ready_again=71890, pipeline_done=101904}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 800 | 800 | 0 | 0 | 40.05 | 5.63 | 12.07 | 45.41 |
| during | 2075 | 1861 | 203 | 11 | 35.9 | 226.11 | 2699.95 | 4997.96 |
| after | 1201 | 1201 | 0 | 0 | 40.03 | 4.98 | 7.7 | 64.93 |

Continuously available: **false**; failed requests 214; longest period with no successful answer 4 s; victims serve again after {pc4=52138} ms.

## Detection and takeover

{pc4={pool_leave_after_ms=1417, declared_dead_after_ms=2427, alive_again_after_ms=48780, pool_join_after_ms=51807, gateway_stops_routing_after_ms=1203}}

Tasks taken over: 4 (details in summary.json).

## Integrity

{no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=438, under_replicated=12, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true, index={acknowledged_updates=450, per_backend={pc1={present=450, wrong_word_count=0, missing=0}, pc2={present=450, wrong_word_count=0, missing=0}, pc3={present=450, wrong_word_count=0, missing=0}, pc4={present=450, wrong_word_count=0, missing=0}}, books_missing_somewhere=0, missing_ids=[]}}
