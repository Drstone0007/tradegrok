"""MT5 Trade Execution & Strict Ticket Verification Module.

Implements Agent 5 (EXECUTOR) rules:
- Accepts only complete trade tickets cleared by SCOUT, ANALYST, SKEPTIC, and RISK.
- Never changes asset, direction, size, stop, thesis, or exit plan.
- Never retries a failed order indefinitely.
- Persists execution results to POSITIONS and append-only AUDIT_LOG.
"""

from __future__ import annotations

import logging
import math
import os
from typing import Any

import MetaTrader5 as mt5

from data import TradingDeskWorkspace

logger = logging.getLogger(__name__)

REQUIRED_TICKET_FIELDS = (
    "asset",
    "direction",
    "position_size",
    "entry_condition",
    "stop",
    "exit_plan",
    "max_loss",
    "approval_status",
)


def _ensure_mt5_connected(mt5_path: str | None = None) -> bool:
    """Ensure MetaTrader 5 terminal is connected, initializing if necessary."""
    try:
        terminal = mt5.terminal_info()
        if terminal is not None and terminal.connected:
            return True

        path = mt5_path or os.getenv("MT5_PATH", "")
        if not path:
            logger.error("MT5_PATH not provided or set in environment.")
            return False

        logger.info("Initializing MT5 for trade execution...")
        if not mt5.initialize(path=path):
            error_code, error_msg = mt5.last_error()
            logger.error("MT5 initialization failed in execution module: [%s] %s", error_code, error_msg)
            return False

        return True
    except Exception as exc:
        logger.error("Unexpected error ensuring MT5 connection: %s", exc)
        return False


def _normalize_lot(symbol_info: Any, lot_size: float) -> float:
    """Normalize lot size according to symbol volume limits and step."""
    vol_min = symbol_info.volume_min or 0.01
    vol_max = symbol_info.volume_max or 100.0
    vol_step = symbol_info.volume_step or 0.01

    clamped = max(vol_min, min(vol_max, float(lot_size)))
    steps = round((clamped - vol_min) / vol_step)
    normalized = vol_min + steps * vol_step

    step_decimals = max(0, -int(math.floor(math.log10(vol_step)))) if vol_step > 0 else 2
    return round(normalized, step_decimals)


def _get_filling_mode(symbol_info: Any) -> int:
    """Determine the supported filling mode for the symbol."""
    filling_mode = getattr(symbol_info, "filling_mode", 0)
    if filling_mode & 2:
        return mt5.ORDER_FILLING_IOC
    if filling_mode & 1:
        return mt5.ORDER_FILLING_FOK
    return mt5.ORDER_FILLING_RETURN


def execute_trade(
    symbol: str,
    action: str,
    sl: float,
    tp: float,
    lot_size: float = 0.01,
) -> str:
    """Execute a market order in MetaTrader 5.

    Args:
        symbol: Trading symbol (e.g. 'EURUSD', 'XAUUSD').
        action: Trade direction ('BUY' or 'SELL').
        sl: Stop Loss price level.
        tp: Take Profit price level.
        lot_size: Requested lot volume (default: 0.01).

    Returns:
        str: 'Trade Executed Successfully.' on confirmation or a detailed failure description.
    """
    mt5_path = os.getenv("MT5_PATH", "")
    if not _ensure_mt5_connected(mt5_path):
        error_code, error_msg = mt5.last_error()
        return f"Trade failed: MT5 not connected or initialization failed ([{error_code}] {error_msg})."

    norm_action = str(action).upper().strip()
    if norm_action not in ("BUY", "SELL"):
        return f"Trade failed: Invalid action '{action}'. Must be BUY or SELL."

    try:
        if not mt5.symbol_select(symbol, True):
            error_code, error_msg = mt5.last_error()
            return f"Trade failed: Could not select symbol '{symbol}' in MT5 ([{error_code}] {error_msg})."

        symbol_info = mt5.symbol_info(symbol)
        if symbol_info is None:
            return f"Trade failed: Symbol info for '{symbol}' not found in MT5."

        if not symbol_info.visible:
            if not mt5.symbol_select(symbol, True):
                return f"Trade failed: Symbol '{symbol}' is not visible."

        tick = mt5.symbol_info_tick(symbol)
        if tick is None:
            return f"Trade failed: No live tick available for symbol '{symbol}'."

        digits = symbol_info.digits
        if norm_action == "BUY":
            price = tick.ask
            order_type = mt5.ORDER_TYPE_BUY
        else:
            price = tick.bid
            order_type = mt5.ORDER_TYPE_SELL

        if price <= 0:
            return f"Trade failed: Invalid price ({price}) obtained for {symbol}."

        norm_lot = _normalize_lot(symbol_info, lot_size)
        norm_price = round(price, digits)
        norm_sl = round(sl, digits) if sl > 0 else 0.0
        norm_tp = round(tp, digits) if tp > 0 else 0.0
        filling_mode = _get_filling_mode(symbol_info)

        request = {
            "action": mt5.TRADE_ACTION_DEAL,
            "symbol": symbol,
            "volume": float(norm_lot),
            "type": order_type,
            "price": float(norm_price),
            "sl": float(norm_sl),
            "tp": float(norm_tp),
            "deviation": 20,
            "magic": 123456,
            "comment": "6-Agent Chief-of-Staff Desk",
            "type_time": mt5.ORDER_TIME_GTC,
            "type_filling": filling_mode,
        }

        logger.info(
            "Submitting %s order for %s: lot=%.2f, price=%.5f, sl=%.5f, tp=%.5f",
            norm_action,
            symbol,
            norm_lot,
            norm_price,
            norm_sl,
            norm_tp,
        )

        result = mt5.order_send(request)
        if result is None:
            error_code, error_msg = mt5.last_error()
            return f"Trade failed: order_send returned None. Error: [{error_code}] {error_msg}"

        if result.retcode == mt5.TRADE_RETCODE_DONE:
            logger.info("Order executed successfully! Deal ticket: %s", result.deal)
            return "Trade Executed Successfully."

        # Bounded single-pass filling mode fallback (never retries indefinitely)
        if result.retcode == 10030:
            for fill in (mt5.ORDER_FILLING_IOC, mt5.ORDER_FILLING_RETURN, mt5.ORDER_FILLING_FOK):
                if fill != filling_mode:
                    request["type_filling"] = fill
                    retry_result = mt5.order_send(request)
                    if retry_result is not None and retry_result.retcode == mt5.TRADE_RETCODE_DONE:
                        logger.info("Order executed with fallback filling mode %s. Deal: %s", fill, retry_result.deal)
                        return "Trade Executed Successfully."

        error_message = (
            f"Trade failed: Order rejected by MT5 (Retcode {result.retcode}: {result.comment})"
        )
        logger.warning(error_message)
        return error_message

    except Exception as exc:
        logger.error("Exception during order execution for %s: %s", symbol, exc)
        return f"Trade failed due to unexpected exception: {exc}"


def execute_verified_ticket(ticket: dict[str, Any], workspace: TradingDeskWorkspace) -> str:
    """Agent 5 (EXECUTOR): Strictly verify 8 ticket fields and operator approval before executing."""
    locked, lock_reason = workspace.is_desk_locked()
    if locked:
        msg = f"Execution blocked: Desk is LOCKED by RISK ({lock_reason})."
        workspace.append_audit_event({"agent": "EXECUTOR", "decision": "BLOCKED", "reason": msg})
        return msg

    missing_fields = [f for f in REQUIRED_TICKET_FIELDS if f not in ticket or ticket[f] in (None, "")]
    if missing_fields:
        msg = f"Ticket returned to RISK: missing required fields {missing_fields}."
        workspace.append_audit_event({"agent": "EXECUTOR", "decision": "RETURNED_TO_RISK", "reason": msg})
        return msg

    if ticket.get("approval_status") != "APPROVED":
        msg = "Execution blocked: explicit operator approval missing."
        workspace.append_audit_event({"agent": "EXECUTOR", "decision": "BLOCKED", "reason": msg})
        return msg

    cleared_by = set(ticket.get("cleared_by", []))
    if not {"SCOUT", "ANALYST", "SKEPTIC", "RISK"}.issubset(cleared_by):
        msg = "Ticket returned to RISK: incomplete upstream agent clearances."
        workspace.append_audit_event({"agent": "EXECUTOR", "decision": "RETURNED_TO_RISK", "reason": msg})
        return msg

    symbol = str(ticket["asset"])
    action = str(ticket["direction"])
    sl = float(ticket["stop"])
    tp = float(ticket.get("take_profit", 0.0))
    lot_size = float(ticket["position_size"])

    result = execute_trade(symbol=symbol, action=action, sl=sl, tp=tp, lot_size=lot_size)

    if result == "Trade Executed Successfully.":
        workspace.write_timestamped_record("POSITIONS", symbol, {**ticket, "execution_result": result})
        summary = workspace.get_dashboard_summary()
        workspace.update_state(
            open_positions_count=summary["open_positions"] + 1,
            awaiting_approval_count=0,
            system_status="POSITION_OPEN",
        )
        workspace.append_audit_event(
            {
                "agent": "LOGGER",
                "symbol": symbol,
                "stage": "EXECUTED",
                "decision": "FILLED",
                "lot_size": lot_size,
                "direction": action,
                "result": result,
            }
        )
    else:
        workspace.update_state(awaiting_approval_count=0, system_status="WATCHING")
        workspace.append_audit_event(
            {
                "agent": "LOGGER",
                "symbol": symbol,
                "stage": "EXECUTION_FAILED",
                "decision": "FAILED",
                "result": result,
            }
        )

    return result
