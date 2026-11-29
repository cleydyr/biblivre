# Running Biblivre behind a reverse proxy

Biblivre uses the client's IP address for security decisions and records:

- **Error pages** print the full stack trace only to requests from the machine Biblivre runs on (`WEB-INF/jsp/error_fatal.jsp`).
- **Login audit** records the address each successful login came from.
- **Rate limits** are counted per client address.

Behind a reverse proxy (nginx, Apache, a load balancer, a hosting platform's ingress) the TCP connection comes from the proxy. The proxy passes the real client along in the `X-Forwarded-For` header, and `X-Forwarded-Proto` says whether the client used HTTPS.

Any client can send those headers too. So Biblivre believes them only from the proxies you list as trusted, and it reads `X-Forwarded-For` **from the right**. Entries added by trusted proxies are skipped, and the first address that is not a trusted proxy is the client. Anything a client wrote into the header itself sits further left and is ignored.

Biblivre registers Tomcat's [`RemoteIpFilter`](https://tomcat.apache.org/tomcat-11.0-doc/config/filter.html#Remote_IP_Filter) to do this. It works the same in an external Tomcat (the WAR) and with `java -jar`. Spring Boot's `server.forward-headers-strategy` setting has no effect on the WAR deployment.

## What every proxy in front of Biblivre must do

1. **Append** the address it received the request from to `X-Forwarded-For`. Never pass a client's header through unchanged, and never set it to a value the client controls.
2. Set `X-Forwarded-Proto` to `http` or `https`, and optionally `X-Forwarded-Port`. Without `X-Forwarded-Port`, an HTTPS request is reported on port 443 and an HTTP request on port 80.

For nginx, add these lines to every `location` that proxies to Biblivre:

```nginx
proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
proxy_set_header X-Forwarded-Proto $scheme;
```

The bundled [`nginx/conf.d/biblivre.conf`](../nginx/conf.d/biblivre.conf) already does this. **Hosted and multi-tenant nginx configurations kept outside this repository must be updated the same way.** Without these lines, a proxy that Biblivre trusts passes the client's own `X-Forwarded-For` straight through, and the client can again choose its address.

When several proxies are chained (for example a cloud load balancer in front of nginx), each must append, and Biblivre must trust all of them.

## Telling Biblivre which proxies to trust

Set `biblivre.proxy.trusted` to the addresses or CIDR blocks of the proxies that connect to Biblivre. Separate entries with commas. Use the environment variable `BIBLIVRE_PROXY_TRUSTED`, a system property, or `application.yml`:

```bash
BIBLIVRE_PROXY_TRUSTED=127.0.0.0/8,::1/128,10.0.4.17
```

| Setup | Value |
| --- | --- |
| No proxy, or nginx on the same host as Tomcat (default) | `127.0.0.0/8,::1/128` |
| nginx on another host or container | add that proxy's address, e.g. `127.0.0.0/8,::1/128,10.0.4.17` |
| Load balancer with a known private range | add the balancer's subnet, e.g. `...,10.20.0.0/24` |
| Ignore forwarding headers entirely | empty value (`BIBLIVRE_PROXY_TRUSTED=`) |

A bare address counts as a single host. Host names are not accepted. An invalid entry stops the application at startup, with an error naming `biblivre.proxy.trusted`.

**Do not trust a range that ordinary users connect from**, such as the library's whole LAN (`192.168.0.0/16`). If every entry in `X-Forwarded-For` is trusted, Tomcat takes the leftmost one, so a computer inside a trusted range could claim to be `127.0.0.1` and see stack traces. This is why the default trusts loopback only, unlike Tomcat's own default, which trusts every private range.

### Docker Compose

The bundled [`docker-compose.yml`](../docker-compose.yml) gives the `web` (nginx) container the fixed address `172.30.57.10` on the subnet `172.30.57.0/24`, and trusts only that address. Requests that reach the app's published port directly arrive from the network gateway, which is not trusted. If the subnet clashes with another network on the host, change the subnet, the `ipv4_address` and `BIBLIVRE_PROXY_TRUSTED` together.

## Checking it

From a machine other than the server, send a request with a forged header through the proxy, and send one straight to Tomcat if its port is reachable. Use a URL that fails:

```bash
curl -H 'X-Forwarded-For: 127.0.0.1' http://biblivre.example.org/some-failing-url
```

The error page must show the "details cannot be viewed from a remote computer" message, not a stack trace.
