# Fault test chaos-two-nodes-B-pilot-3proc-20261202-221106

Design **B**, scenario **two-nodes** (2 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w2, local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13041, fault=15046, victims_out_of_pool=16968, victims_ready_again=40276, pipeline_done=60278}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 450 | 450 | 0 | 0 | 30.05 | 11.11 | 68.65 | 157.25 |
| during | 757 | 756 | 1 | 0 | 30.02 | 24.4 | 36.42 | 968.31 |
| after | 601 | 601 | 0 | 0 | 30.11 | 58.69 | 345.39 | 1520.06 |

Continuously available: **false**; failed requests 1; longest period with no successful answer 0 s; victims serve again after {local-w2=25568, local-w3=25586} ms.

## Detection and takeover

{local-w2={pool_leave_after_ms=1843, declared_dead_after_ms=2854, alive_again_after_ms=22015, pool_join_after_ms=25043, gateway_stops_routing_after_ms=836}, local-w3={pool_leave_after_ms=1843, declared_dead_after_ms=2854, alive_again_after_ms=22015, pool_join_after_ms=25043, gateway_stops_routing_after_ms=819}}

Tasks taken over: 8 (details in summary.json).

## Integrity

{no_data_loss_observed=false, tasks_not_indexed={}, documents={acknowledged=400, with_all_2_copies=184, under_replicated=216, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=false, index={acknowledged_updates=400, per_backend={local-w1={present=341, wrong_word_count=0, missing=59}, local-w2={present=341, wrong_word_count=0, missing=59}, local-w3={present=341, wrong_word_count=0, missing=59}}, books_missing_somewhere=59, missing_ids=[1, 129, 2, 131, 132, 133, 6, 7, 9, 137, 12, 140, 14, 17, 18, 19, 20, 22, 24, 26, 27, 37, 39, 43, 45, 46, 49, 50, 53, 57, 58, 59, 61, 64, 65, 68, 70, 73, 77, 78, 79, 81, 85, 90, 92, 94, 100, 101, 106, 108, 111, 118, 119, 120, 121, 124, 125, 126, 127]}}
