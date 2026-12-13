# Fault test chaos-one-node-A-4nodes-20261211-130340

Design **A**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18074, fault=20088, victims_out_of_pool=22573, victims_ready_again=84540, pipeline_done=114543}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.05 | 14.17 | 8.3 | 1109.62 |
| during | 2579 | 2579 | 0 | 0 | 40.02 | 8.2 | 7.41 | 1021.98 |
| after | 1200 | 1200 | 0 | 0 | 40.03 | 5.28 | 7.06 | 21.25 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {pc4=64891} ms.

## Detection and takeover

{pc4={pool_leave_after_ms=1892, declared_dead_after_ms=2906, alive_again_after_ms=49279, pool_join_after_ms=64434, gateway_stops_routing_after_ms=1204}}

Tasks taken over: 3 (details in summary.json).

## Integrity

{index={acknowledged_updates=450, per_backend={pc1={present=450, wrong_word_count=0, missing=0}, pc2={present=450, wrong_word_count=0, missing=0}, pc3={present=450, wrong_word_count=0, missing=0}, pc4={present=450, wrong_word_count=0, missing=0}}, books_missing_somewhere=0, missing_ids=[]}, no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=439, under_replicated=11, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true}
