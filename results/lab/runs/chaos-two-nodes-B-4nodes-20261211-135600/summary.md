# Fault test chaos-two-nodes-B-4nodes-20261211-135600

Design **B**, scenario **two-nodes** (2 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [pc3, pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18040, fault=20041, victims_out_of_pool=22311, victims_ready_again=72307, pipeline_done=102316}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 801 | 801 | 0 | 0 | 40.05 | 6.55 | 14.21 | 238.57 |
| during | 2090 | 1854 | 214 | 22 | 35.5 | 212.3 | 2693.26 | 4987.59 |
| after | 1201 | 1201 | 0 | 0 | 40.05 | 6.21 | 9.29 | 84.05 |

Continuously available: **false**; failed requests 236; longest period with no successful answer 4 s; victims serve again after {pc3=52554, pc4=52478} ms.

## Detection and takeover

{pc3={pool_leave_after_ms=1675, declared_dead_after_ms=2686, alive_again_after_ms=49017, pool_join_after_ms=52053, gateway_stops_routing_after_ms=1178}, pc4={pool_leave_after_ms=1675, declared_dead_after_ms=2686, alive_again_after_ms=49017, pool_join_after_ms=52053, gateway_stops_routing_after_ms=1208}}

Tasks taken over: 8 (details in summary.json).

## Integrity

{documents={acknowledged=450, with_all_2_copies=441, under_replicated=9, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=false, index={acknowledged_updates=450, per_backend={pc1={missing=75, present=375, wrong_word_count=0}, pc2={missing=75, present=375, wrong_word_count=0}, pc3={missing=75, present=375, wrong_word_count=0}, pc4={missing=75, present=375, wrong_word_count=0}}, books_missing_somewhere=75, missing_ids=[256, 1, 257, 259, 260, 6, 135, 9, 268, 272, 145, 18, 274, 19, 147, 275, 20, 280, 285, 30, 286, 159, 32, 161, 290, 163, 291, 164, 37, 171, 172, 51, 179, 181, 56, 186, 187, 61, 189, 190, 191, 65, 196, 69, 198, 71, 72, 73, 74, 77, 78, 206, 208, 211, 84, 86, 215, 219, 93, 94, 223, 97, 225, 226, 101, 231, 240, 242, 244, 117, 245, 246, 119, 121, 251]}, no_data_loss_observed=false, tasks_not_indexed={}}
