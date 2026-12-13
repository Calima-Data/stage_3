# Fault test chaos-one-node-A-4nodes-20261211-130630

Design **A**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18074, fault=20077, victims_out_of_pool=22732, victims_ready_again=83739, pipeline_done=113743}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.04 | 5.5 | 7.9 | 60.91 |
| during | 2547 | 2547 | 0 | 0 | 40.02 | 8.16 | 6.62 | 1004.3 |
| after | 1200 | 1200 | 0 | 0 | 40.03 | 5.11 | 6.82 | 23.16 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {pc4=63803} ms.

## Detection and takeover

{pc4={pool_leave_after_ms=1969, declared_dead_after_ms=2973, alive_again_after_ms=49374, pool_join_after_ms=63484, gateway_stops_routing_after_ms=1198}}

Tasks taken over: 2 (details in summary.json).

## Integrity

{no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=438, under_replicated=12, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true, index={acknowledged_updates=450, per_backend={pc1={wrong_word_count=0, missing=0, present=450}, pc2={wrong_word_count=0, missing=0, present=450}, pc3={wrong_word_count=0, missing=0, present=450}, pc4={wrong_word_count=0, missing=0, present=450}}, books_missing_somewhere=0, missing_ids=[]}}
