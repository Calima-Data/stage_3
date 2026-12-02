# Fault test chaos-one-node-B-pilot-3proc-20261202-215731

Design **B**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13030, fault=15030, victims_out_of_pool=17919, victims_ready_again=41195, pipeline_done=61199}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 450 | 450 | 0 | 0 | 30.07 | 3.47 | 4.97 | 16.59 |
| during | 786 | 153 | 633 | 0 | 5.85 | 239.14 | 1191.45 | 1645.09 |
| after | 600 | 600 | 0 | 0 | 30.05 | 3.45 | 5.67 | 67.23 |

Continuously available: **false**; failed requests 633; longest period with no successful answer 20 s; victims serve again after {local-w3=26258} ms.

## Detection and takeover

{local-w3={pool_leave_after_ms=2747, declared_dead_after_ms=3752, alive_again_after_ms=21939, pool_join_after_ms=25971, gateway_stops_routing_after_ms=1445}}

Tasks taken over: 10 (details in summary.json).

## Integrity

{tasks_not_indexed={}, documents={acknowledged=400, with_all_2_copies=176, under_replicated=224, temporarily_inaccessible=0, lost=0, lost_ids=[]}, query_results_equal_reference=true, index={acknowledged_updates=400, per_backend={local-w1={missing=0, present=400, wrong_word_count=0}, local-w2={missing=0, present=400, wrong_word_count=0}, local-w3={missing=0, present=400, wrong_word_count=0}}, books_missing_somewhere=0, missing_ids=[]}, no_data_loss_observed=true}
