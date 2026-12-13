# Fault test chaos-three-nodes-B-4nodes-20261211-135849

Design **B**, scenario **three-nodes** (3 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc2, pc3, pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18037, fault=20047, victims_out_of_pool=22353, victims_ready_again=72097, pipeline_done=102110}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.04 | 7.69 | 20.97 | 280.56 |
| during | 2082 | 1626 | 331 | 125 | 31.26 | 3.23 | 4.43 | 69.75 |
| after | 1201 | 1201 | 0 | 0 | 40.02 | 6.35 | 9.95 | 84.78 |

Continuously available: **false**; failed requests 456; longest period with no successful answer 10 s; victims serve again after {pc2=52526, pc3=52551, pc4=52478} ms.

## Detection and takeover

{pc2={pool_leave_after_ms=1606, declared_dead_after_ms=2612, alive_again_after_ms=49011, pool_join_after_ms=52035, gateway_stops_routing_after_ms=1182}, pc3={pool_leave_after_ms=1606, declared_dead_after_ms=2612, alive_again_after_ms=49011, pool_join_after_ms=52035, gateway_stops_routing_after_ms=1219}, pc4={pool_leave_after_ms=1606, declared_dead_after_ms=2612, alive_again_after_ms=49011, pool_join_after_ms=52035, gateway_stops_routing_after_ms=1218}}

Tasks taken over: 11 (details in summary.json).

## Integrity

{no_data_loss_observed=false, tasks_not_indexed={}, documents={acknowledged=450, with_all_2_copies=307, under_replicated=143, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=false, index={acknowledged_updates=450, per_backend={pc1={wrong_word_count=0, missing=142, present=308}, pc2={wrong_word_count=0, missing=142, present=308}, pc3={wrong_word_count=0, missing=142, present=308}, pc4={wrong_word_count=0, missing=142, present=308}}, books_missing_somewhere=142, missing_ids=[256, 1, 257, 2, 259, 260, 6, 263, 264, 9, 10, 267, 268, 14, 271, 272, 273, 18, 274, 19, 275, 20, 23, 279, 280, 27, 30, 32, 34, 36, 37, 38, 45, 47, 49, 51, 55, 56, 61, 63, 65, 67, 69, 70, 71, 72, 73, 74, 75, 77, 78, 79, 84, 86, 88, 93, 94, 96, 97, 98, 101, 108, 111, 112, 117, 118, 119, 121, 122, 123, 125, 127, 128, 129, 130, 131, 132, 135, 139, 141, 144, 145, 147, 150, 154, 157, 159, 161, 162, 163, 164, 165, 171, 172, 177, 178, 179, 181, 183, 184]}}
