"""Main Telegram Chief-of-Staff Trading Desk Orchestrator.

Coordinates the 6-agent pipeline (SCOUT -> ANALYST -> SKEPTIC -> RISK -> EXECUTOR -> LOGGER),
GROK_TRADING_DESK workspace persistence, Telegram operator approval & commands,
and an optional local JSON telemetry bridge for the companion Android app.
"""

from __future__ import annotations

import asyncio
import datetime
import json
import logging
import os
import re
import sys
from typing import Any

from dotenv import load_dotenv
import MetaTrader5 as mt5
from telegram import Update
from telegram.ext import (
    Application,
    ApplicationBuilder,
    CommandHandler,
    ContextTypes,
    MessageHandler,
    filters,
)

from brain import run_chief_of_staff_pipeline, scan_local_llms
from data import (
    TradingDeskWorkspace,
    connect_mt5,
    get_candles,
    get_economic_news,
    get_symbol_market_snapshot,
)
from execution import execute_verified_ticket

# Configure logging without secret leaks
logging.basicConfig(
    format="%(asctime)s - [%(levelname)s] - %(name)s - %(message)s",
    level=logging.INFO,
)
logger = logging.getLogger("trading_bot")

# Configurable list of approved market symbols
TRADING_SYMBOLS = ["EURUSD", "GBPUSD", "USDJPY", "XAUUSD"]

# Scan interval in seconds (every 15 minutes)
SCAN_INTERVAL_SECONDS = 15 * 60

# Global state for pending trade proposal
pending_trade: dict[str, Any] | None = None
trade_lock = asyncio.Lock()
workspace = TradingDeskWorkspace()


def escape_markdown_v2(text: Any) -> str:
    """Escape Telegram MarkdownV2 reserved characters."""
    raw_str = str(text)
    reserved_chars = r"_*[]()~`>#+-=|{}.!\\"
    return re.sub(f"([{re.escape(reserved_chars)}])", r"\\\1", raw_str)


def validate_environment() -> dict[str, Any] | None:
    """Load and validate all four required environment variables."""
    load_dotenv()

    required_vars = ["TELEGRAM_BOT_TOKEN", "TELEGRAM_CHAT_ID", "GROQ_API_KEY", "MT5_PATH"]
    missing = [var for var in required_vars if not os.getenv(var, "").strip()]

    if missing:
        for var in missing:
            logger.error("Startup validation failed: Missing required environment variable '%s'", var)
        return None

    chat_id_str = os.getenv("TELEGRAM_CHAT_ID", "").strip()
    try:
        chat_id = int(chat_id_str)
    except ValueError:
        logger.error("Startup validation failed: TELEGRAM_CHAT_ID must be a valid integer.")
        return None

    return {
        "TELEGRAM_BOT_TOKEN": os.getenv("TELEGRAM_BOT_TOKEN", "").strip(),
        "TELEGRAM_CHAT_ID": chat_id,
        "GROQ_API_KEY": os.getenv("GROQ_API_KEY", "").strip(),
        "MT5_PATH": os.getenv("MT5_PATH", "").strip(),
    }


def format_dashboard_markdown(summary: dict[str, Any]) -> str:
    """Format the Chief-of-Staff Desk Summary for Telegram MarkdownV2."""
    daily_pnl_str = f"${summary['daily_pnl']:.2f}"
    remaining_risk_str = f"${summary['remaining_risk']:.2f}"
    llm = summary.get("llm_config", {})
    llm_line = f"{llm.get('provider', 'groq')}:{llm.get('model', 'GPT-OSS-20B')} (Heretic: {llm.get('heretic_mode', 'skeptic_only')})"
    return (
        f"🏛 *CHIEF OF STAFF // TRADING DESK*\n\n"
        f"• *SYSTEM STATUS:* {escape_markdown_v2(summary['system_status'])}\n"
        f"• *LLM ENGINE:* {escape_markdown_v2(llm_line)}\n"
        f"• *LOCAL MODELS FOUND:* {escape_markdown_v2(len(llm.get('discovered_local_llms', [])))}\n"
        f"• *ACTIVE CANDIDATES:* {escape_markdown_v2(summary['active_candidates'])}\n"
        f"• *CHALLENGED:* {escape_markdown_v2(summary['challenged'])}\n"
        f"• *REJECTED:* {escape_markdown_v2(summary['rejected'])}\n"
        f"• *AWAITING APPROVAL:* {escape_markdown_v2(summary['awaiting_approval'])}\n"
        f"• *OPEN POSITIONS:* {escape_markdown_v2(summary['open_positions'])}\n"
        f"• *DAILY P&L:* {escape_markdown_v2(daily_pnl_str)}\n"
        f"• *REMAINING RISK:* {escape_markdown_v2(remaining_risk_str)}"
    )


async def scan_market_cycle(application: Application, groq_api_key: str, chat_id: int) -> None:
    """Execute one Chief-of-Staff 6-agent scan pass across all approved symbols."""
    global pending_trade

    locked, lock_reason = workspace.is_desk_locked()
    if locked:
        logger.warning("Skipping scan cycle: Desk is LOCKED (%s). Use /unlock to restart.", lock_reason)
        return

    logger.info("Starting 6-agent scan cycle for symbols: %s", TRADING_SYMBOLS)
    news = get_economic_news()

    summary = workspace.get_dashboard_summary()
    challenged_count = summary["challenged"]
    rejected_count = summary["rejected"]
    active_candidates = 0

    for symbol in TRADING_SYMBOLS:
        try:
            logger.info("Pipeline scanning %s...", symbol)
            df_15m, df_1h = get_candles(symbol)
            if df_15m is None or df_1h is None:
                logger.warning("Skipping %s due to unavailable candle data.", symbol)
                continue

            snapshot = get_symbol_market_snapshot(symbol)
            result = run_chief_of_staff_pipeline(
                symbol=symbol,
                df_15m=df_15m,
                df_1h=df_1h,
                economic_news=news,
                snapshot=snapshot,
                groq_api_key=groq_api_key,
                workspace=workspace,
            )

            status = result.get("status")
            if status == "CHALLENGED":
                challenged_count += 1
            elif status == "REJECTED":
                rejected_count += 1
            elif status == "AWAITING_APPROVAL" and result.get("setup_found"):
                active_candidates += 1
                ticket = result["ticket"]
                analysis = result["analysis"]

                async with trade_lock:
                    pending_trade = {
                        "symbol": ticket["asset"],
                        "action": ticket["direction"],
                        "entry": ticket["entry"],
                        "sl": ticket["stop"],
                        "tp": ticket["take_profit"],
                        "lot_size": ticket["position_size"],
                        "ticket": ticket,
                    }

                workspace.update_state(
                    active_candidates=active_candidates,
                    challenged_count=challenged_count,
                    rejected_count=rejected_count,
                    awaiting_approval_count=1,
                    system_status="AWAITING_APPROVAL",
                    last_cycle_utc=datetime.datetime.now(datetime.timezone.utc).isoformat(),
                )

                pipeline_str = "SCOUT -> ANALYST -> SKEPTIC -> RISK -> EXECUTOR"
                max_loss_str = f"${ticket['max_loss']}"
                message = (
                    f"🚨 *NEW AI TRADE SETUP IDENTIFIED*\n"
                    f"_{escape_markdown_v2(pipeline_str)}_\n\n"
                    f"• *Symbol:* {escape_markdown_v2(symbol)}\n"
                    f"• *Direction:* {escape_markdown_v2(ticket['direction'])}\n"
                    f"• *Position Size:* {escape_markdown_v2(ticket['position_size'])} lot\n"
                    f"• *Entry:* {escape_markdown_v2(ticket['entry'])}\n"
                    f"• *Stop Loss:* {escape_markdown_v2(ticket['stop'])}\n"
                    f"• *Take Profit:* {escape_markdown_v2(ticket['take_profit'])}\n"
                    f"• *Max Loss:* {escape_markdown_v2(max_loss_str)}\n"
                    f"• *Confidence Score:* {escape_markdown_v2(analysis['confidence_score'])}\n\n"
                    f"*Rationale:*\n{escape_markdown_v2(analysis['rationale'])}\n\n"
                    f"{escape_markdown_v2('Reply YES to execute this trade.')}"
                )

                try:
                    await application.bot.send_message(
                        chat_id=chat_id,
                        text=message,
                        parse_mode="MarkdownV2",
                    )
                    logger.info("Trade ticket sent for %s to chat ID %s", symbol, chat_id)
                except Exception as send_err:
                    logger.error("Failed to send Telegram alert: %s", send_err)
                break

        except Exception as sym_err:
            logger.error("Error processing symbol %s in scan cycle: %s", symbol, sym_err)
            continue

    workspace.update_state(
        active_candidates=active_candidates,
        challenged_count=challenged_count,
        rejected_count=rejected_count,
        last_cycle_utc=datetime.datetime.now(datetime.timezone.utc).isoformat(),
    )


async def background_scanner(application: Application, groq_api_key: str, chat_id: int) -> None:
    """Background task running the 6-agent pipeline every 15 minutes."""
    logger.info("6-Agent Market Scanner background task started.")
    try:
        while True:
            await scan_market_cycle(application, groq_api_key, chat_id)
            await asyncio.sleep(SCAN_INTERVAL_SECONDS)
    except asyncio.CancelledError:
        logger.info("Market scanner background task received cancellation.")
    except Exception as exc:
        logger.error("Unexpected failure in market scanner task: %s", exc)


async def _approve_and_execute_pending() -> str:
    """Atomically claim and execute the pending trade ticket."""
    global pending_trade
    trade_to_execute = None
    async with trade_lock:
        if pending_trade is not None:
            trade_to_execute = pending_trade
            pending_trade = None

    if not trade_to_execute:
        return "No pending trade to execute or trade was already processed."

    ticket = dict(trade_to_execute.get("ticket", {}))
    if not ticket:
        ticket = {
            "asset": trade_to_execute["symbol"],
            "direction": trade_to_execute["action"],
            "position_size": trade_to_execute.get("lot_size", 0.01),
            "entry_condition": f"Market near {trade_to_execute['entry']}",
            "stop": trade_to_execute["sl"],
            "take_profit": trade_to_execute["tp"],
            "exit_plan": f"TP {trade_to_execute['tp']}",
            "max_loss": 25.0,
            "cleared_by": ["SCOUT", "ANALYST", "SKEPTIC", "RISK"],
        }

    ticket["approval_status"] = "APPROVED"
    workspace.append_audit_event(
        {"agent": "OPERATOR", "symbol": ticket["asset"], "decision": "APPROVED"}
    )
    return execute_verified_ticket(ticket, workspace)


async def _reject_pending() -> str:
    """Atomically cancel and archive the pending trade ticket."""
    global pending_trade
    async with trade_lock:
        if pending_trade is None:
            return "No pending trade to cancel."
        cancelled = pending_trade
        pending_trade = None

    symbol = cancelled["symbol"]
    workspace.write_timestamped_record("REJECTED", symbol, {"stage": "OPERATOR", "ticket": cancelled})
    workspace.update_state(awaiting_approval_count=0, system_status="WATCHING")
    workspace.append_audit_event({"agent": "OPERATOR", "symbol": symbol, "decision": "CANCELLED"})
    return "Trade Cancelled."


async def handle_user_reply(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Handle case-insensitive YES / NO replies from the authorized Telegram chat."""
    if not update.effective_chat or not update.message or not update.message.text:
        return

    authorized_chat_id = context.application.bot_data.get("authorized_chat_id")
    if update.effective_chat.id != authorized_chat_id:
        logger.warning("Ignored message from unauthorized chat ID: %s", update.effective_chat.id)
        return

    text = update.message.text.strip().upper()
    if text == "YES":
        result = await _approve_and_execute_pending()
        await update.message.reply_text(result)
    elif text == "NO":
        result = await _reject_pending()
        await update.message.reply_text(result)


async def cmd_desk_status(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /desk or /status command showing the Chief-of-Staff summary."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    summary = workspace.get_dashboard_summary()
    if update.message:
        await update.message.reply_text(format_dashboard_markdown(summary), parse_mode="MarkdownV2")


async def cmd_unlock_desk(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /unlock command allowing operator restart of a RISK-locked desk."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    workspace.set_desk_locked(False, "Unlocked by operator command")
    if update.message:
        await update.message.reply_text("Trading Desk unlocked by operator. Scanner resumed.")


async def cmd_force_scan(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /scan command to run an immediate 6-agent cycle."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    if update.message:
        await update.message.reply_text("Initiating 6-agent Chief-of-Staff scan cycle...")
    await scan_market_cycle(
        context.application,
        context.application.bot_data["groq_api_key"],
        context.application.bot_data["authorized_chat_id"],
    )


async def cmd_audit_log(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /audit command returning the latest 5 append-only audit records."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    events = workspace.read_recent_audit_events(limit=5)
    if not events:
        if update.message:
            await update.message.reply_text("Audit log is currently empty.")
        return
    lines = [
        f"[{e.get('agent', 'DESK')}] {e.get('symbol', '-')}: {e.get('decision', '-')}"
        for e in events
    ]
    if update.message:
        await update.message.reply_text("Recent AUDIT_LOG entries:\n" + "\n".join(lines))


async def cmd_scan_llms(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /llm or /models command to scan local LLM ports and inspect routing."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    found = await asyncio.to_thread(scan_local_llms, workspace)
    llm_cfg = workspace.get_dashboard_summary().get("llm_config", {})
    lines = [
        f"Active Routing: {llm_cfg.get('routing_mode')} | Provider: {llm_cfg.get('provider')}:{llm_cfg.get('model')}",
        f"Heretic Mode: {llm_cfg.get('heretic_mode')} (Heretic Model: {llm_cfg.get('heretic_model') or 'prompt-profile'})",
        f"Discovered Local LLMs ({len(found)}):",
    ]
    for m in found[:10]:
        tag = " [HERETIC]" if m.get("is_heretic") else ""
        lines.append(f"- {m['provider']} | {m['model']}{tag} @ {m['endpoint']} ({m['latency_ms']}ms)")
    if not found:
        lines.append("- None detected on local ports (11434, 1234, 8080, 8000, 1337, 8081).")
    if update.message:
        await update.message.reply_text("\n".join(lines))


async def cmd_set_provider(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /provider <auto|groq|local_first|local_only|heretic> command."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    args = context.args or []
    allowed = ("auto", "groq", "local_first", "local_only", "heretic")
    if not args or args[0].lower() not in allowed:
        if update.message:
            await update.message.reply_text(f"Usage: /provider <{'|'.join(allowed)}>")
        return
    mode = args[0].lower()
    updates: dict[str, Any] = {"llm_routing_mode": mode}
    if mode == "groq":
        updates.update({"llm_provider": "groq", "llm_model": "GPT-OSS-20B"})
    workspace.update_state(**updates)
    workspace.append_audit_event({"agent": "OPERATOR", "stage": "LLM_ROUTING", "decision": mode.upper()})
    if update.message:
        await update.message.reply_text(f"LLM routing mode set to '{mode}'.")


async def cmd_set_heretic(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    """Authorized /heretic <off|skeptic_only|full_contrarian> command."""
    if not update.effective_chat or update.effective_chat.id != context.application.bot_data.get("authorized_chat_id"):
        return
    args = context.args or []
    allowed = ("off", "skeptic_only", "full_contrarian")
    if not args or args[0].lower() not in allowed:
        if update.message:
            await update.message.reply_text(f"Usage: /heretic <{'|'.join(allowed)}>")
        return
    mode = args[0].lower()
    workspace.update_state(heretic_mode=mode)
    workspace.append_audit_event({"agent": "OPERATOR", "stage": "HERETIC_MODE", "decision": mode.upper()})
    if update.message:
        await update.message.reply_text(f"Heretic LLM mode set to '{mode}'.")


async def _handle_bridge_client(reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
    """Lightweight read/command HTTP JSON bridge for the companion Android Trading Desk."""
    try:
        raw_req = await asyncio.wait_for(reader.read(8192), timeout=3.0)
        decoded = raw_req.decode("utf-8", errors="ignore")
        head, _, body_text = decoded.partition("\r\n\r\n")
        request_line = head.splitlines()[0] if head else ""
        parts = request_line.split(" ")
        method = parts[0] if len(parts) > 0 else "GET"
        path = parts[1] if len(parts) > 1 else "/"

        req_json: dict[str, Any] = {}
        if body_text.strip():
            try:
                req_json = json.loads(body_text.strip())
            except Exception:
                req_json = {}

        if method == "GET" and path == "/api/desk":
            payload = {
                "summary": workspace.get_dashboard_summary(),
                "pending_trade": pending_trade,
                "symbols": TRADING_SYMBOLS,
            }
            status_line = "HTTP/1.1 200 OK"
        elif method == "POST" and path == "/api/approve":
            msg = await _approve_and_execute_pending()
            payload = {"result": msg}
            status_line = "HTTP/1.1 200 OK"
        elif method == "POST" and path == "/api/reject":
            msg = await _reject_pending()
            payload = {"result": msg}
            status_line = "HTTP/1.1 200 OK"
        elif method == "POST" and path == "/api/unlock":
            workspace.set_desk_locked(False, "Unlocked via Companion Desk")
            payload = {"result": "Desk unlocked"}
            status_line = "HTTP/1.1 200 OK"
        elif method == "POST" and path == "/api/llm/scan":
            found = await asyncio.to_thread(scan_local_llms, workspace)
            payload = {
                "result": f"Scanned local ports: {len(found)} model(s) found.",
                "models": found,
                "llm_config": workspace.get_dashboard_summary().get("llm_config", {}),
            }
            status_line = "HTTP/1.1 200 OK"
        elif method == "POST" and path == "/api/llm/select":
            updates: dict[str, Any] = {}
            if "routing_mode" in req_json:
                updates["llm_routing_mode"] = str(req_json["routing_mode"])
            if "provider" in req_json:
                updates["llm_provider"] = str(req_json["provider"])
            if "endpoint" in req_json:
                updates["llm_endpoint"] = str(req_json["endpoint"])
            if "model" in req_json:
                updates["llm_model"] = str(req_json["model"])
            if "heretic_mode" in req_json:
                updates["heretic_mode"] = str(req_json["heretic_mode"])
            if updates:
                workspace.update_state(**updates)
                workspace.append_audit_event({"agent": "OPERATOR", "stage": "LLM_SELECT", "decision": updates})
            payload = {
                "result": "LLM routing configuration updated.",
                "llm_config": workspace.get_dashboard_summary().get("llm_config", {}),
            }
            status_line = "HTTP/1.1 200 OK"
        else:
            payload = {"error": "Not found"}
            status_line = "HTTP/1.1 404 Not Found"

        body = json.dumps(payload, default=str).encode("utf-8")
        headers = (
            f"{status_line}\r\n"
            f"Content-Type: application/json\r\n"
            f"Content-Length: {len(body)}\r\n"
            f"Connection: close\r\n\r\n"
        ).encode("utf-8")
        writer.write(headers + body)
        await writer.drain()
    except Exception:
        pass
    finally:
        writer.close()


async def post_init(application: Application) -> None:
    """Initialize local LLM scan, background scanner, and telemetry bridge on startup."""
    await asyncio.to_thread(scan_local_llms, workspace)

    groq_api_key = application.bot_data["groq_api_key"]
    chat_id = application.bot_data["authorized_chat_id"]

    application.bot_data["scanner_task"] = asyncio.create_task(
        background_scanner(application, groq_api_key, chat_id)
    )

    try:
        host = os.getenv("DESK_BRIDGE_HOST", "127.0.0.1")
        port = int(os.getenv("DESK_BRIDGE_PORT", "8787"))
        bridge_server = await asyncio.start_server(_handle_bridge_client, host, port)
        application.bot_data["bridge_server"] = bridge_server
        logger.info("Trading Desk telemetry bridge listening on %s:%s", host, port)
    except Exception as exc:
        logger.warning("Could not start local telemetry bridge: %s", exc)


async def post_shutdown(application: Application) -> None:
    """Gracefully stop background tasks, telemetry bridge, and MT5."""
    logger.info("Shutting down Chief-of-Staff Trading Desk services...")
    scanner_task: asyncio.Task | None = application.bot_data.get("scanner_task")
    if scanner_task and not scanner_task.done():
        scanner_task.cancel()
        try:
            await scanner_task
        except asyncio.CancelledError:
            pass

    bridge_server = application.bot_data.get("bridge_server")
    if bridge_server is not None:
        bridge_server.close()
        await bridge_server.wait_closed()

    try:
        workspace.write_daily_report()
    except Exception:
        pass

    try:
        mt5.shutdown()
        logger.info("MetaTrader 5 terminal connection shutdown cleanly.")
    except Exception as exc:
        logger.error("Error shutting down MT5: %s", exc)


def main() -> None:
    """Application entry point."""
    config = validate_environment()
    if config is None:
        logger.error("Application startup aborted due to configuration errors.")
        sys.exit(1)

    workspace.ensure_structure()

    mt5_path = config["MT5_PATH"]
    if not connect_mt5(mt5_path):
        error_code, error_msg = mt5.last_error()
        logger.warning(
            "Initial MT5 connection attempt was unsuccessful (Error [%s]: %s). "
            "Bot will continue running and retry connection during execution.",
            error_code,
            error_msg,
        )

    application = (
        ApplicationBuilder()
        .token(config["TELEGRAM_BOT_TOKEN"])
        .post_init(post_init)
        .post_shutdown(post_shutdown)
        .build()
    )

    application.bot_data["authorized_chat_id"] = config["TELEGRAM_CHAT_ID"]
    application.bot_data["groq_api_key"] = config["GROQ_API_KEY"]

    application.add_handler(CommandHandler(["desk", "status"], cmd_desk_status))
    application.add_handler(CommandHandler("scan", cmd_force_scan))
    application.add_handler(CommandHandler("unlock", cmd_unlock_desk))
    application.add_handler(CommandHandler("audit", cmd_audit_log))
    application.add_handler(CommandHandler(["llm", "models", "scan_llm"], cmd_scan_llms))
    application.add_handler(CommandHandler("provider", cmd_set_provider))
    application.add_handler(CommandHandler("heretic", cmd_set_heretic))
    application.add_handler(MessageHandler(filters.TEXT & (~filters.COMMAND), handle_user_reply))

    logger.info("Telegram 6-Agent Chief-of-Staff Trading Desk starting polling...")
    application.run_polling(drop_pending_updates=True)


if __name__ == "__main__":
    main()
