# Java API Gateway

A Spring Boot and Spring Cloud Gateway application that proxies `/api/orders` to an Order Service. It uses Java 21, Maven, and a token-bucket rate limiter written in Java.

## Run locally

You need JDK 21 and Maven. To try it with the included demo upstream, run this in one terminal with Python 3 installed.

```bash
python3 demo/orders.py
```

If your Distributed Commerce Platform Order Service is running on port 8081, use it as the upstream and skip the Python demo. Start the gateway in another terminal.

```bash
mvn spring-boot:run
```

The gateway listens on port 8080. It removes the `/api` prefix, so a request to `http://localhost:8080/api/orders` reaches `http://localhost:8081/orders`. Subpaths, query strings, HTTP methods and request bodies are forwarded by Spring Cloud Gateway.

```bash
curl -i http://localhost:8080/api/orders
curl -i http://localhost:8080/actuator/health
```

Send ten requests in quick succession to see the limit in action. Successful requests return the upstream response. Rejected requests return `429 Too Many Requests` with a JSON error and a `Retry-After` header in seconds. Wait a second and try again to see a token refill.

```bash
for i in {1..10}; do
  curl -sS -o /dev/null -w '%{http_code}\n' http://localhost:8080/api/orders
done
```

## Configuration

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `GATEWAY_BIND_ADDRESS` | `127.0.0.1` | Gateway bind address |
| `GATEWAY_PORT` | `8080` | Gateway HTTP port |
| `ORDERS_SERVICE_URI` | `http://localhost:8081` | Origin for the upstream service |
| `ORDERS_BURST_CAPACITY` | `5` | Maximum accumulated tokens per client |
| `ORDERS_REFILL_PER_SECOND` | `1` | Tokens replenished per second per client |

Add routes under `spring.cloud.gateway.server.webflux.routes` in `src/main/resources/application.yml`. Attach the `ClientRateLimit` filter to each route that needs a quota. Each filter instance keeps its own buckets and accepts positive integers for capacity and refill rate.

## Rate limiter behaviour

Each client starts with a full bucket. Every proxied request consumes one token, even if the upstream returns an error. Tokens replenish continuously up to the configured capacity. The limiter groups clients by the connection's peer IP, ignoring client-supplied forwarded headers. Clients behind the same NAT or reverse proxy share a quota when they appear under one IP.

Buckets live in memory. Restarts reset quotas and each gateway instance has its own allowance. Each filter cache retains up to 10,000 client buckets and expires idle entries after the longer of 60 seconds or the time needed to refill a bucket. Cache pressure can evict a bucket early, giving that client a fresh allowance on its next request.

## Build and test

```bash
mvn clean verify
java -jar target/java-api-gateway-1.0.0.jar
```
