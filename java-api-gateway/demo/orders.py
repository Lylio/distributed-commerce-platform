"""Small local upstream for trying the gateway without the Order Service."""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit


class OrdersHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        if urlsplit(self.path).path != "/orders":
            self.send_error(404)
            return

        body = json.dumps({"orders": [{"id": 1, "status": "CREATED"}]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 8081), OrdersHandler) as server:
        print("Demo Order Service listening on http://127.0.0.1:8081", flush=True)
        server.serve_forever()
