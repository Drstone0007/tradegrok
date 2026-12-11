"""Market, Economic News, and Shared Trading Desk Workspace Module.

Handles MetaTrader 5 initialization, multi-timeframe candle retrieval,
market microstructure snapshots (spread/liquidity), real XML/RSS economic
news parsing, and the append-only GROK_TRADING_DESK shared workspace.
"""

from __future__ import annotations

import datetime
import json
import logging
import os
import re
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any

import feedparser
import MetaTrader5 as mt5
import pandas as pd
import requests

logger = logging.getLogger(__name__)

# Economic news feed URL (Forex Factory Weekly Calendar XML)
ECONOMIC_CALENDAR_XML_URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.xml"
REQUEST_TIMEOUT_SECONDS = 15

# Shared 6-Agent Workspace Directory Layout
WORKSPACE_ROOT = Path(os.getenv("TRADING_DESK_DIR", "GROK_TRADING_DESK"))
WORKSPACE_FOLDERS = (
    "INBOX",
    "RESEARCH",
    "TICKETS",
    "REJECTED",
    "POSITIONS",
    "AUDIT_LOG",
    "DAILY_REPORTS",
)

# Keys stripped automatically before writing any workspace artifact
_FORBIDDEN_SECRET_KEYS = {
    "telegram_bot_token",
    "groq_api_key",
    "api_key",
    "token",
    "password",
    "secret",
    "wallet_seed",
    "seed",
    "otp",
    "one_time_code",
}


def _sanitize_for_workspace(data: Any) -> Any:
    """Recursively strip any secret-like fields before persisting workspace files."""
    if isinstance(data, dict):
        return {
            k: _sanitize_for_workspace(v)
            for k, v in data.items()
            if str(k).lower() not in _FORBIDDEN_SECRET_KEYS
        }
    if isinstance(data, list):
        return [_sanitize_for_workspace(item) for item in data]
    return data


class TradingDeskWorkspace:
    """Manages the GROK_TRADING_DESK shared folder structure and append-only audit log."""

    def __init__(self, root: Path | str = WORKSPACE_ROOT) -> None:
        self.root = Path(root)
        self.state_file = self.root / "desk_state.json"
        self.ensure_structure()

    def ensure_structure(self) -> None:
        """Create the shared workspace and all seven required subdirectories."""
        self.root.mkdir(parents=True, exist_ok=True)
        for folder in WORKSPACE_FOLDERS:
            (self.root / folder).mkdir(parents=True, exist_ok=True)

        if not self.state_file.exists():
            initial_state = {
                "desk_locked": False,
                "lock_reason": "",
                "daily_loss_limit_usd": float(os.getenv("DAILY_LOSS_LIMIT_USD", "250.0")),
                "max_risk_per_trade_pct": float(os.getenv("MAX_RISK_PER_TRADE_PCT", "1.0")),
                "daily_pnl_usd": 0.0,
                "active_candidates": 0,
                "challenged_count": 0,
                "rejected_count": 0,
                "awaiting_approval_count": 0,
                "open_positions_count": 0,
                "system_status": "WATCHING",
                "last_cycle_utc": None,
                "llm_routing_mode": os.getenv("LLM_ROUTING_MODE", "auto"),
                "llm_provider": "groq",
                "llm_endpoint": "https://api.groq.com/openai/v1",
                "llm_model": "GPT-OSS-20B",
                "heretic_mode": os.getenv("HERETIC_MODE", "skeptic_only"),
                "heretic_model": None,
                "discovered_local_llms": [],
                "last_llm_scan_utc": None,
            }
            self.state_file.write_text(json.dumps(initial_state, indent=2), encoding="utf-8")

    def _read_state(self) -> dict[str, Any]:
        self.ensure_structure()
        try:
            return json.loads(self.state_file.read_text(encoding="utf-8"))
        except Exception:
            return {
                "desk_locked": False,
                "lock_reason": "",
                "daily_loss_limit_usd": 250.0,
                "max_risk_per_trade_pct": 1.0,
                "daily_pnl_usd": 0.0,
                "active_candidates": 0,
                "challenged_count": 0,
                "rejected_count": 0,
                "awaiting_approval_count": 0,
                "open_positions_count": 0,
                "system_status": "WATCHING",
                "last_cycle_utc": None,
                "llm_routing_mode": "auto",
                "llm_provider": "groq",
                "llm_endpoint": "https://api.groq.com/openai/v1",
                "llm_model": "GPT-OSS-20B",
                "heretic_mode": "skeptic_only",
                "heretic_model": None,
                "discovered_local_llms": [],
                "last_llm_scan_utc": None,
            }

    def update_state(self, **updates: Any) -> dict[str, Any]:
        """Update live desk counters and status flags safely."""
        state = self._read_state()
        for key, value in updates.items():
            state[key] = _sanitize_for_workspace(value)
        self.state_file.write_text(json.dumps(state, indent=2), encoding="utf-8")
        return state

    def is_desk_locked(self) -> tuple[bool, str]:
        """Return whether the RISK desk lock is currently active."""
        state = self._read_state()
        return bool(state.get("desk_locked", False)), str(state.get("lock_reason", ""))

    def set_desk_locked(self, locked: bool, reason: str = "") -> dict[str, Any]:
        """Lock or unlock the trading desk (operator restart required when locked)."""
        status = "LOCKED" if locked else "WATCHING"
        state = self.update_state(desk_locked=locked, lock_reason=reason, system_status=status)
        self.append_audit_event(
            {
                "agent": "RISK" if locked else "OPERATOR",
                "stage": "DESK_LOCK" if locked else "DESK_UNLOCK",
                "decision": "LOCKED" if locked else "UNLOCKED",
                "reason": reason or "Operator status change",
            }
        )
        return state

    def write_timestamped_record(self, folder: str, symbol: str, payload: dict[str, Any]) -> Path:
        """Write an immutable timestamped JSON artifact into the requested workspace folder."""
        if folder not in WORKSPACE_FOLDERS:
            raise ValueError(f"Unsupported workspace folder '{folder}'")
        self.ensure_structure()

        now = datetime.datetime.now(datetime.timezone.utc)
        stamp = now.strftime("%Y%m%dT%H%M%S_%fZ")
        safe_symbol = re.sub(r"[^A-Za-z0-9_-]", "", symbol.upper()) or "DESK"
        file_path = self.root / folder / f"{stamp}_{safe_symbol}.json"

        sanitized = _sanitize_for_workspace(
            {
                "recorded_at_utc": now.isoformat(),
                **payload,
            }
        )
        # Never overwrite an existing timestamped record
        while file_path.exists():
            now = datetime.datetime.now(datetime.timezone.utc)
            file_path = self.root / folder / f"{now.strftime('%Y%m%dT%H%M%S_%fZ')}_{safe_symbol}.json"

        file_path.write_text(json.dumps(sanitized, indent=2, default=str), encoding="utf-8")
        return file_path

    def append_audit_event(self, event: dict[str, Any]) -> Path:
        """Append an immutable decision record to today's AUDIT_LOG JSONL file."""
        self.ensure_structure()
        now = datetime.datetime.now(datetime.timezone.utc)
        audit_file = self.root / "AUDIT_LOG" / f"audit_{now.strftime('%Y-%m-%d')}.jsonl"

        entry = _sanitize_for_workspace(
            {
                "timestamp_utc": now.isoformat(),
                **event,
            }
        )
        with audit_file.open("a", encoding="utf-8") as fh:
            fh.write(json.dumps(entry, default=str) + "\n")
        return audit_file

    def read_recent_audit_events(self, limit: int = 25) -> list[dict[str, Any]]:
        """Read the most recent append-only audit log records."""
        self.ensure_structure()
        audit_files = sorted((self.root / "AUDIT_LOG").glob("audit_*.jsonl"), reverse=True)
        events: list[dict[str, Any]] = []
        for path in audit_files:
            try:
                lines = path.read_text(encoding="utf-8").splitlines()
                for line in reversed(lines):
                    if not line.strip():
                        continue
                    events.append(json.loads(line))
                    if len(events) >= limit:
                        return events
            except Exception as exc:
                logger.warning("Failed reading audit log %s: %s", path.name, exc)
        return events

    def write_daily_report(self) -> Path:
        """Write a timestamped summary snapshot into DAILY_REPORTS."""
        summary = self.get_dashboard_summary()
        return self.write_timestamped_record("DAILY_REPORTS", "SUMMARY", summary)

    def get_dashboard_summary(self) -> dict[str, Any]:
        """Return Chief-of-Staff startup & live dashboard metrics."""
        state = self._read_state()
        folder_counts = {
            folder: len(list((self.root / folder).glob("*")))
            for folder in WORKSPACE_FOLDERS
        }
        daily_limit = float(state.get("daily_loss_limit_usd", 250.0))
        daily_pnl = float(state.get("daily_pnl_usd", 0.0))
        remaining_risk = max(0.0, round(daily_limit + min(0.0, daily_pnl), 2))

        return {
            "active_candidates": int(state.get("active_candidates", 0)),
            "challenged": int(state.get("challenged_count", 0)),
            "rejected": int(state.get("rejected_count", 0)),
            "awaiting_approval": int(state.get("awaiting_approval_count", 0)),
            "open_positions": int(state.get("open_positions_count", 0)),
            "daily_pnl": round(daily_pnl, 2),
            "remaining_risk": remaining_risk,
            "daily_loss_limit_usd": daily_limit,
            "system_status": state.get("system_status", "WATCHING"),
            "desk_locked": bool(state.get("desk_locked", False)),
            "lock_reason": str(state.get("lock_reason", "")),
            "last_cycle_utc": state.get("last_cycle_utc"),
            "llm_config": {
                "routing_mode": state.get("llm_routing_mode", "auto"),
                "provider": state.get("llm_provider", "groq"),
                "endpoint": state.get("llm_endpoint", "https://api.groq.com/openai/v1"),
                "model": state.get("llm_model", "GPT-OSS-20B"),
                "heretic_mode": state.get("heretic_mode", "skeptic_only"),
                "heretic_model": state.get("heretic_model"),
                "discovered_local_llms": state.get("discovered_local_llms", []),
                "last_llm_scan_utc": state.get("last_llm_scan_utc"),
            },
            "folder_counts": folder_counts,
            "recent_audit_events": self.read_recent_audit_events(limit=20),
        }


def connect_mt5(mt5_path: str) -> bool:
    """Connect to MetaTrader 5 using the provided terminal executable path.

    Args:
        mt5_path: Path to terminal64.exe or terminal.exe.

    Returns:
        bool: True if initialization was successful, False otherwise.
    """
    if not mt5_path:
        logger.error("MT5_PATH is empty or not provided.")
        return False

    try:
        terminal_info = mt5.terminal_info()
        if terminal_info is not None and terminal_info.connected:
            logger.info("MT5 is already initialized and connected.")
            return True

        logger.info("Initializing MetaTrader 5...")
        initialized = mt5.initialize(path=mt5_path)
        if not initialized:
            error_code, error_msg = mt5.last_error()
            logger.error("Failed to initialize MT5. Error code: %s, message: %s", error_code, error_msg)
            return False

        logger.info("MetaTrader 5 initialized successfully.")
        return True
    except Exception as exc:
        logger.error("Unexpected error during MT5 initialization: %s", exc)
        return False


def get_candles(symbol: str, mt5_path: str | None = None) -> tuple[pd.DataFrame | None, pd.DataFrame | None]:
    """Fetch the latest 100 completed candles for 15-minute (M15) and 1-hour (H1) timeframes.

    Excludes the currently forming candle (position 0) and retrieves completed candles (pos 1 to 100).

    Args:
        symbol: Trading symbol (e.g., 'EURUSD', 'XAUUSD').
        mt5_path: Optional path to initialize MT5 if not active.

    Returns:
        tuple[pd.DataFrame | None, pd.DataFrame | None]: (df_15m, df_1h) with timestamps converted.
    """
    try:
        if mt5.terminal_info() is None:
            if mt5_path:
                if not connect_mt5(mt5_path):
                    return None, None
            else:
                logger.error("MT5 is not initialized and no path provided.")
                return None, None

        if not mt5.symbol_select(symbol, True):
            error_code, error_msg = mt5.last_error()
            logger.error("Failed to select symbol '%s' in MT5. Error: [%s] %s", symbol, error_code, error_msg)
            return None, None

        def _fetch_timeframe_candles(timeframe: int, tf_name: str) -> pd.DataFrame | None:
            rates = mt5.copy_rates_from_pos(symbol, timeframe, 1, 100)
            if rates is None or len(rates) == 0:
                error_code, error_msg = mt5.last_error()
                logger.warning(
                    "No candle data returned for %s (%s). Error: [%s] %s",
                    symbol,
                    tf_name,
                    error_code,
                    error_msg,
                )
                return None

            df = pd.DataFrame(rates)
            if "time" not in df.columns or df.empty:
                logger.warning("Empty or invalid DataFrame structure for %s (%s)", symbol, tf_name)
                return None

            df["time"] = pd.to_datetime(df["time"], unit="s", utc=True)
            return df

        df_15m = _fetch_timeframe_candles(mt5.TIMEFRAME_M15, "15M")
        df_1h = _fetch_timeframe_candles(mt5.TIMEFRAME_H1, "1H")
        return df_15m, df_1h

    except Exception as exc:
        logger.error("Exception fetching candles for symbol '%s': %s", symbol, exc)
        return None, None


def get_symbol_market_snapshot(symbol: str, mt5_path: str | None = None) -> dict[str, Any]:
    """Capture real-time spread, liquidity, tick freshness, and account risk context from MT5."""
    snapshot: dict[str, Any] = {
        "symbol": symbol,
        "available": False,
        "bid": 0.0,
        "ask": 0.0,
        "spread_points": 0,
        "digits": 5,
        "point": 0.00001,
        "volume_min": 0.01,
        "volume_max": 100.0,
        "volume_step": 0.01,
        "tick_age_seconds": None,
        "account_balance": 0.0,
        "account_equity": 0.0,
        "open_positions_count": 0,
        "error": None,
    }

    try:
        if mt5.terminal_info() is None:
            if not (mt5_path and connect_mt5(mt5_path)):
                snapshot["error"] = "MT5 terminal is not connected."
                return snapshot

        if not mt5.symbol_select(symbol, True):
            code, msg = mt5.last_error()
            snapshot["error"] = f"Symbol select failed ([{code}] {msg})."
            return snapshot

        info = mt5.symbol_info(symbol)
        tick = mt5.symbol_info_tick(symbol)
        if info is None or tick is None:
            snapshot["error"] = "Missing symbol_info or live tick."
            return snapshot

        now_ts = datetime.datetime.now(datetime.timezone.utc).timestamp()
        tick_age = max(0.0, now_ts - float(tick.time)) if tick.time else None

        account = mt5.account_info()
        positions = mt5.positions_get()

        snapshot.update(
            {
                "available": True,
                "bid": float(tick.bid),
                "ask": float(tick.ask),
                "spread_points": int(getattr(info, "spread", 0)),
                "digits": int(getattr(info, "digits", 5)),
                "point": float(getattr(info, "point", 0.00001)),
                "volume_min": float(getattr(info, "volume_min", 0.01)),
                "volume_max": float(getattr(info, "volume_max", 100.0)),
                "volume_step": float(getattr(info, "volume_step", 0.01)),
                "tick_age_seconds": round(tick_age, 1) if tick_age is not None else None,
                "account_balance": float(account.balance) if account else 0.0,
                "account_equity": float(account.equity) if account else 0.0,
                "open_positions_count": len(positions) if positions is not None else 0,
            }
        )
        return snapshot

    except Exception as exc:
        snapshot["error"] = str(exc)
        return snapshot


def get_economic_news() -> list[dict[str, Any]]:
    """Fetch and parse real XML/RSS economic calendar news.

    Retrieves high-impact economic events scheduled for today.

    Returns:
        list[dict[str, Any]]: List of upcoming high-impact economic events.
    """
    logger.info("Fetching real-time economic calendar XML feed...")
    headers = {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
    }

    try:
        response = requests.get(
            ECONOMIC_CALENDAR_XML_URL,
            headers=headers,
            timeout=REQUEST_TIMEOUT_SECONDS,
        )
        response.raise_for_status()

        events: list[dict[str, Any]] = []
        today_date = datetime.datetime.now(datetime.timezone.utc).date()

        try:
            root = ET.fromstring(response.content)
            for event in root.findall("event"):
                title_node = event.find("title")
                country_node = event.find("country")
                date_node = event.find("date")
                time_node = event.find("time")
                impact_node = event.find("impact")
                forecast_node = event.find("forecast")
                previous_node = event.find("previous")

                impact = (impact_node.text or "").strip() if impact_node is not None else ""
                if impact.lower() != "high":
                    continue

                event_date_str = (date_node.text or "").strip() if date_node is not None else ""
                event_time_str = (time_node.text or "").strip() if time_node is not None else ""
                event_title = (title_node.text or "").strip() if title_node is not None else ""
                country = (country_node.text or "").strip() if country_node is not None else ""
                forecast = (forecast_node.text or "").strip() if forecast_node is not None else ""
                previous = (previous_node.text or "").strip() if previous_node is not None else ""

                is_today = False
                if event_date_str:
                    for fmt in ("%m-%d-%Y", "%Y-%m-%d", "%b %d, %Y"):
                        try:
                            parsed_date = datetime.datetime.strptime(event_date_str, fmt).date()
                            if parsed_date == today_date:
                                is_today = True
                                break
                        except ValueError:
                            continue

                if not is_today and today_date.strftime("%m-%d-%Y") in event_date_str:
                    is_today = True

                if is_today or not event_date_str:
                    events.append(
                        {
                            "title": event_title,
                            "country": country,
                            "date": event_date_str,
                            "time": event_time_str,
                            "impact": impact,
                            "forecast": forecast,
                            "previous": previous,
                            "source": "ForexFactory XML",
                        }
                    )
        except ET.ParseError:
            # Fallback to RSS parsing via feedparser if XML feed shifts to RSS/Atom
            parsed_feed = feedparser.parse(response.content)
            for entry in parsed_feed.entries[:25]:
                title = str(getattr(entry, "title", "")).strip()
                summary = str(getattr(entry, "summary", "")).strip()
                if "high" in title.lower() or "high" in summary.lower():
                    events.append(
                        {
                            "title": title,
                            "country": "GLOBAL",
                            "date": today_date.isoformat(),
                            "time": str(getattr(entry, "published", "TBD")),
                            "impact": "High",
                            "forecast": "",
                            "previous": "",
                            "source": "RSS Feed",
                        }
                    )

        logger.info("Retrieved %d high-impact events for today.", len(events))
        return events

    except requests.RequestException as req_err:
        logger.warning("Network failure while fetching economic calendar: %s", req_err)
        return []
    except Exception as exc:
        logger.warning("Unexpected error fetching economic news: %s", exc)
        return []
