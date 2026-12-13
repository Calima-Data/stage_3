# Fault test chaos-three-nodes-A-4nodes-20261211-131218

Design **A**, scenario **three-nodes** (3 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc2, pc3, pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18062, fault=20070, victims_out_of_pool=22543, victims_ready_again=90557, pipeline_done=120560}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.04 | 5.78 | 7.55 | 209.52 |
| during | 2820 | 2461 | 359 | 0 | 34.92 | 12.65 | 6.99 | 1520.91 |
| after | 1200 | 1200 | 0 | 0 | 40.03 | 4.66 | 6.37 | 21.1 |

Continuously available: **false**; failed requests 359; longest period with no successful answer 4 s; victims serve again after {pc2=64851, pc3=70550, pc4=64875} ms.

## Detection and takeover

{pc2={pool_leave_after_ms=1843, declared_dead_after_ms=2858, alive_again_after_ms=49246, pool_join_after_ms=64350, gateway_stops_routing_after_ms=1179}, pc3={pool_leave_after_ms=1843, declared_dead_after_ms=2858, alive_again_after_ms=49246, pool_join_after_ms=70391, gateway_stops_routing_after_ms=1183}, pc4={pool_leave_after_ms=1843, declared_dead_after_ms=2858, alive_again_after_ms=49246, pool_join_after_ms=64350, gateway_stops_routing_after_ms=1229}}

Tasks taken over: 12 (details in summary.json).

## Integrity

{index={acknowledged_updates=450, per_backend={pc1={present=450, missing=0, wrong_word_count=0}, pc2={present=450, missing=0, wrong_word_count=0}, pc3={present=450, missing=0, wrong_word_count=0}, pc4={present=450, missing=0, wrong_word_count=0}}, books_missing_somewhere=0, missing_ids=[]}, query_results_equal_reference=true, documents={acknowledged=450, with_all_2_copies=304, under_replicated=146, temporarily_inaccessible=0, lost=0, lost_ids=[]}, tasks_not_indexed={}, no_data_loss_observed=true}
