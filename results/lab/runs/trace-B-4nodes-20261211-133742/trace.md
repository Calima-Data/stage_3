# Discovery and routing trace, run trace-B-4nodes-20261211-133742

Search traffic at 20 requests/s through the gateway during the whole trace. Times are in milliseconds from the step's action.

- **join**: {gateway_routes_after_ms=1173, worker=pc1, first_request_served_after_ms=1294, registry_ready_after_ms=925, search_role_assigned_at=1796996265820}
- **leave**: {registry_removed_after_ms=2204, worker=pc4, last_request_served_ms_before_stop=-131, gateway_stops_routing_after_ms=2208, stopped_at=1796996272130}
- **recover**: {gateway_routes_after_ms=32180, worker=pc4, first_request_served_after_ms=32428, registry_ready_after_ms=31932, planned_restart_after_ms=20000}

Requests: {requests=949, successful=947, errors=0, timeouts=2, window_s=47.447, qps=19.96, mean_ms=77.27, p50_ms=5.51, p95_ms=12.13, p99_ms=2784.37, max_ms=4832.94, served_by={pc2=276, pc3=307, pc4=85, pc1=279}}
