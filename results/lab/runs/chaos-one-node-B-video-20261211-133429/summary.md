# Fault test chaos-one-node-B-video-20261211-133429

Design **B**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18035, fault=20037, victims_out_of_pool=22472, victims_ready_again=71328, pipeline_done=101331}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.05 | 8.38 | 19.34 | 94.84 |
| during | 2052 | 2047 | 0 | 5 | 39.92 | 261.15 | 2560.19 | 4965.37 |
| after | 1200 | 1200 | 0 | 0 | 40.03 | 5.3 | 8.09 | 35.6 |

Continuously available: **false**; failed requests 5; longest period with no successful answer 0 s; victims serve again after {pc4=51263} ms.

## Detection and takeover

{pc4={pool_leave_after_ms=1786, declared_dead_after_ms=2795, alive_again_after_ms=49161, pool_join_after_ms=51175, gateway_stops_routing_after_ms=1208}}

Tasks taken over: 4 (details in summary.json).

## Integrity

{no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=438, under_replicated=12, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true, index={acknowledged_updates=450, per_backend={pc1={present=450, wrong_word_count=0, missing=0}, pc2={present=450, wrong_word_count=0, missing=0}, pc3={present=450, wrong_word_count=0, missing=0}, pc4={present=450, wrong_word_count=0, missing=0}}, books_missing_somewhere=0, missing_ids=[]}}
