# Security, authorization, and secrets

Canonical source for caller trust, tenant/scope isolation, input safety, and secret hygiene.

## 1. Server-side authority only

- Every protected route, command, job, and handler authenticates the caller and authorizes the
  action on the server. Never trust client-supplied role, tenant, scope, owner, price, payment
  mode, or payment state.
- Resolve the tenant or scope server-side from a verified identity or host. Never default an
  empty scope to a hardcoded one.
- Public routes are limited to health, auth handshakes, and strictly validated read-only assets.
  A public route never mutates money, stock, identities, or access.

## 2. Isolation

- Every read and write filters by the resolved tenant/scope. Cross-tenant returns are forbidden.
- A caller may read another tenant's data only through an explicitly authorized admin path, and
  that path is tested.
- Privileged provisioning, role changes, and cross-tenant listings require a server-side admin
  check.

## 3. Input, crypto, and content

- Escape user input before building regexes or queries; validate identifiers and sizes.
- Use a cryptographically secure random source for tokens, OTPs, challenges, and IDs; never a
  time/seed-based generator.
- OTPs and one-time tokens are single-use, expiring, and rate-limited; auth errors must not reveal
  account existence.
- Sanitize any rendered HTML with an allowlist. Do not trust `innerHTML`/`dangerouslySetInnerHTML`
  input.
- Verify `postMessage` origins against an allowlist. Never accept tokens in URL query parameters.
- Uploads validate decoded size and magic bytes; generate server-side keys; reject executables,
  SVG, and HTML where images are expected.

## 4. Money and state transitions

- Payment/order callbacks are authenticated: a shared-secret signature or a server-side
  verification with the payment provider. A public unsigned callback is forbidden.
- Amounts, fees, currency, payment mode, and references are computed or generated server-side.
- State transitions are idempotent and gated on the current state; concurrent retries must not
  double-charge, double-refund, or double-decrement.
- Stock or inventory changes are atomic with the order state. If the platform cannot guarantee
  that, the gap is documented and tested.

## 5. Secrets and environment

- Never commit `.env`, database URIs, API keys, JWT secrets, tokens, or credentials. Keep an
  `.env.example` with placeholders only.
- Never bake secrets into images or client bundles.
- Production runs with production mode, debug bypasses disabled, least-privilege credentials, and
  high-entropy secrets. Rotate any credential that was ever committed.

## 6. Verification

Add or extend tests for auth gates, tenant scoping, validation, and money/state transitions
whenever a route or handler changes. Security fixes are release-critical.
