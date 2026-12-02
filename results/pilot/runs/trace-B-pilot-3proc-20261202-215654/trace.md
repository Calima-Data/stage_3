# Discovery and routing trace, run trace-B-pilot-3proc-20261202-215654

Search traffic at 20 requests/s through the gateway during the whole trace. Times are in milliseconds from the step's action.

- **join**: {gateway_routes_after_ms=1241, worker=local-w1, first_request_served_after_ms=1254, registry_ready_after_ms=989, search_role_assigned_at=1796248618995}
- **leave**: {stopped_at=1796248625259, registry_removed_after_ms=1807, worker=local-w3, last_request_served_ms_before_stop=-172, gateway_stops_routing_after_ms=1810}
- **recover**: {gateway_routes_after_ms=20075, worker=local-w3, first_request_served_after_ms=20505, registry_ready_after_ms=19939, planned_restart_after_ms=15000}

Requests: {requests=718, successful=718, errors=0, timeouts=0, window_s=35.882, qps=20.01, mean_ms=9.21, p50_ms=3.13, p95_ms=5.97, p99_ms=203.19, max_ms=862.37, served_by={local-w2=321, local-w3=125, local-w1=272}}
