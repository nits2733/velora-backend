# Dependency vulnerability scan - baseline (Spring Boot 3.3.4)

Source: OSV.dev batch query for the 130 runtime artifacts from `mvn dependency:list` (current `pom.xml`, Boot 3.3.4,
scan date 2026-12-15). Paths come from `mvn dependency:tree -Dscope=runtime`.

**Counts.** 106 advisory records (GHSA ids), 106 distinct CVE ids, no id appears twice. Severity (OSV/GHSA rating):
11 CRITICAL, 41 HIGH, 39 MODERATE, 15 LOW. 24 distinct artifact versions affected. **These are advisory records, not
independently exploitable vulnerabilities**: many are variants in one component (37 are in Tomcat), many need a
feature this app does not use (JSP, CGI, WebSocket, HTTP/2, a specific connector), and several share one root cause
fixed by one upgrade. Per-advisory applicability has **not** been verified; the column below is component-level.

## By artifact

| Artifact (version) | Direct / transitive | Path | Records | Severity | Fixed in |
|---|---|---|---|---|---|
| tomcat-embed-core 10.1.30 | transitive | spring-boot-starter-web > starter-tomcat | 37 | 8C 16H 8M 5L | 10.1.54 (10.1 line) |
| spring-webmvc 6.1.13 | transitive | starter-web | 14 | 1C 3H 8M 2L | 6.2.19 / 7.0.8 (no 6.1.x fix) |
| jackson-databind 2.17.2 | transitive | jjwt-jackson (and Boot) | 12 | 5H 7M | 2.18.11 / 2.21.7 |
| logback-core 1.5.8 | transitive | starter-web > starter-logging > logback-classic | 6 | 2M 4L | 1.5.25 |
| spring-security-web 6.3.3 | transitive | starter-security | 4 | 2C 2M | 6.5.11 / 7.0.6 |
| jackson-core 2.17.2 | transitive | flyway-core > jackson-dataformat-toml (and Boot) | 4 | 3H 1M | 2.18.8 / 2.21.4 |
| spring-expression 6.1.13 | transitive | spring-webmvc | 3 | 1H 1M 1L | 6.2.19 / 7.0.8 |
| spring-data-commons 3.3.4 | transitive | starter-data-jpa > spring-data-jpa | 3 | 1H 2M | 3.5.12 / 4.0.6 |
| postgresql (JDBC) 42.7.4 | **direct** | - | 3 | 3H | 42.7.12 |
| spring-web 6.1.13 | transitive | starter-web | 2 (+1 shared with spring-context) | 2M | 6.1.21 / 6.2.8 |
| spring-core 6.1.13 | transitive | starter-web | 2 | 1H 1L | 6.2.11 |
| spring-security-core 6.3.3 | transitive | starter-security | 2 | 1M 1L | 6.5.10 / 7.0.5 |
| spring-boot 3.3.4 | transitive | starter-web > starter | 2 | 2H | 3.5.14 / 4.0.6 |
| spring-context 6.1.13 | transitive | spring-webmvc | 2 | 1M 1L | 6.1.20 / 6.2.7 |
| spring-security-crypto 6.3.3 | transitive | starter-security | 1 | 1H | 6.3.8 |
| spring-boot-starter-actuator 3.3.4 | **direct** | - | 1 | 1H | 3.5.12 / 4.0.4 |
| spring-boot-autoconfigure 3.3.4 | transitive | starter-web > starter | 1 | 1M | 3.5.15 / 4.0.7 |
| log4j-api 2.23.1 | transitive | starter-logging > log4j-to-slf4j (API only, no log4j-core) | 1 | 1M | 2.25.5 |
| httpcore5 5.2.5, httpcore5-h2 5.2.5 | transitive | cloudinary-http5 > httpclient5 | 2 | 2H | 5.4.3 |
| httpclient5 5.3.1 | transitive | cloudinary-http5 | 1 | 1M | 5.6.3 |
| commons-lang3 3.14.0 | transitive | cloudinary-http5 | 1 | 1M | 3.18.0 |
| micrometer-core 1.13.4 | transitive | starter-actuator > micrometer-jakarta9 | 1 | 1H | 1.15.12 |
| guava 33.1.0-jre | transitive | google-api-client (Google login) | 1 | 1H | 33.7.2 |

Versions in Spring-managed artifacts are set by the Boot parent; only `postgresql` and `starter-actuator` are declared
directly, and their versions are also BOM-managed. A 6.1.x Spring Framework fix does not exist for most records: the
supported lines are 6.2.x (Boot 3.5) and 7.x (Boot 4).

## Component-level applicability (not per advisory)
- **Tomcat**: the app is served by embedded Tomcat on the public internet - the component is reachable. Whether a
  given advisory is exploitable depends on the feature it needs (HTTP/2, WebSocket, JSP/CGI, partial PUT, ...). Not triaged one by one: **unverified**.
- **Spring MVC / Security / Web / Core / Data**: reachable request path. Record-level conditions not triaged.
- **Jackson**: parses request bodies (Spring MVC) - reachable.
- **Logback / log4j-api**: logging. log4j-core is absent, so log4j-core CVEs do not apply (log4j-api record is minor).
- **PostgreSQL JDBC**: reachable; some records need attacker control of connection URL/properties (not the case here) - unverified.
- **Cloudinary stack (httpclient5/httpcore5/commons-lang3)**: outbound calls to Cloudinary only; attacker-influenced input unlikely - unverified.
- **Guava**: only used by Google API client for ID-token verification - low reachability.
- **Micrometer / Actuator**: health endpoint exposed; record conditions not triaged.

## Full list (id | CVE | severity | artifact | fixed in | summary)
```
GHSA-23hv-mwm6-g8jf | CVE-2025-55668 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.42, 11.0.8, 9.0.106] | Apache Tomcat Session Fixation vulnerability
GHSA-25qh-j22f-pwp8 | CVE-2025-11226 | MODERATE | [ch.qos.logback:logback-core:1.5.8] | fixed: [1.3.16, 1.5.19] | QOS.CH logback-core is vulnerable to Arbitrary Code Execution through file processing
GHSA-25xr-qj8w-c4vf | CVE-2025-53506 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.43, 11.0.9, 9.0.107] | Apache Tomcat Coyote vulnerable to Denial of Service via excessive HTTP/2 streams
GHSA-27hp-xhwr-wr2m | CVE-2024-56337 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.34, 11.0.2, 9.0.98] | Apache Tomcat Time-of-check Time-of-use (TOCTOU) Race Condition vulnerability
GHSA-293q-567p-wmwq | CVE-2026-47838 | MODERATE | [org.springframework.security:spring-security-web:6.3.3] | fixed: [6.5.11] | Spring Security Vulnerable to Unauthorized User Impersonation when Using X.509 Client Certificates
GHSA-3chg-m5w7-qfv5 | CVE-2026-41845 | HIGH | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Cross-site Scripting via JavaScriptUtils
GHSA-3p2h-wqq4-wf4h | CVE-2025-31650 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.40, 11.0.6, 9.0.104] | Apache Tomcat Denial of Service via invalid HTTP priority header
GHSA-3pjw-73gf-8qr5 | CVE-2026-59888 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.8, 2.21.4, 3.1.4] | jackson-databind: @JsonIgnore on a Record property is bypassed with a PropertyNamingStrategy
GHSA-42wg-hm62-jcwg | CVE-2025-49124 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.42, 11.0.8, 9.0.106] | Apache Tomcat installer for Windows has an untrusted search path vulnerability
GHSA-4773-3jfm-qmx3 | CVE-2026-22737 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.17, 7.0.6] | Spring Framework Improper Path Limitation with Script View Templates
GHSA-4gc7-5j7h-4qph | CVE-2024-38820 | MODERATE | [org.springframework:spring-context:6.1.13, org.springframework:spring-web:6.1.13] | fixed: [6.1.14] | Spring Framework DataBinder Case Sensitive Match Exception
GHSA-4wp7-92pw-q264 | CVE-2025-22233 | LOW | [org.springframework:spring-context:6.1.13] | fixed: [6.1.20, 6.2.7] | Spring Framework DataBinder Case Sensitive Match Exception
GHSA-549f-4rpc-3rw9 | CVE-2026-59281 | MODERATE | [org.springframework:spring-web:6.1.13] | fixed: [7.0.9] | Spring Framework Cross-site Scripting via EscapedErrors
GHSA-563x-q5rq-57qp | CVE-2026-24880 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.52, 11.0.20, 9.0.116] | Apache Tomcat has an HTTP Request/Response Smuggling vulnerability
GHSA-5gvw-p9qm-jgwh | CVE-2026-59889 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.9, 2.21.5, 2.22.1, 3.1.5, 3.2.1] | jackson-databind: @JsonView bypassed for @JsonUnwrapped container properties on deserialization
GHSA-5j33-cvvr-w245 | CVE-2024-50379 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.34, 11.0.2, 9.0.98] | Apache Tomcat Time-of-check Time-of-use (TOCTOU) Race Condition vulnerability
GHSA-5jmj-h7xm-6q6v | CVE-2026-54515 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.9, 2.21.5, 2.22.1, 3.1.4] | jackson-databind has case-insensitive deserialization bypasses per-property @JsonIgnoreProperties
GHSA-5m4m-73w9-8433 | CVE-2026-41721 | MODERATE | [org.springframework.data:spring-data-commons:3.3.4] | fixed: [3.5.12, 4.0.6] | Spring Data Commons: Denial of Service via excessive memory allocation in projection binding
GHSA-5m62-pw8w-7w9f | CVE-2026-43515 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat - Security constraints not correctly applied
GHSA-5mp6-jrq3-r938 | CVE-2026-43513 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat: LockOutRealm treats user names as case-sensitive
GHSA-5v3h-fjv2-54fg | CVE-2026-55956 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.56, 11.0.23, 9.0.119] | Apache Tomcat has an Improper Authorization vulnerability
GHSA-5vpf-xvv7-c8vh | CVE-2026-41711 | MODERATE | [org.springframework.data:spring-data-commons:3.3.4] | fixed: [3.5.12, 4.0.6] | Spring Data Commons: StackOverflowException when parsing Sort parameters (DoS)
GHSA-659m-px2c-25wj | CVE-2026-41848 | LOW | [org.springframework:spring-core:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Denial of Service via AntPathMatcher
GHSA-6hcq-hmm3-jj3c | CVE-2026-22735 | LOW | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.17, 7.0.6] | Spring MVC and WebFlux has Server Sent Event stream corruption
GHSA-6p4f-wcwh-5vvm | CVE-2026-22745 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.18, 7.0.7] | Spring MVC and WebFlux applications are vulnerable to Denial of Service attacks when resolving static resources
GHSA-6r3c-xf4w-jxjm | CVE-2025-41234 | MODERATE | [org.springframework:spring-web:6.1.13] | fixed: [6.1.21, 6.2.8] | Spring Framework vulnerable to a reflected file download (RFD)
GHSA-6v67-2wr5-gvf4 | CVE-2024-12801 | LOW | [ch.qos.logback:logback-core:1.5.8] | fixed: [1.3.15, 1.5.13] | QOS.CH logback-core Server-Side Request Forgery vulnerability
GHSA-72hv-8253-57qq | CVE-2026-18401 | MODERATE | [com.fasterxml.jackson.core:jackson-core:2.17.2] | fixed: [2.18.6, 2.21.1, 3.1.0] | jackson-core: Number Length Constraint Bypass in Async Parser Leads to Potential DoS Condition
GHSA-72pg-x5f8-j25j | CVE-2026-41843 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Path Traversal via Versioned Static Resources in Spring MVC and WebFlux
GHSA-7895-gffq-w6jq | CVE-2026-55957 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.37, 11.0.5, 9.0.101] | Apache Tomcat has a Missing Critical Step in Authentication vulnerability
GHSA-7hhh-6rmp-j9qf | CVE-2026-89425 | HIGH | [com.fasterxml.jackson.core:jackson-core:2.17.2] | fixed: [2.18.11, 2.21.7, 2.22.3, 3.1.7, 3.2.3] | jackson-core: UTF8DataInputJsonParser._reportInvalidToken() missing maxErrorTokenLength limit -> unbounded StringBuilder growth (DoS)
GHSA-83qj-6fr2-vhqg | CVE-2025-24813 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.35, 11.0.3, 9.0.99] | Apache Tomcat: Potential RCE and/or information disclosure and/or information corruption with partial PUT
GHSA-957g-f97v-vppc | CVE-2026-41846 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Cross-site Scripting via JSP Form Tags
GHSA-98qh-xjc8-98pq | CVE-2026-42198 | HIGH | [org.postgresql:postgresql:42.7.4] | fixed: [42.7.11] | pgjdbc: Unbounded PBKDF2 iterations in SCRAM authentication allows CPU exhaustion DoS
GHSA-9f52-rjqv-25qv | CVE-2026-41852 | LOW | [org.springframework:spring-expression:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Arbitrary Method Invocation in SpEL Expressions
GHSA-9fw2-h3hf-293r | CVE-2026-41716 | HIGH | [org.springframework.data:spring-data-commons:3.3.4] | fixed: [3.5.12, 4.0.6] | Spring Data Commons: Heap exhaustion from unbounded property-lookup cache retaining crafted string keys
GHSA-9m3c-qcxr-9x87 | CVE-2026-25854 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.53, 11.0.20, 9.0.116] | Apache Tomcat has an Open Redirect vulnerability
GHSA-9m89-8frq-c98c | CVE-2026-43514 | LOW | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat - AJP secret compared in non-constant time
GHSA-9xv2-5v5q-p794 | CVE-2026-65905 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.58, 11.0.25, 9.0.121] | Apache Tomcat's DIGEST authenticator has an Authentication Bypass by Capture-replay vulnerability
GHSA-c4q5-6c82-3qpw | CVE-2024-38821 | CRITICAL | [org.springframework.security:spring-security-web:6.3.3] | fixed: [5.7.13, 5.8.15, 6.0.13, 6.1.11, 6.2.7, 6.3.4] | Spring Security vulnerable to Authorization Bypass of Static Resources in WebFlux Applications
GHSA-cjpg-rgq5-fr37 | CVE-2026-41853 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Multipart Request Smuggling in Spring MVC and WebFlux
GHSA-cxp5-3px4-pw24 | CVE-2026-91777 | HIGH | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.11, 2.21.7, 2.22.3, 3.1.7, 3.2.3] | jackson-databind quadratic forward-reference completion 
GHSA-ff77-26x5-69cr | CVE-2025-31651 | LOW | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.40, 11.0.6, 9.0.104] | Apache Tomcat Rewrite rule bypass
GHSA-fpj8-gq4v-p354 | CVE-2025-66614 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.50, 11.0.15, 9.0.113] | Apache Tomcat - Client certificate verification bypass
GHSA-fv25-8xcx-gqjc | CVE-2026-42498 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat - WebSocket authentication header exposure
GHSA-g3pr-3p32-fp23 | CVE-2026-40984 | HIGH | [io.micrometer:micrometer-core:1.13.4] | fixed: [1.15.12, 1.16.6] | Micrometer HTTP server instrumentations DoS
GHSA-g5vr-rgqm-vf78 | CVE-2024-38819 | HIGH | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.1.14] | Spring Framework Path Traversal vulnerability
GHSA-gcx9-497g-6cp6 | CVE-2026-65182 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.58, 11.0.25, 9.0.121] | Apache Tomcat has an Improper Access Control, Incorrect Authorization vulnerability
GHSA-ggg2-9786-hwc8 | CVE-2026-41001 | MODERATE | [org.springframework.boot:spring-boot-autoconfigure:3.3.4] | fixed: [3.5.15, 4.0.7] | Spring Boot: Predictable Temp Directory in Artemis Auto-configuration
GHSA-gqp3-2cvr-x8m3 | CVE-2025-48989 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.44, 11.0.10, 9.0.108] | Apache Tomcat Improper Resource Shutdown or Release vulnerability
GHSA-gx5v-xp9w-j4cg | CVE-2026-41284 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat: Unbounded read in WebDAV LOCK and  PROPFIND handling
GHSA-gx83-3vf8-gh7j | CVE-2026-83557 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.10, 2.21.6, 2.22.2, 3.1.6, 3.2.2] | jackson-databind: Comparable missing from DefaultBaseTypeLimitingValidator's unsafe base types (incomplete PolymorphicTypeValidator denylist)
GHSA-h2fw-rfh5-95r3 | CVE-2025-46701 | LOW | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.41, 11.0.7, 9.0.105] | Apache Tomcat - CGI security constraint bypass
GHSA-h3gc-qfqq-6h8f | CVE-2025-48988 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.42, 11.0.8, 9.0.106] | Apache Tomcat - DoS in multipart upload
GHSA-h3qp-gqrc-q736 | CVE-2026-41844 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Open Redirect in Spring MVC and WebFlux
GHSA-h3x4-894j-xpx5 | CVE-2026-68525 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.58, 11.0.25, 9.0.121] | Apache Tomcat's FORM authentication process has an Incorrect Authorization vulnerability
GHSA-h6fc-48rj-7qqh | CVE-2026-43512 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat - Digest authenticator will authenticate any unknown user
GHSA-h792-v28v-ppgr | CVE-2026-53404 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.56, 11.0.23, 9.0.119] | Apache Tomcat's rewrite valve has an Always-Incorrect Control Flow Implementation vulnerability
GHSA-hf6x-8p5f-cgmf | CVE-2026-54399 | HIGH | [org.apache.httpcomponents.core5:httpcore5:5.2.5] | fixed: [5.4.3, 5.5-beta2] | Apache HttpComponents Core HTTP/1 header parsing can cause memory-exhaustion denial of service
GHSA-hgj6-7826-r7m5 | CVE-2026-54514 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.8, 2.21.4, 3.1.4] | jackson-databind: InetSocketAddress deserialization triggers eager DNS resolution (SSRF)
GHSA-hgrr-935x-pq79 | CVE-2025-61795 | LOW | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.47, 11.0.12, 9.0.110] | Apache Tomcat Vulnerable to Improper Resource Shutdown or Release
GHSA-hjcp-jmpx-g3qm | CVE-2026-64607 | MODERATE | [org.apache.httpcomponents.client5:httpclient5:5.3.1] | fixed: [5.6.3] | Apache HttpComponents Client: Connection Leak on Content-Encoding Decode Error Leads to Pool Exhaustion DoS
GHSA-hq9p-pm7w-8p54 | CVE-2025-49146 | HIGH | [org.postgresql:postgresql:42.7.4] | fixed: [42.7.7] | pgjdbc Client Allows Fallback to Insecure Authentication Despite channelBinding=require Configuration
GHSA-j288-q9x7-2f5v | CVE-2025-48924 | MODERATE | [org.apache.commons:commons-lang3:3.14.0] | fixed: [3.18.0] | Apache Commons Lang is vulnerable to Uncontrolled Recursion when processing long inputs
GHSA-j3rv-43j4-c7qm | CVE-2026-54512 | HIGH | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.8, 2.21.4, 3.1.4] | jackson-databind has a PolymorphicTypeValidator bypass via generic type parameters that allows arbitrary class instantiation
GHSA-j92g-9f8w-j867 | CVE-2026-54291 | HIGH | [org.postgresql:postgresql:42.7.4] | fixed: [42.7.12] | PostgreSQL JDBC Driver: Silent channel-binding authentication downgrade via unsupported certificate algorithms
GHSA-jhq6-gfmj-v8fx | CVE-2026-10532 | LOW | [ch.qos.logback:logback-core:1.5.8] | fixed: [1.5.34] | Logback vulnerable to Object Injection through HardenedObjectInputStream modules
GHSA-jmp9-x22r-554x | CVE-2025-41249 | HIGH | [org.springframework:spring-core:6.1.13] | fixed: [6.2.11] | Spring Framework annotation detection mechanism may result in improper authorization
GHSA-mf92-479x-3373 | CVE-2026-22732 | CRITICAL | [org.springframework.security:spring-security-web:6.3.3] | fixed: [6.5.9, 7.0.4] | Spring Security HTTP Headers Are not Written Under Some Conditions
GHSA-mg83-c7gq-rv5c | CVE-2025-22228 | HIGH | [org.springframework.security:spring-security-crypto:6.3.3] | fixed: [5.7.16, 5.8.18, 6.0.16, 6.1.14, 6.2.10, 6.3.8, 6.4.4] | Spring Security Does Not Enforce Password Length
GHSA-mgp5-rv84-w37q | CVE-2026-24734 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.52, 11.0.18, 9.0.115] | Apache Tomcat has an Improper Input Validation vulnerability
GHSA-mgvc-8q2h-5pgc | CVE-2026-22733 | HIGH | [org.springframework.boot:spring-boot-starter-actuator:3.3.4] | fixed: [3.5.12, 4.0.4] | Spring Boot has an Authentication Bypass under Actuator CloudFoundry endpoints
GHSA-mq64-j8f9-9gcj | CVE-2026-41841 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Information Disclosure via Static Resource Cache in Spring MVC and WebFlux
GHSA-mqg3-r7h5-24x4 | CVE-2026-55276 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.56, 11.0.23, 9.0.119] | Apache Tomcat has an Always-Incorrect Control Flow Implementation vulnerability
GHSA-p47f-322f-whfh | CVE-2026-9828 | LOW | [ch.qos.logback:logback-core:1.5.8] | fixed: [1.5.33] | QOS.CH Sarl logback logback-core has a deserialization of untrusted data vulnerability
GHSA-p6pp-m3f8-5c89 | CVE-2026-89407 | HIGH | [com.fasterxml.jackson.core:jackson-core:2.17.2] | fixed: [2.18.11, 2.21.7, 2.22.3, 3.1.7, 3.2.2] |  jackson-core: ReDoS: quadratic backtracking in NumberInput.PATTERN_FLOAT via looksLikeValidNumber()
GHSA-pc63-qcmh-9cmg | CVE-2026-47884 | CRITICAL | [org.springframework:spring-webmvc:6.1.13] | fixed: [7.0.9] | Spring Framework Improper Path Limitation in XsltView
GHSA-pr98-23f8-jwxv | CVE-2024-12798 | MODERATE | [ch.qos.logback:logback-core:1.5.8] | fixed: [1.3.15, 1.5.13] | QOS.CH logback-core Expression Language Injection vulnerability
GHSA-q3v6-hm2v-pw99 | CVE-2024-38827 | MODERATE | [org.springframework.security:spring-security-core:6.3.3] | fixed: [5.7.14, 5.8.16, 6.0.14, 6.1.12, 6.2.8, 6.3.5] | Spring Framework has Authorization Bypass for Case Sensitive Comparisons
GHSA-q4xh-88c3-wmh7 | CVE-2026-68497 | HIGH | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.10, 2.21.6, 2.22.2, 3.1.6, 3.2.2] | jackson-databind: Duration XMLGregorianCalendar Unbounded Number Parse DoS
GHSA-qqpg-mvqg-649v | CVE-2026-1225 | LOW | [ch.qos.logback:logback-core:1.5.8] | fixed: [1.5.25] | Logback allows an attacker to instantiate classes already present on the class path
GHSA-qv9r-c865-cp47 | CVE-2026-49844 | MODERATE | [org.apache.logging.log4j:log4j-api:2.23.1] | fixed: [2.25.5, 2.26.1] | Apache Log4j API: Improper encoding of non-finite floating-point values during MapMessage JSON serialization
GHSA-qvf5-hvjx-wm27 | CVE-2024-52317 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.31, 11.0.0, 9.0.96] | Apache Tomcat Request and/or response mix-up
GHSA-r29c-68gh-xp6x | CVE-2026-41293 | CRITICAL | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.55, 11.0.22, 9.0.118] | Apache Tomcat - HTTP/2 request headers not validated
GHSA-r5w3-xv2f-j59q | CVE-2026-41850 | HIGH | [org.springframework:spring-expression:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Algorithmic Denial of Service via SpEL Expressions
GHSA-r7wm-3cxj-wff9 | CVE-2026-68494 | HIGH | [com.fasterxml.jackson.core:jackson-core:2.17.2] | fixed: [2.18.8, 2.21.4, 3.1.4] | jackson-core: Async parser maxNumberLength bypass via chunked digit accumulation (incomplete fix for GHSA-72hv-8253-57qq)
GHSA-r936-gwx5-v52f | CVE-2025-41242 | MODERATE | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.10] | Spring Framework MVC Applications Path Traversal Vulnerability
GHSA-rc42-6c7j-7h5r | CVE-2025-22235 | HIGH | [org.springframework.boot:spring-boot:3.3.4] | fixed: [3.3.11, 3.4.5] | Spring Boot EndpointRequest.to() creates wrong matcher if actuator endpoint is not exposed
GHSA-rmj7-2vxq-3g9f | CVE-2026-54513 | HIGH | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.8, 2.21.4, 3.1.4] | jackson-databind has an array subtype allowlist bypass in BasicPolymorphicTypeValidator (allowIfSubTypeIsArray)
GHSA-rv64-5gf8-9qq8 | CVE-2026-34483 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.54, 11.0.21, 9.0.116] | Apache Tomcat has an Improper Encoding or Escaping of Output vulnerability in the JsonAccessLogValve
GHSA-v3jc-474w-2wm6 | CVE-2026-54428 | HIGH | [org.apache.httpcomponents.core5:httpcore5-h2:5.2.5] | fixed: [5.4.3, 5.5-beta2] | Apache HttpComponents Core: HPackDecoder Unlimited Header List Size Before SETTINGS ACK
GHSA-vfww-5hm6-hx2j | CVE-2025-55754 | LOW | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.45, 11.0.11, 9.0.109] | Apache Tomcat Vulnerable to Improper Neutralization of Escape, Meta, or Control Sequences
GHSA-vvgp-rfg2-7rr6 | CVE-2026-77310 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.9, 2.21.5, 2.22.1, 3.1.5, 3.2.1] | jackson-databind: Incomplete fix for CVE-2026-54514: eager DNS resolution (SSRF) still present in InetAddress deserialization
GHSA-vxf7-qj7q-83fh | CVE-2026-22746 | LOW | [org.springframework.security:spring-security-core:6.3.3] | fixed: [6.5.10, 7.0.5] | Spring Security Vulnerable to User Attribute Enumeration when Using DaoAuthenticationProvider
GHSA-wc4r-xq3c-5cf3 | CVE-2025-49125 | MODERATE | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.42, 11.0.8, 9.0.106] | Apache Tomcat - Security constraint bypass for pre/post-resources
GHSA-wg35-8jpf-2xv3 | CVE-2026-22741 | LOW | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.18, 7.0.7] | Spring MVC and WebFlux applications are vulnerable to cache poisoning when resolving static resources.
GHSA-wjgm-6hv5-3cvf | CVE-2026-19032 | MODERATE | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.10, 2.21.6, 2.22.2, 3.1.6, 3.2.2] | jackson-databind: Path Deserialization Missing Scheme Allowlist for FileSystemProvider Resolution
GHSA-wmwf-9ccg-fff5 | CVE-2025-55752 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.45, 11.0.11, 9.0.109] | Apache Tomcat Vulnerable to Relative Path Traversal
GHSA-wr62-c79q-cv37 | CVE-2025-52520 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.43, 11.0.9, 9.0.107] | Apache Tomcat Catalina is vulnerable to DoS attack through bypassing of size limits
GHSA-wv8q-qhhj-9h54 | CVE-2026-91776 | HIGH | [com.fasterxml.jackson.core:jackson-databind:2.17.2] | fixed: [2.18.11, 2.21.7, 2.22.3, 3.1.7, 3.2.3] | jackson-databind retains every unknown raw type ID 
GHSA-wwpq-f5c3-7hvx | CVE-2026-40973 | HIGH | [org.springframework.boot:spring-boot:3.3.4] | fixed: [3.5.14, 4.0.6] | Spring Boot accepts predictable temp directory without ownership verification
GHSA-wxpp-56q6-5pcg | CVE-2026-41851 | MODERATE | [org.springframework:spring-expression:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Denial of Service via Unbounded Cache in SpEL
GHSA-x23c-287f-qqv5 | CVE-2026-41842 | HIGH | [org.springframework:spring-webmvc:6.1.13] | fixed: [6.2.19, 7.0.8] | Spring Framework Denial of Service via Versioned Resources in Spring MVC and WebFlux
GHSA-x2r2-rvhq-2mqv | CVE-2026-41706 | MODERATE | [org.springframework.security:spring-security-web:6.3.3] | fixed: [6.5.11, 7.0.6] | Spring Security: Open Redirect via Unvalidated Post-Login Redirect URL Stored in CookieRequestCache
GHSA-x4m4-345f-5h5g | CVE-2026-34487 | HIGH | [org.apache.tomcat.embed:tomcat-embed-core:10.1.30] | fixed: [10.1.54, 11.0.21, 9.0.117] | Apache Tomcat vulnerable to Insertion of Sensitive Information into Log File
GHSA-xxph-c9ww-hj94 | CVE-2026-102554 | HIGH | [com.google.guava:guava:33.1.0-jre] | fixed: [33.7.2-android] | Google Guava: CompactHashMap/CompactHashSet/MapMakerInternalMap deserialization triggers uncontrolled memory allocation
```
