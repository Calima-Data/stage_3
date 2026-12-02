# Fault test chaos-two-nodes-A-pilot-3proc-20261202-220724

Design **A**, scenario **two-nodes** (2 concurrent node loss(es), declared tolerance 1, **limit test**). Fault: controlled process stop of the worker (supervisor restart after DOWN_S). Victims: [local-w2, local-w3].

Timeline (ms from the start of the load): {load_start=0, books_submitted=13028, fault=15034, victims_out_of_pool=17106, victims_ready_again=68478, pipeline_done=88480}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 451 | 451 | 0 | 0 | 30.06 | 5.67 | 20.11 | 65.37 |
| during | 1603 | 1603 | 0 | 0 | 30.02 | 6.19 | 6.53 | 481.44 |
| after | 600 | 600 | 0 | 0 | 30.05 | 5.05 | 6.64 | 21.53 |

Continuously available: **true**; failed requests 0; longest period with no successful answer 0 s; victims serve again after {local-w2=53952, local-w3=52918} ms.

## Detection and takeover

{local-w2={pool_leave_after_ms=1966, declared_dead_after_ms=2973, alive_again_after_ms=22157, pool_join_after_ms=53395, gateway_stops_routing_after_ms=718}, local-w3={pool_leave_after_ms=1966, declared_dead_after_ms=2973, alive_again_after_ms=22154, pool_join_after_ms=52381, gateway_stops_routing_after_ms=721}}

Tasks taken over: 7 (details in summary.json).

## Integrity

{index={acknowledged_updates=400, per_backend={local-w1={missing=0, wrong_word_count=0, present=400}, local-w2={missing=0, wrong_word_count=0, present=400}, local-w3={missing=0, wrong_word_count=0, present=400}}, books_missing_somewhere=0, missing_ids=[]}, query_results_equal_reference=true, documents={acknowledged=400, with_all_2_copies=215, under_replicated=185, temporarily_inaccessible=0, lost=0, lost_ids=[]}, tasks_not_indexed={}, no_data_loss_observed=true}
