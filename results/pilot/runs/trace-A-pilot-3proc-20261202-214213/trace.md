# Discovery and routing trace, run trace-A-pilot-3proc-20261202-214213

Search traffic at 20 requests/s through the gateway during the whole trace. Times are in milliseconds from the step's action.

- **join**: {first_request_served_after_ms=1246, worker=local-w1, gateway_routes_after_ms=1187, search_role_assigned_at=1796247737025, registry_ready_after_ms=997}
- **leave**: {last_request_served_ms_before_stop=-123, worker=local-w3, registry_removed_after_ms=1808, stopped_at=1796247743285, gateway_stops_routing_after_ms=1811}
- **recover**: {first_request_served_after_ms=17585, worker=local-w3, gateway_routes_after_ms=17462, planned_restart_after_ms=15000, registry_ready_after_ms=17023}

Requests: {requests=651, successful=651, errors=0, timeouts=0, window_s=32.523, qps=20.02, mean_ms=5.53, p50_ms=4.14, p95_ms=6.35, p99_ms=8.74, max_ms=428.65, served_by={local-w3=118, local-w2=289, local-w1=244}}
