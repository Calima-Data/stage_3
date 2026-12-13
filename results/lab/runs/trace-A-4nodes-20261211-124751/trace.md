# Discovery and routing trace, run trace-A-4nodes-20261211-124751

Search traffic at 20 requests/s through the gateway during the whole trace. Times are in milliseconds from the step's action.

- **join**: {search_role_assigned_at=1796993274941, registry_ready_after_ms=848, first_request_served_after_ms=1163, worker=pc1, gateway_routes_after_ms=1048}
- **leave**: {gateway_stops_routing_after_ms=2239, last_request_served_ms_before_stop=-109, worker=pc4, registry_removed_after_ms=2231, stopped_at=1796993281115}
- **recover**: {planned_restart_after_ms=20000, registry_ready_after_ms=29005, first_request_served_after_ms=29144, worker=pc4, gateway_routes_after_ms=29016}

Requests: {requests=877, successful=877, errors=0, timeouts=0, window_s=43.827, qps=20.01, mean_ms=10.74, p50_ms=6.57, p95_ms=11.5, p99_ms=22.3, max_ms=926.81, served_by={pc1=249, pc2=273, pc3=272, pc4=83}}
