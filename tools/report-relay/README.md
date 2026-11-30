# Report relay

A Cloudflare Worker ([`worker.js`](worker.js)) that turns a report sent from the app's **Report a bug** screen, or its crash prompt, into a GitHub issue on this repository, with the last 30 minutes of the app's log in collapsible sections.

- The app keeps that log on the device only, redacted as it is written, and sends it only when the user presses **Send**.
- The worker holds the GitHub token, so the app never contains one.
- Limits: plain text only, labels from a fixed list, at most 5 reports per sender per hour, about 600 KB of log at most.

## Setting it up (once, in the browser)

1. **A GitHub token that can only create issues here.** github.com → Settings → Developer settings → Personal access tokens → **Fine-grained tokens** → Generate new token.
   - **Repository access:** Only select repositories → `commercial-break-break`.
   - **Permissions → Repository permissions → Issues:** Read and write. Leave everything else at No access.
   - Choose an expiry (e.g. 1 year) and copy the token.
2. **The worker.** dash.cloudflare.com → Workers & Pages → Create → **Create Worker**.
   - Name it e.g. `cb2-report-relay` → Deploy → **Edit code**.
   - Replace the code with [`worker.js`](worker.js) → Deploy.
3. **Its settings.** The worker → Settings → **Variables and secrets** → Add:
   - `GITHUB_TOKEN`, type **Secret**: the token from step 1.
   - `GITHUB_REPO`, type **Text**: `sirkuttin/commercial-break-break`.
4. **The address** (e.g. `https://cb2-report-relay.<your-subdomain>.workers.dev`) goes into the app's remote config as `reportRelay`.

To check it: `curl -X POST <address> -H "content-type: application/json" -d '{"app":"commercial-break-break","version":"0.0.0","kind":"bug","title":"Relay test","body":"Test, please close.","labels":["tv"],"log":"test line"}'` should answer `201` with the new issue's address. Close that issue.

## Changing it

Edit `worker.js` here, commit, and paste it into the worker again (Edit code → Deploy). When the token expires, make a new one (step 1) and replace the `GITHUB_TOKEN` secret.
