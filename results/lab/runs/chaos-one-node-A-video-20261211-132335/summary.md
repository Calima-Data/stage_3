# Fault test chaos-one-node-A-video-20261211-132335

Design **A**, scenario **one-node** (1 concurrent node loss(es), declared tolerance 1). Fault: manual network disconnection. Victims: [pc4].

Timeline (ms from the start of the load): {load_start=0, books_submitted=18031, fault=87999, reconnected=175881, victims_out_of_pool=175888, victims_ready_again=176495, pipeline_done=206498}

## Availability

| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |
|---|---|---|---|---|---|---|---|---|
| before | 3520 | 3518 | 0 | 2 | 39.99 | 13.64 | 5.56 | 2429.24 |
| during | 3540 | 3540 | 0 | 0 | 40.01 | 3.68 | 4.92 | 24.9 |
| after | 1200 | 1200 | 0 | 0 | 40.03 | 3.59 | 4.8 | 22.19 |

Continuously available: **false**; failed requests 2; longest period with no successful answer 0 s; victims serve again after {pc4=88892} ms.

## Detection and takeover

{pc4={pool_leave_after_ms=null, declared_dead_after_ms=null, alive_again_after_ms=88318, pool_join_after_ms=88318, gateway_stops_routing_after_ms=195}}

Tasks taken over: 0 (details in summary.json).

## Integrity

{index={acknowledged_updates=450, per_backend={pc1={missing=0, wrong_word_count=0, present=450}, pc2={missing=0, wrong_word_count=0, present=450}, pc3={missing=0, wrong_word_count=0, present=450}, pc4={missing=0, wrong_word_count=0, present=450}}, books_missing_somewhere=0, missing_ids=[]}, query_results_equal_reference=true, documents={acknowledged=450, with_all_2_copies=450, under_replicated=0, temporarily_inaccessible=0, lost=0, lost_ids=[]}, tasks_not_indexed={}, no_data_loss_observed=true}
