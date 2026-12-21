# Telegram human-in-the-loop tool

`tg_notify.py` is the mandatory channel between an ICM agent and its human. It sends status
messages, blockers, and questions, then waits for the human's reply and prints it to stdout.

It uses only the Python standard library (`urllib.request`, `json`), so it runs anywhere with
Python 3.8+ and needs no `pip install`.

## Setup

1. Create a bot with `@BotFather` and copy its token.
2. Send the bot one message, then read the chat id from `getUpdates` (or use `@userinfobot`).
3. Copy `icm/tools/tg_config.example.json` to `icm/tools/tg_config.json` and fill both values:

```json
{
  "bot_token": "123456789:REPLACE_WITH_YOUR_BOT_TOKEN",
  "chat_id": "000000000"
}
```

`icm/tools/tg_config.json` is git-ignored. Environment variables override the file:

```bash
export TG_BOT_TOKEN="123456789:..."
export TG_CHAT_ID="000000000"
```

Config lookup order: `--config PATH` → `icm/tools/tg_config.json` beside the script → environment
variables for each value. A missing value is an error (`exit 1`); it is never guessed.

## Modes

### `--mode inform`

Sends a formatted status message and exits immediately. Use it when a stage starts, a deliverable
completes, or the whole task finishes.

```bash
python3 icm/tools/tg_notify.py --mode inform \
  --project "Acme API" --stage "stage-02-plan" \
  --status started --message "Drafting the file-by-file plan."

python3 icm/tools/tg_notify.py --mode inform \
  --project "Acme API" --stage "stage-02-plan" \
  --status completed --message "output/master-plan.md approved; 3 slices planned."

python3 icm/tools/tg_notify.py --mode inform \
  --project "Acme API" --status completed \
  --title "✅ Release v1.4.0 shipped" \
  --message "Image pushed, health check passed, rollback tag kept."
```

`--status` presets: `info` → `ℹ️ Update`, `started` → `🚀 Stage Started`, `completed` →
`✅ Task Completed`. `--title` overrides the preset.

### `--mode blocker`

Sends a high-priority `🚨 BLOCKER` alert, then blocks and polls until the configured chat replies.
Use it when work cannot continue: missing credential, failed check, unavailable dependency, or an
irreversible decision.

```bash
python3 icm/tools/tg_notify.py --mode blocker \
  --project "Acme API" --stage "stage-03-implement" \
  --message "The staging database rejects the migration." \
  --tried "Read .env, ran migrate twice, checked credentials." \
  --needed "A valid STAGING_DATABASE_URL, or approval to skip staging." \
  --timeout 1800
```

The human's text reply is printed to stdout as one line. The process then exits `0`.

### `--mode ask`

Sends a question with optional quick-reply inline buttons, then blocks for either a button tap or
a free-text reply.

```bash
python3 icm/tools/tg_notify.py --mode ask \
  --project "Acme API" --stage "stage-02-plan" \
  --message "Should the cache use Redis or stay in-process for v1?" \
  --options "Redis,In-process,Skip" \
  --timeout 900
```

- Buttons are laid out two per row; each tap is acknowledged to clear the spinner.
- The original message is edited to show `✅ Selected: <option>` and the keyboard is removed.
- A free-text reply is accepted too; the text is printed to stdout.
- With no `--options`, only a text reply is accepted.

## Flags

| Flag | Modes | Meaning |
|---|---|---|
| `--mode {inform,blocker,ask}` | all | Required. Selects the behavior. |
| `--message TEXT` | all | Body text. Required for `blocker` and `ask`. Plain text; HTML is escaped. |
| `--project TEXT` | all | Project name in the header. |
| `--stage TEXT` | all | Stage or deliverable in the header. |
| `--status {info,started,completed}` | inform | Title preset. Default `info`. |
| `--title TEXT` | inform | Custom title; overrides `--status`. |
| `--tried TEXT` | blocker | What was already attempted. |
| `--needed TEXT` | blocker | What the human must provide to unblock. |
| `--options "A,B,C"` | ask | Inline keyboard labels, comma-separated, max 12. |
| `--timeout SECONDS` | blocker/ask | Reply deadline. Default `1800`. |
| `--config PATH` | all | Alternate config file. |
| `--no-wait` | blocker/ask | Send and exit without polling (useful for smoke tests). |

## Reply capture

Before sending, the tool reads the current update tail. After sending, it accepts only updates
that are:

- newer than that baseline update id, and
- from the configured `chat_id`, and
- not older than the sent message's `date` (stale queued messages are ignored), and
- for button taps, attached to the message the tool just sent.

It filters strictly by `chat_id`; messages from any other chat are ignored. Bot messages are
ignored. The accepted text, or the selected button label, is printed to stdout and nothing else.

## Exit codes

| Code | Meaning |
|---|---|
| `0` | Message sent; for `blocker`/`ask`, a valid reply was received and printed. |
| `1` | Configuration, network, or Telegram API failure. |
| `2` | Invalid command-line usage (missing `--message`, bad flag, etc.). |
| `3` | Timed out waiting for a reply. The question remains in Telegram; no answer was assumed. |

Diagnostics go to stderr; the answer goes to stdout. An agent can therefore do:

```bash
answer="$(python3 icm/tools/tg_notify.py --mode ask --message "Continue?" --options "Yes,No")" || exit $?
```

Never treat exit `3` as an answer. Report the timeout and stop, or ask again with a longer
`--timeout`.

## Security

- The token is a live credential. Keep `icm/tools/tg_config.json` untracked and `chmod 600`.
- Never put secrets, passwords, customer data, or raw tokens in `--message`; name the secret, not
  its value.
- The tool never logs the token, even when an API call fails.
- Rotate the token with `@BotFather` if it was ever committed or pasted into a public place.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `HTTP 409: Conflict: can't use getUpdates while webhook is active` | A webhook is set. Remove it: `curl -fsS "https://api.telegram.org/bot<TOKEN>/deleteWebhook"`, or use a separate bot for this tool. |
| `HTTP 401: Unauthorized` | Wrong or revoked token. Re-copy it from `@BotFather`. |
| Sends work; replies are never captured | The human replied from a different chat, or the reply predates the sent message. The tool filters by `chat_id` and by the sent message's `date`. Ask the human to reply in the same chat after the alert. |
| `exit 3` immediately | `--timeout 0` or a negative value. Use a positive timeout. |
| `403: Forbidden: bot was blocked by the user` | Unblock the bot in Telegram, then retry. |
| Buttons do not appear | `--options` is empty or all entries were blank. Use `"Yes,No"`. |

## Mandatory use in this workspace

`python3 icm/tools/tg_notify.py` is required whenever an agent:

1. starts or completes a major stage or deliverable (`--mode inform`),
2. hits a missing credential, ambiguous architectural choice, or blocking error (`--mode blocker`
   or `--mode ask`),
3. finishes the entire requested task (`--mode inform --status completed`).

When and what to send is canonical in
[`../_rules/01-change-pipeline.md`](../_rules/01-change-pipeline.md) §5. The tool is not optional.
