#!/usr/bin/env python3
"""Telegram human-in-the-loop notifier for ICM workspaces.

Standard library only (urllib + json), so it runs anywhere with Python 3.8+:

    python3 icm/tools/tg_notify.py --mode inform --status completed --message "Stage 01 done"
    python3 icm/tools/tg_notify.py --mode blocker --message "Missing API key" --needed "Set API_KEY"
    python3 icm/tools/tg_notify.py --mode ask --message "Ship it?" --options "Yes,No,Skip"

Modes:
  inform   Send a formatted status message and exit immediately.
  blocker  Send a high-priority alert, then block until the configured chat replies.
  ask      Send a question with optional inline buttons, then block for a button or text reply.

Exit codes:
  0  message sent, or a reply/answer was received
  1  configuration, network, or Telegram API failure
  2  invalid command-line usage (argparse)
  3  timed out waiting for a reply

The answer from blocker/ask is printed to stdout, one line, and nothing else, so an agent can
capture it directly. Diagnostics go to stderr.
"""

from __future__ import annotations

import argparse
import html
import json
import os
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Tuple

API_URL = "https://api.telegram.org/bot{token}/{method}"
DEFAULT_TIMEOUT = 1800
POLL_SECONDS = 20
EXIT_OK = 0
EXIT_ERROR = 1
EXIT_TIMEOUT = 3

STATUS_TITLES = {
    "info": "ℹ️ Update",
    "started": "🚀 Stage Started",
    "completed": "✅ Task Completed",
}


class TelegramError(RuntimeError):
    """A safe, user-facing error that never contains the bot token."""


def eprint(*args: Any) -> None:
    print(*args, file=sys.stderr)


def utc_stamp() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")


def load_config(path: Path) -> Tuple[str, str]:
    """Load bot_token and chat_id, letting environment variables win."""
    data: Dict[str, Any] = {}
    if path.exists():
        try:
            loaded = json.loads(path.read_text(encoding="utf-8"))
        except OSError as exc:
            raise TelegramError(f"Cannot read config {path}: {exc}") from exc
        except ValueError as exc:
            raise TelegramError(f"Config {path} is not valid JSON: {exc}") from exc
        if not isinstance(loaded, dict):
            raise TelegramError(f"Config {path} must contain a JSON object.")
        data = loaded

    token = str(os.environ.get("TG_BOT_TOKEN") or data.get("bot_token") or "").strip()
    chat = str(os.environ.get("TG_CHAT_ID") or data.get("chat_id") or "").strip()
    if not token:
        raise TelegramError("Missing bot_token: set icm/tools/tg_config.json or TG_BOT_TOKEN.")
    if not chat:
        raise TelegramError("Missing chat_id: set icm/tools/tg_config.json or TG_CHAT_ID.")
    return token, chat


def chat_value(raw: str) -> Any:
    """Telegram accepts an integer or a string chat id; use int when numeric."""
    try:
        return int(raw)
    except ValueError:
        return raw


def safe_error(body: str) -> str:
    try:
        payload = json.loads(body)
    except ValueError:
        return body.strip()[:300] or "unknown error"
    description = str(payload.get("description") or "unknown error")
    code = payload.get("error_code")
    return f"{code}: {description}" if code is not None else description


def api(token: str, method: str, payload: Optional[Dict[str, Any]] = None,
        timeout: int = 30) -> Any:
    """Call one Bot API method and return its result."""
    url = API_URL.format(token=token, method=method)
    body = None
    if payload is not None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    request = urllib.request.Request(
        url,
        data=body,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            raw = response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", "replace")
        raise TelegramError(
            f"Telegram {method} failed (HTTP {exc.code}): {safe_error(raw)}"
        ) from exc
    except (urllib.error.URLError, TimeoutError, OSError) as exc:
        raise TelegramError(f"Telegram {method} is unreachable: {exc}") from exc

    try:
        data = json.loads(raw)
    except ValueError as exc:
        raise TelegramError(f"Telegram {method} returned invalid JSON.") from exc
    if not data.get("ok"):
        raise TelegramError(f"Telegram {method} failed: {safe_error(raw)}")
    return data.get("result")


def get_updates(token: str, offset: Optional[int] = None,
                timeout: int = POLL_SECONDS) -> List[Dict[str, Any]]:
    payload: Dict[str, Any] = {
        "timeout": int(timeout),
        "allowed_updates": ["message", "callback_query"],
    }
    if offset is not None:
        payload["offset"] = int(offset)
    result = api(token, "getUpdates", payload, timeout=max(15, int(timeout) + 15))
    return result or []


def latest_update_id(token: str) -> int:
    """Read the current tail so pre-existing updates cannot be mistaken for a reply."""
    updates = get_updates(token, offset=-1, timeout=0)
    return max((int(item.get("update_id", 0)) for item in updates), default=0)


def send_message(token: str, chat: Any, text: str,
                 reply_markup: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
    payload: Dict[str, Any] = {
        "chat_id": chat,
        "text": text,
        "parse_mode": "HTML",
        "disable_web_page_preview": True,
    }
    if reply_markup:
        payload["reply_markup"] = reply_markup
    result = api(token, "sendMessage", payload)
    if not isinstance(result, dict):
        raise TelegramError("Telegram sendMessage returned no message object.")
    return result


def meta_block(project: Optional[str], stage: Optional[str]) -> List[str]:
    lines = []
    if project:
        lines.append(f"<b>Project:</b> {html.escape(project)}")
    if stage:
        lines.append(f"<b>Stage:</b> {html.escape(stage)}")
    return lines


def build_inform_text(args: argparse.Namespace) -> str:
    title = args.title or STATUS_TITLES[args.status]
    parts = [f"<b>{html.escape(title)}</b>"]
    meta = meta_block(args.project, args.stage)
    if meta:
        parts.append("\n".join(meta))
    if args.message.strip():
        parts.append(html.escape(args.message.strip()))
    parts.append(f"<i>{utc_stamp()}</i>")
    return "\n\n".join(parts)


def build_blocker_text(args: argparse.Namespace) -> str:
    parts = [f"<b>🚨 BLOCKER</b>"]
    meta = meta_block(args.project, args.stage)
    if meta:
        parts.append("\n".join(meta))
    parts.append(f"<b>What failed:</b>\n{html.escape(args.message.strip())}")
    if args.tried.strip():
        parts.append(f"<b>What was tried:</b>\n{html.escape(args.tried.strip())}")
    if args.needed.strip():
        parts.append(f"<b>What is needed:</b>\n{html.escape(args.needed.strip())}")
    parts.append(
        f"<i>Reply to this message to unblock. Waiting up to {args.timeout}s "
        f"({utc_stamp()}).</i>"
    )
    return "\n\n".join(parts)


def build_ask_text(args: argparse.Namespace) -> str:
    parts = ["<b>❓ Question</b>"]
    meta = meta_block(args.project, args.stage)
    if meta:
        parts.append("\n".join(meta))
    parts.append(html.escape(args.message.strip()))
    hint = "Reply with text"
    if args.options_list:
        hint = "Tap an option or reply with text"
    parts.append(
        f"<i>{hint}. Waiting up to {args.timeout}s ({utc_stamp()}).</i>"
    )
    return "\n\n".join(parts)


def options_keyboard(options: Iterable[str]) -> Optional[Dict[str, Any]]:
    labels = list(options)
    if not labels:
        return None
    rows: List[List[Dict[str, str]]] = []
    row: List[Dict[str, str]] = []
    for index, label in enumerate(labels):
        row.append({"text": label, "callback_data": f"opt:{index}"})
        if len(row) == 2:
            rows.append(row)
            row = []
    if row:
        rows.append(row)
    return {"inline_keyboard": rows}


def parse_options(raw: Optional[str]) -> List[str]:
    if not raw:
        return []
    options = [item.strip() for item in raw.split(",") if item.strip()]
    if not options:
        raise TelegramError("--options was given but contained no choices.")
    if len(options) > 12:
        raise TelegramError("--options supports at most 12 choices.")
    for label in options:
        if len(label) > 64:
            raise TelegramError(f"Option is too long for a button (max 64): {label!r}")
    return options


def answer_callback(token: str, callback_query_id: str, text: str) -> None:
    try:
        api(token, "answerCallbackQuery", {
            "callback_query_id": callback_query_id,
            "text": text[:200],
            "show_alert": False,
        })
    except TelegramError:
        pass  # The tap still counts; a failed spinner clear must not lose the answer.


def edit_choice(token: str, chat: Any, message_id: int, base_text: str,
                label: str) -> None:
    """Remove the keyboard and show the selected option in the original message."""
    new_text = f"{base_text}\n\n<b>✅ Selected:</b> {html.escape(label)}"
    try:
        api(token, "editMessageText", {
            "chat_id": chat,
            "message_id": message_id,
            "text": new_text,
            "parse_mode": "HTML",
            "reply_markup": {"inline_keyboard": []},
        })
    except TelegramError:
        pass  # Older messages may no longer be editable; the answer is still valid.


def reply_from_update(update: Dict[str, Any], chat_key: str,
                      sent_message_id: Optional[int],
                      sent_date: Optional[int],
                      options: List[str]) -> Optional[str]:
    """Return a reply for this chat, or None for stale/unrelated updates."""
    callback = update.get("callback_query")
    if isinstance(callback, dict):
        message = callback.get("message") or {}
        message_chat = (message.get("chat") or {}).get("id")
        if str(message_chat) != chat_key:
            return None
        if sent_message_id is not None and message.get("message_id") != sent_message_id:
            return None
        data = str(callback.get("data") or "")
        if data.startswith("opt:"):
            try:
                index = int(data.split(":", 1)[1])
                return options[index]
            except (ValueError, IndexError):
                return data
        return data or None

    message = update.get("message")
    if not isinstance(message, dict):
        return None
    message_chat = (message.get("chat") or {}).get("id")
    if str(message_chat) != chat_key:
        return None
    sender = message.get("from") or {}
    if sender.get("is_bot"):
        return None
    if sent_date is not None and int(message.get("date", 0)) < sent_date:
        return None  # stale message queued before our send
    text = str(message.get("text") or "").strip()
    return text or None


def wait_for_reply(token: str, chat: Any, chat_key: str,
                   message: Dict[str, Any], baseline: int,
                   deadline: float, options: List[str],
                   ask_mode: bool) -> Optional[str]:
    """Poll until a valid reply arrives or the deadline passes."""
    sent_message_id = int(message.get("message_id", 0)) or None
    sent_date = int(message.get("date", 0)) or None
    next_offset = baseline + 1
    failures = 0

    while True:
        remaining = deadline - time.time()
        if remaining <= 0:
            return None
        poll = min(POLL_SECONDS, max(1, int(remaining)))
        try:
            updates = get_updates(token, offset=next_offset, timeout=poll)
            failures = 0
        except TelegramError as exc:
            failures += 1
            if failures >= 3:
                raise
            eprint(f"tg_notify: polling retry {failures}/3: {exc}")
            time.sleep(min(2, max(0.1, deadline - time.time())))
            continue

        for update in updates:
            try:
                update_id = int(update.get("update_id", 0))
            except (TypeError, ValueError):
                continue
            if update_id <= baseline:
                continue
            next_offset = max(next_offset, update_id + 1)
            answer = reply_from_update(
                update, chat_key, sent_message_id, sent_date, options
            )
            if answer is None:
                continue
            callback = update.get("callback_query")
            if isinstance(callback, dict) and ask_mode:
                answer_callback(token, str(callback.get("id") or ""), answer)
                base = build_ask_text_for_edit(message, options)
                edit_choice(token, chat, int(message.get("message_id", 0)),
                            base, answer)
            return answer


def build_ask_text_for_edit(message: Dict[str, Any], options: List[str]) -> str:
    text = str(message.get("text") or "")
    # Drop the previous "waiting" footer so the edited message stays clean.
    marker = "\n\n<i>"
    index = text.rfind(marker)
    return text[:index] if index != -1 else text


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Send ICM status/blocker/questions to Telegram and capture replies.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=(
            "Examples:\n"
            "  tg_notify.py --mode inform --status completed --project demo --stage 02 --message 'Plan approved'\n"
            "  tg_notify.py --mode blocker --message 'API key missing' --tried 'Read .env' --needed 'Set API_KEY'\n"
            "  tg_notify.py --mode ask --message 'Ship it?' --options 'Yes,No,Skip' --timeout 600\n"
        ),
    )
    parser.add_argument("--mode", required=True, choices=["inform", "blocker", "ask"])
    parser.add_argument("--message", default="", help="Body text (required for blocker/ask).")
    parser.add_argument("--title", help="Override the inform-mode title.")
    parser.add_argument("--status", choices=sorted(STATUS_TITLES), default="info",
                        help="Inform-mode preset: info, started, completed.")
    parser.add_argument("--project", help="Project name shown in the message header.")
    parser.add_argument("--stage", help="Stage or deliverable shown in the message header.")
    parser.add_argument("--tried", default="", help="Blocker: what was already attempted.")
    parser.add_argument("--needed", default="", help="Blocker: what the human must provide.")
    parser.add_argument("--options", help="Ask: comma-separated inline button labels.")
    parser.add_argument("--timeout", type=int, default=DEFAULT_TIMEOUT,
                        help=f"Seconds to wait for a reply (default {DEFAULT_TIMEOUT}).")
    parser.add_argument("--config", type=Path,
                        help="Config path (default: icm/tools/tg_config.json beside this script).")
    parser.add_argument("--no-wait", action="store_true",
                        help="blocker/ask: send and exit instead of waiting for a reply.")
    return parser


def main(argv: Optional[List[str]] = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    try:
        args.options_list = parse_options(args.options)
        if args.mode in ("blocker", "ask") and not args.message.strip():
            parser.error(f"--mode {args.mode} requires --message")
        if args.mode != "ask" and args.options:
            parser.error("--options is only valid with --mode ask")
        if args.timeout < 0:
            parser.error("--timeout must be zero or positive")
        if args.mode == "ask" and args.no_wait and args.options_list:
            eprint("tg_notify: --no-wait ignores inline options (nothing can be tapped).")

        config_path = args.config or (Path(__file__).resolve().parent / "tg_config.json")
        token, chat_raw = load_config(config_path)
        chat = chat_value(chat_raw)
        chat_key = str(chat)

        if args.mode == "inform":
            message = send_message(token, chat, build_inform_text(args))
            print(f"sent message {message.get('message_id', '?')} to {chat_key}")
            return EXIT_OK

        baseline = latest_update_id(token)

        if args.mode == "blocker":
            text = build_blocker_text(args)
            keyboard = None
        else:
            text = build_ask_text(args)
            keyboard = options_keyboard(args.options_list)

        sent = send_message(token, chat, text, keyboard)
        if args.no_wait:
            print(f"sent message {sent.get('message_id', '?')} to {chat_key} (no-wait)")
            return EXIT_OK

        deadline = time.time() + args.timeout
        answer = wait_for_reply(
            token, chat, chat_key, sent, baseline, deadline,
            args.options_list, ask_mode=(args.mode == "ask"),
        )
        if answer is None:
            eprint(f"tg_notify: no reply within {args.timeout}s; gave up waiting.")
            return EXIT_TIMEOUT
        print(answer)
        return EXIT_OK
    except TelegramError as exc:
        eprint(f"tg_notify: {exc}")
        return EXIT_ERROR
    except KeyboardInterrupt:
        eprint("tg_notify: interrupted while waiting for a reply.")
        return EXIT_ERROR


if __name__ == "__main__":
    sys.exit(main())
