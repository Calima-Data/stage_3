# Fault test chaos-one-node-B-4nodes-20261211-135133

Design **B**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18044, fault=20046, victims_out_of_pool=22108, victims_ready_again=72031, pipeline_done=102032}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.05 | 6.94 | 14.83 | 240.4 |
| during | 2080 | 2080 | 0 | 0 | 40.02 | 217.95 | 2090.51 | 4735.54 |
| after | 1200 | 1200 | 0 | 0 | 40.04 | 5.2 | 7.95 | 71.54 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {pc4=52187} ms.

## Detection and takeover

{pc4={pool_leave_after_ms=1543, declared_dead_after_ms=2548, alive_again_after_ms=48910, pool_join_after_ms=51934, gateway_stops_routing_after_ms=1205}}

Tasks taken over: 3 (details in summary.json).

## Integrity

{no_data_loss_observed=true, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=438, under_replicated=12, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true, index={acknowledged_updates=450, per_backend={pc1={present=450, wrong_word_count=0, missing=0}, pc2={present=450, wrong_word_count=0, missing=0}, pc3={present=450, wrong_word_count=0, missing=0}, pc4={present=450, wrong_word_count=0, missing=0}}, books_missing_somewhere=0, missing_ids=[]}}
