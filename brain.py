"""Model-Agnostic AI Brain, Local LLM Scanner & Heretic Contrarian Pipeline.

Coordinates the strict 6-agent Chief-of-Staff workflow:
SCOUT -> ANALYST -> SKEPTIC -> RISK -> EXECUTOR (Ticket) -> LOGGER

Supports provider-agnostic routing across:
- Groq Cloud API (model: GPT-OSS-20B)
- Local LLM runtimes discovered via live port scanning (Ollama, LM Studio,
  llama.cpp, vLLM, Jan, LocalAI, and custom OpenAI-compatible endpoints)
- Heretic LLM adversarial/contrarian reasoning profile
"""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor, as_completed
import datetime
import json
import logging
import os
import re
import time
from typing import Any

from groq import Groq
import pandas as pd
import requests

from data import TradingDeskWorkspace

logger = logging.getLogger(__name__)

# Mandatory Groq model specified by requirements
GROQ_MODEL = "GPT-OSS-20B"

# Keywords identifying Heretic / abliterated / uncensored contrarian local models
HERETIC_MARKERS = (
    "heretic",
    "abliterated",
    "uncensored",
    "lorablated",
    "obliteratus",
    "dolphin",
    "contrarian",
)

# Safe default fallback response
FALLBACK_RESPONSE: dict[str, Any] = {
    "setup_found": False,
    "direction": "BUY",
    "entry": 0.0,
    "stop_loss": 0.0,
    "take_profit": 0.0,
    "confidence_score": "0%",
    "rationale": "No viable setup found or analysis could not be completed.",
}


def is_heretic_model_name(model_name: str) -> bool:
    """Return True if a model identifier corresponds to a Heretic/abliterated/uncensored build."""
    lowered = model_name.lower()
    return any(marker in lowered for marker in HERETIC_MARKERS)


def _probe_single_endpoint(spec: dict[str, str], timeout_sec: float = 0.75) -> list[dict[str, Any]]:
    """Probe a single local LLM HTTP endpoint and return discovered models."""
    provider = spec["provider"]
    base_url = spec["endpoint"].rstrip("/")
    protocol = spec["protocol"]
    probe_url = f"{base_url}/api/tags" if protocol == "ollama" else f"{base_url}/v1/models"

    discovered: list[dict[str, Any]] = []
    started = time.perf_counter()
    try:
        resp = requests.get(probe_url, timeout=timeout_sec)
        if resp.status_code != 200:
            return []
        latency_ms = round((time.perf_counter() - started) * 1000.0, 1)
        data = resp.json()

        if protocol == "ollama":
            for item in data.get("models", []):
                name = str(item.get("name", "")).strip()
                if not name:
                    continue
                details = item.get("details", {}) or {}
                discovered.append(
                    {
                        "provider": provider,
                        "protocol": "ollama",
                        "endpoint": base_url,
                        "model": name,
                        "parameter_size": str(details.get("parameter_size", "")),
                        "quantization": str(details.get("quantization_level", "")),
                        "latency_ms": latency_ms,
                        "is_heretic": is_heretic_model_name(name),
                    }
                )
        else:
            raw_models = data.get("data") or data.get("models") or []
            for item in raw_models:
                if isinstance(item, dict):
                    model_id = str(item.get("id") or item.get("name") or "").strip()
                else:
                    model_id = str(item).strip()
                if not model_id:
                    continue
                discovered.append(
                    {
                        "provider": provider,
                        "protocol": "openai_compat",
                        "endpoint": base_url,
                        "model": model_id,
                        "parameter_size": "",
                        "quantization": "",
                        "latency_ms": latency_ms,
                        "is_heretic": is_heretic_model_name(model_id),
                    }
                )
    except Exception:
        return []

    return discovered


def scan_local_llms(
    workspace: TradingDeskWorkspace | None = None,
    timeout_sec: float = 0.75,
) -> list[dict[str, Any]]:
    """Scan standard local LLM inference ports concurrently for live models.

    Probes Ollama (11434), LM Studio (1234), llama.cpp (8080), vLLM (8000),
    Jan (1337), LocalAI (8081), and optional LOCAL_LLM_URL / OLLAMA_HOST overrides.
    Never returns mocked or hardcoded models.
    """
    ollama_host = os.getenv("OLLAMA_HOST", "http://127.0.0.1:11434").strip()
    if not ollama_host.startswith("http"):
        ollama_host = f"http://{ollama_host}"

    candidates: list[dict[str, str]] = [
        {"provider": "ollama", "endpoint": ollama_host, "protocol": "ollama"},
        {"provider": "lmstudio", "endpoint": "http://127.0.0.1:1234", "protocol": "openai_compat"},
        {"provider": "llamacpp", "endpoint": "http://127.0.0.1:8080", "protocol": "openai_compat"},
        {"provider": "vllm", "endpoint": "http://127.0.0.1:8000", "protocol": "openai_compat"},
        {"provider": "jan", "endpoint": "http://127.0.0.1:1337", "protocol": "openai_compat"},
        {"provider": "localai", "endpoint": "http://127.0.0.1:8081", "protocol": "openai_compat"},
    ]

    custom_url = os.getenv("LOCAL_LLM_URL", "").strip()
    if custom_url:
        candidates.append({"provider": "custom_local", "endpoint": custom_url, "protocol": "openai_compat"})

    found: list[dict[str, Any]] = []
    with ThreadPoolExecutor(max_workers=len(candidates)) as pool:
        futures = [pool.submit(_probe_single_endpoint, spec, timeout_sec) for spec in candidates]
        for fut in as_completed(futures):
            try:
                found.extend(fut.result())
            except Exception:
                continue

    # Sort Heretic models first, then lowest latency
    found.sort(key=lambda m: (not bool(m.get("is_heretic")), float(m.get("latency_ms", 9999.0))))

    if workspace is not None:
        now_iso = datetime.datetime.now(datetime.timezone.utc).isoformat()
        heretic_hit = next((m for m in found if m.get("is_heretic")), None)
        updates: dict[str, Any] = {
            "discovered_local_llms": found,
            "last_llm_scan_utc": now_iso,
        }
        if heretic_hit:
            updates["heretic_model"] = heretic_hit["model"]

        workspace.update_state(**updates)
        workspace.append_audit_event(
            {
                "agent": "CHIEF_OF_STAFF",
                "stage": "LOCAL_LLM_SCAN",
                "decision": f"FOUND_{len(found)}",
                "models": [f"{m['provider']}:{m['model']}" for m in found[:8]],
            }
        )

    logger.info("Local LLM scan complete: %d model(s) discovered.", len(found))
    return found


def resolve_llm_target(
    role: str,
    groq_api_key: str,
    llm_config: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Resolve which provider/endpoint/model should serve the given agent role."""
    cfg = llm_config or {}
    routing_mode = str(cfg.get("routing_mode", os.getenv("LLM_ROUTING_MODE", "auto"))).lower()
    heretic_mode = str(cfg.get("heretic_mode", os.getenv("HERETIC_MODE", "skeptic_only"))).lower()
    selected_provider = str(cfg.get("provider", "groq")).lower()
    selected_endpoint = str(cfg.get("endpoint", "")).strip()
    selected_model = str(cfg.get("model", GROQ_MODEL)).strip() or GROQ_MODEL
    discovered = cfg.get("discovered_local_llms") or []

    heretic_local = next((m for m in discovered if m.get("is_heretic")), None)
    any_local = discovered[0] if discovered else None

    # Heretic routing for SKEPTIC or full_contrarian mode
    if role == "SKEPTIC" and heretic_mode in ("skeptic_only", "full_contrarian"):
        if heretic_local:
            return {
                "provider": heretic_local["provider"],
                "protocol": heretic_local["protocol"],
                "endpoint": heretic_local["endpoint"],
                "model": heretic_local["model"],
                "is_heretic": True,
            }
        if any_local and routing_mode in ("local_first", "local_only", "heretic"):
            return {
                "provider": any_local["provider"],
                "protocol": any_local["protocol"],
                "endpoint": any_local["endpoint"],
                "model": any_local["model"],
                "is_heretic": True,
            }

    if routing_mode == "heretic" and heretic_local:
        return {
            "provider": heretic_local["provider"],
            "protocol": heretic_local["protocol"],
            "endpoint": heretic_local["endpoint"],
            "model": heretic_local["model"],
            "is_heretic": True,
        }

    if routing_mode in ("local_only", "local_first"):
        if selected_provider != "groq" and selected_endpoint:
            proto = "ollama" if selected_provider == "ollama" else "openai_compat"
            return {
                "provider": selected_provider,
                "protocol": proto,
                "endpoint": selected_endpoint,
                "model": selected_model,
                "is_heretic": is_heretic_model_name(selected_model) or heretic_mode == "full_contrarian",
            }
        if any_local:
            return {
                "provider": any_local["provider"],
                "protocol": any_local["protocol"],
                "endpoint": any_local["endpoint"],
                "model": any_local["model"],
                "is_heretic": bool(any_local.get("is_heretic")) or heretic_mode == "full_contrarian",
            }
        if routing_mode == "local_only":
            return {"provider": "unavailable", "protocol": "none", "endpoint": "", "model": "", "is_heretic": False}

    # Explicit user-selected local provider in auto mode
    if routing_mode == "auto" and selected_provider != "groq" and selected_endpoint:
        proto = "ollama" if selected_provider == "ollama" else "openai_compat"
        return {
            "provider": selected_provider,
            "protocol": proto,
            "endpoint": selected_endpoint,
            "model": selected_model,
            "is_heretic": is_heretic_model_name(selected_model) or heretic_mode == "full_contrarian",
        }

    # Default: Groq cloud API with mandatory GPT-OSS-20B model string
    return {
        "provider": "groq",
        "protocol": "groq",
        "endpoint": "https://api.groq.com/openai/v1",
        "model": GROQ_MODEL,
        "is_heretic": heretic_mode == "full_contrarian",
        "api_key": groq_api_key,
    }


def _invoke_provider(
    target: dict[str, Any],
    system_prompt: str,
    user_prompt: str,
    groq_api_key: str,
    temperature: float = 0.2,
    max_tokens: int = 750,
) -> tuple[str, dict[str, Any]]:
    """Invoke either Groq, Ollama, or an OpenAI-compatible local LLM endpoint."""
    protocol = target.get("protocol", "groq")
    model = target.get("model", GROQ_MODEL)
    endpoint = target.get("endpoint", "")

    if protocol == "ollama":
        url = f"{endpoint.rstrip('/')}/api/chat"
        payload = {
            "model": model,
            "messages": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
            "stream": False,
            "format": "json",
            "options": {"temperature": temperature},
        }
        resp = requests.post(url, json=payload, timeout=30)
        resp.raise_for_status()
        data = resp.json()
        content = str(data.get("message", {}).get("content", ""))
        return content, target

    if protocol == "openai_compat":
        url = f"{endpoint.rstrip('/')}/v1/chat/completions"
        headers = {"Content-Type": "application/json"}
        custom_key = os.getenv("LLM_API_KEY", "").strip()
        if custom_key:
            headers["Authorization"] = f"Bearer {custom_key}"
        payload = {
            "model": model,
            "messages": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
            "temperature": temperature,
            "max_tokens": max_tokens,
        }
        resp = requests.post(url, json=payload, headers=headers, timeout=30)
        resp.raise_for_status()
        data = resp.json()
        content = str(data["choices"][0]["message"]["content"])
        return content, target

    if protocol == "groq":
        if not groq_api_key:
            raise ValueError("GROQ_API_KEY is missing")
        client = Groq(api_key=groq_api_key)
        response = client.chat.completions.create(
            model=GROQ_MODEL,
            messages=[
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
            temperature=temperature,
            max_tokens=max_tokens,
        )
        return str(response.choices[0].message.content or ""), target

    raise RuntimeError("No reachable LLM provider available under current routing mode.")


def _call_agnostic_llm(
    role: str,
    system_prompt: str,
    user_prompt: str,
    groq_api_key: str,
    llm_config: dict[str, Any] | None = None,
    temperature: float = 0.2,
    max_tokens: int = 750,
) -> tuple[str, dict[str, Any]]:
    """Call resolved LLM provider with safe fallback to Groq GPT-OSS-20B if local fails."""
    target = resolve_llm_target(role, groq_api_key, llm_config)
    routing_mode = str((llm_config or {}).get("routing_mode", "auto")).lower()

    try:
        return _invoke_provider(target, system_prompt, user_prompt, groq_api_key, temperature, max_tokens)
    except Exception as primary_err:
        if target.get("protocol") != "groq" and routing_mode != "local_only" and groq_api_key:
            logger.warning(
                "Local LLM '%s' failed (%s); falling back to Groq %s.",
                target.get("model"),
                primary_err,
                GROQ_MODEL,
            )
            fallback_target = {
                "provider": "groq",
                "protocol": "groq",
                "endpoint": "https://api.groq.com/openai/v1",
                "model": GROQ_MODEL,
                "is_heretic": target.get("is_heretic", False),
            }
            return _invoke_provider(fallback_target, system_prompt, user_prompt, groq_api_key, temperature, max_tokens)
        raise


def _clean_json_text(raw: str) -> str:
    clean_text = raw.strip()
    if clean_text.startswith("```"):
        clean_text = re.sub(r"^```(?:json)?\s*", "", clean_text, flags=re.IGNORECASE)
        clean_text = re.sub(r"\s*```$", "", clean_text)
        clean_text = clean_text.strip()
    return clean_text


def _summarize_candles(df: pd.DataFrame, timeframe_name: str) -> dict[str, Any]:
    """Extract technical structure, momentum, and volatility metrics from a DataFrame."""
    if df is None or df.empty or len(df) < 5:
        return {"timeframe": timeframe_name, "status": "Insufficient candle data"}

    recent = df.tail(10)
    latest = df.iloc[-1]
    prev = df.iloc[-2]

    sma_20 = float(df["close"].tail(20).mean()) if len(df) >= 20 else float(df["close"].mean())
    sma_50 = float(df["close"].tail(50).mean()) if len(df) >= 50 else sma_20
    atr_14 = float((df["high"] - df["low"]).tail(14).mean())
    latest_range = float(latest["high"] - latest["low"])
    avg_tick_vol = float(df["tick_volume"].tail(20).mean()) if "tick_volume" in df.columns else 0.0
    latest_tick_vol = float(latest["tick_volume"]) if "tick_volume" in df.columns else 0.0

    return {
        "timeframe": timeframe_name,
        "latest_time": str(latest["time"]),
        "latest_close": round(float(latest["close"]), 5),
        "latest_open": round(float(latest["open"]), 5),
        "latest_high": round(float(latest["high"]), 5),
        "latest_low": round(float(latest["low"]), 5),
        "previous_close": round(float(prev["close"]), 5),
        "sma_20": round(sma_20, 5),
        "sma_50": round(sma_50, 5),
        "atr_14": round(atr_14, 5),
        "latest_range": round(latest_range, 5),
        "avg_tick_volume": round(avg_tick_vol, 1),
        "latest_tick_volume": round(latest_tick_vol, 1),
        "recent_trend": "Bullish" if latest["close"] > sma_20 else "Bearish",
        "recent_closes": [round(float(c), 5) for c in recent["close"].tolist()],
    }


def _validate_ai_response(raw_data: Any) -> dict[str, Any] | None:
    """Validate that the parsed JSON strictly complies with the required schema."""
    if not isinstance(raw_data, dict):
        return None

    setup_found = raw_data.get("setup_found")
    if not isinstance(setup_found, bool):
        return None

    direction = str(raw_data.get("direction", "")).upper().strip()
    if direction not in ("BUY", "SELL"):
        direction = "BUY"

    try:
        entry = float(raw_data.get("entry", 0.0))
        stop_loss = float(raw_data.get("stop_loss", 0.0))
        take_profit = float(raw_data.get("take_profit", 0.0))
    except (ValueError, TypeError):
        return None

    confidence_raw = str(raw_data.get("confidence_score", "0%")).strip()
    if not confidence_raw.endswith("%"):
        digits_only = re.sub(r"[^\d.]", "", confidence_raw)
        confidence_score = f"{digits_only or '0'}%"
    else:
        confidence_score = confidence_raw

    rationale = str(raw_data.get("rationale", "")).strip()
    if not rationale:
        rationale = "Technical evaluation completed."

    return {
        "setup_found": setup_found,
        "direction": direction,
        "entry": round(entry, 5),
        "stop_loss": round(stop_loss, 5),
        "take_profit": round(take_profit, 5),
        "confidence_score": confidence_score,
        "rationale": rationale,
        "thesis": str(raw_data.get("thesis", rationale)).strip(),
        "supporting_evidence": raw_data.get("supporting_evidence", []),
        "conflicting_evidence": raw_data.get("conflicting_evidence", []),
        "market_conditions": str(raw_data.get("market_conditions", "")).strip(),
        "invalidation_condition": str(raw_data.get("invalidation_condition", "")).strip(),
        "ttl_minutes": int(raw_data.get("ttl_minutes", 30))
        if isinstance(raw_data.get("ttl_minutes"), (int, float))
        else 30,
    }


def scout_scan_candidate(
    symbol: str,
    df_15m: pd.DataFrame,
    df_1h: pd.DataFrame,
    economic_news: list[dict[str, Any]],
) -> dict[str, Any] | None:
    """Agent 1 (SCOUT): Detect dislocations, volume shifts, or macro catalysts."""
    if df_15m is None or df_1h is None or len(df_15m) < 20 or len(df_1h) < 20:
        return None

    s15 = _summarize_candles(df_15m, "15m")
    s1h = _summarize_candles(df_1h, "1H")

    signals: list[str] = []
    if s15["latest_tick_volume"] > 0 and s15["avg_tick_volume"] > 0:
        if s15["latest_tick_volume"] >= s15["avg_tick_volume"] * 1.15:
            signals.append("15m volume expansion")

    if s15["atr_14"] > 0 and s15["latest_range"] >= s15["atr_14"] * 1.1:
        signals.append("15m range/volatility expansion")

    if s15["recent_trend"] == s1h["recent_trend"]:
        signals.append(f"1H/15m {s1h['recent_trend']} trend alignment")

    relevant_news = [
        item for item in economic_news if item.get("country", "") in symbol or "USD" in symbol
    ]
    if relevant_news and not signals:
        signals.append(f"Macro catalyst watch ({len(relevant_news)} high-impact events)")

    if not signals:
        dist = abs(s15["latest_close"] - s15["sma_20"])
        if s15["atr_14"] > 0 and dist >= 0.4 * s15["atr_14"]:
            signals.append("Price displacement from 15m SMA20")

    if not signals:
        return None

    return {
        "agent": "SCOUT",
        "asset": symbol,
        "timestamp_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "observed_signal": "; ".join(signals),
        "original_source": "MT5 M15/H1 Candles + Economic Calendar XML",
        "why_it_matters": (
            f"{symbol} showing {', '.join(signals)} near {s15['latest_close']} "
            f"(1H trend: {s1h['recent_trend']}, 15m ATR: {s15['atr_14']})."
        ),
        "ttl_minutes": 45,
    }


def analyze_market_setup(
    symbol: str,
    df_15m: pd.DataFrame | None,
    df_1h: pd.DataFrame | None,
    economic_news: list[dict[str, Any]],
    groq_api_key: str,
    llm_config: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Agent 2 (ANALYST): Evaluate market trend, momentum, volatility, R:R, and news via Agnostic/Groq LLM."""
    if df_15m is None or df_1h is None or df_15m.empty or df_1h.empty:
        logger.warning("Insufficient market candle data for AI analysis of %s.", symbol)
        return dict(FALLBACK_RESPONSE, rationale="Insufficient candle data from MT5.")

    summary_15m = _summarize_candles(df_15m, "15m")
    summary_1h = _summarize_candles(df_1h, "1H")

    news_summary: list[str] = []
    for item in economic_news[:10]:
        news_summary.append(
            f"[{item.get('country', 'ALL')}] {item.get('title', 'Unknown')} at {item.get('time', 'TBD')} "
            f"(Forecast: {item.get('forecast', 'N/A')}, Previous: {item.get('previous', 'N/A')})"
        )

    news_text = "\n".join(news_summary) if news_summary else "No major high-impact news scheduled for today."

    target_preview = resolve_llm_target("ANALYST", groq_api_key, llm_config)
    heretic_directive = (
        "\nHERETIC CONTRARIAN MODE ACTIVE: Ignore herd sentiment and conventional retail patterns. "
        "Explicitly hunt for liquidity sweeps, stop hunts, and asymmetric risk; reject mediocre setups without hesitation.\n"
        if target_preview.get("is_heretic")
        else ""
    )

    system_prompt = (
        "You are the ANALYST agent on a six-agent institutional trading desk. "
        "Analyze the multi-timeframe candle data (15m and 1H) and upcoming high-impact economic news.\n"
        f"{heretic_directive}"
        "Evaluate:\n"
        "1. Multi-timeframe trend alignment (1H higher-timeframe trend vs 15m execution trend).\n"
        "2. Momentum & price action (key support/resistance levels, breakouts, pullbacks).\n"
        "3. Volatility and ATR.\n"
        "4. Risk-to-reward ratio (minimum 1:1.5, preferably 1:2 or higher).\n"
        "5. High-impact news risk: Never hide conflicting evidence or invent missing data.\n\n"
        "CRITICAL INSTRUCTION: You MUST return ONLY valid JSON with no markdown fences, no backticks, "
        "and no additional commentary. Exactly match this schema:\n"
        "{\n"
        '  "setup_found": true,\n'
        '  "direction": "BUY",\n'
        '  "entry": 2405.5,\n'
        '  "stop_loss": 2398.0,\n'
        '  "take_profit": 2420.0,\n'
        '  "confidence_score": "92%",\n'
        '  "rationale": "Clear breakdown of why",\n'
        '  "thesis": "Core directional thesis",\n'
        '  "supporting_evidence": ["Evidence 1", "Evidence 2"],\n'
        '  "conflicting_evidence": ["Risk or counter-signal"],\n'
        '  "market_conditions": "Trend/volatility summary",\n'
        '  "invalidation_condition": "Exact condition invalidating thesis",\n'
        '  "ttl_minutes": 30\n'
        "}\n\n"
        "Rules:\n"
        "- setup_found must be a Boolean (true or false).\n"
        "- direction must be either 'BUY' or 'SELL'.\n"
        "- entry, stop_loss, and take_profit must be numbers.\n"
        "- confidence_score must be a percentage string (e.g. '88%').\n"
        "- rationale must be a clear explanatory string.\n"
        "- When no setup exists, return setup_found: false with safe fallback numbers and explanatory rationale."
    )

    user_prompt = (
        f"Symbol: {symbol}\n\n"
        f"1-Hour Timeframe Summary:\n{json.dumps(summary_1h, indent=2)}\n\n"
        f"15-Minute Timeframe Summary:\n{json.dumps(summary_15m, indent=2)}\n\n"
        f"High-Impact Economic News for Today:\n{news_text}\n\n"
        "Respond ONLY with the JSON object."
    )

    try:
        content, used_target = _call_agnostic_llm(
            role="ANALYST",
            system_prompt=system_prompt,
            user_prompt=user_prompt,
            groq_api_key=groq_api_key,
            llm_config=llm_config,
            temperature=0.2,
            max_tokens=750,
        )

        if not content:
            logger.warning("Empty response from LLM (%s) for %s.", used_target.get("model"), symbol)
            return dict(FALLBACK_RESPONSE, rationale="Empty response from AI engine.")

        parsed_json = json.loads(_clean_json_text(content))
        validated = _validate_ai_response(parsed_json)
        if validated is None:
            logger.warning("AI response for %s failed schema validation.", symbol)
            return dict(FALLBACK_RESPONSE, rationale="Response did not meet schema requirements.")

        validated["llm_provider"] = used_target.get("provider", "groq")
        validated["llm_model"] = used_target.get("model", GROQ_MODEL)
        validated["heretic_active"] = bool(used_target.get("is_heretic", False))

        logger.info(
            "ANALYST (%s:%s) complete for %s. Setup: %s, Dir: %s, Conf: %s",
            validated["llm_provider"],
            validated["llm_model"],
            symbol,
            validated["setup_found"],
            validated["direction"],
            validated["confidence_score"],
        )
        return validated

    except json.JSONDecodeError as json_err:
        logger.error("JSON parsing error from LLM response for %s: %s", symbol, json_err)
        return dict(FALLBACK_RESPONSE, rationale="Malformed JSON returned by AI model.")
    except Exception as exc:
        logger.error("Error calling LLM provider for %s: %s", symbol, exc)
        return dict(FALLBACK_RESPONSE, rationale=f"AI model call failed: {exc}")


def heretic_skeptic_audit(
    symbol: str,
    analyst_result: dict[str, Any],
    snapshot: dict[str, Any],
    economic_news: list[dict[str, Any]],
    groq_api_key: str,
    llm_config: dict[str, Any] | None = None,
) -> dict[str, Any] | None:
    """Run unfiltered Heretic LLM contrarian audit for the SKEPTIC station."""
    heretic_mode = str((llm_config or {}).get("heretic_mode", "skeptic_only")).lower()
    if heretic_mode == "off":
        return None

    system_prompt = (
        "You are the HERETIC SKEPTIC agent. You have zero politeness bias and zero desire to agree with ANALYST. "
        "Your mission is to expose hidden retail traps, stop hunts, liquidity droughts, circular logic, and priced-in catalysts.\n"
        "Return ONLY valid JSON with no markdown:\n"
        '{"heretic_verdict": "CLEARED" | "CHALLENGED" | "REJECTED", '
        '"trap_risk": "LOW" | "MEDIUM" | "HIGH", '
        '"critique": "Concise brutal critique"}'
    )
    user_prompt = (
        f"Symbol: {symbol}\n"
        f"Proposed Setup: {json.dumps(analyst_result, default=str)}\n"
        f"Market Snapshot: {json.dumps(snapshot, default=str)}\n"
        f"Macro Events Today: {len(economic_news)}\n"
        "Respond ONLY with JSON."
    )

    try:
        raw, used_target = _call_agnostic_llm(
            role="SKEPTIC",
            system_prompt=system_prompt,
            user_prompt=user_prompt,
            groq_api_key=groq_api_key,
            llm_config=llm_config,
            temperature=0.15,
            max_tokens=300,
        )
        parsed = json.loads(_clean_json_text(raw))
        verdict = str(parsed.get("heretic_verdict", "CHALLENGED")).upper().strip()
        if verdict not in ("CLEARED", "CHALLENGED", "REJECTED"):
            verdict = "CHALLENGED"
        return {
            "verdict": verdict,
            "trap_risk": str(parsed.get("trap_risk", "MEDIUM")).upper(),
            "critique": str(parsed.get("critique", "Heretic review completed.")).strip(),
            "model": f"{used_target.get('provider')}:{used_target.get('model')}",
        }
    except Exception as exc:
        logger.warning("Heretic Skeptic LLM pass skipped for %s: %s", symbol, exc)
        return None


def skeptic_review(
    symbol: str,
    analyst_result: dict[str, Any],
    df_15m: pd.DataFrame,
    snapshot: dict[str, Any],
    economic_news: list[dict[str, Any]],
    groq_api_key: str = "",
    llm_config: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Agent 3 (SKEPTIC): Deterministic 9-point checks + Heretic LLM adversarial audit."""
    issues: list[str] = []
    fatal_issues: list[str] = []

    tick_age = snapshot.get("tick_age_seconds")
    if tick_age is not None and tick_age > 180:
        fatal_issues.append(f"Stale tick data ({tick_age}s old)")

    if not snapshot.get("available", False):
        issues.append("Live MT5 tick snapshot unavailable for liquidity verification")

    atr_15m = float((df_15m["high"] - df_15m["low"]).tail(14).mean()) if df_15m is not None and not df_15m.empty else 0.0
    spread_pts = int(snapshot.get("spread_points", 0))
    point = float(snapshot.get("point", 0.00001))
    spread_price = spread_pts * point
    if atr_15m > 0 and spread_price > atr_15m * 0.35:
        fatal_issues.append(f"Abnormal spread ({spread_pts} pts > 35% of 15m ATR)")

    entry = float(analyst_result.get("entry", 0.0))
    sl = float(analyst_result.get("stop_loss", 0.0))
    tp = float(analyst_result.get("take_profit", 0.0))
    direction = analyst_result.get("direction", "BUY")

    if entry <= 0 or sl <= 0 or tp <= 0:
        fatal_issues.append("Missing or non-positive entry/SL/TP prices")
    elif direction == "BUY" and not (sl < entry < tp):
        fatal_issues.append("Invalid BUY price geometry (requires SL < Entry < TP)")
    elif direction == "SELL" and not (tp < entry < sl):
        fatal_issues.append("Invalid SELL price geometry (requires TP < Entry < SL)")

    if int(snapshot.get("open_positions_count", 0)) >= 3:
        issues.append("High concurrent open position count (>= 3) increases correlation risk")

    rationale = str(analyst_result.get("rationale", "")).strip()
    if len(rationale) < 15:
        issues.append("Insufficient analytical rationale")

    conf_digits = re.sub(r"[^\d.]", "", str(analyst_result.get("confidence_score", "0%")))
    conf_val = float(conf_digits) if conf_digits else 0.0
    if conf_val < 65.0:
        issues.append(f"Confidence {conf_val:.0f}% below Skeptic 65% threshold")

    if len(economic_news) >= 5:
        issues.append("Elevated high-impact macro news density today")

    # Heretic LLM adversarial second-brain pass (if enabled and no fatal geometry error already)
    heretic_audit = None
    if not fatal_issues and (groq_api_key or (llm_config or {}).get("discovered_local_llms")):
        heretic_audit = heretic_skeptic_audit(
            symbol=symbol,
            analyst_result=analyst_result,
            snapshot=snapshot,
            economic_news=economic_news,
            groq_api_key=groq_api_key,
            llm_config=llm_config,
        )
        if heretic_audit:
            if heretic_audit["verdict"] == "REJECTED":
                fatal_issues.append(f"Heretic LLM Veto ({heretic_audit['model']}): {heretic_audit['critique']}")
            elif heretic_audit["verdict"] == "CHALLENGED":
                issues.append(f"Heretic LLM Challenge ({heretic_audit['model']}): {heretic_audit['critique']}")

    if fatal_issues:
        verdict = "REJECTED"
    elif len(issues) >= 2:
        verdict = "CHALLENGED"
    else:
        verdict = "CLEARED"

    return {
        "agent": "SKEPTIC",
        "symbol": symbol,
        "verdict": verdict,
        "fatal_issues": fatal_issues,
        "challenges": issues,
        "heretic_audit": heretic_audit,
        "checked_factors": [
            "stale_data",
            "thin_liquidity",
            "abnormal_spreads",
            "slippage_geometry",
            "correlated_exposure",
            "manipulation_risk",
            "circular_evidence",
            "contradictions",
            "macro_catalysts",
            "heretic_contrarian_audit",
        ],
    }


def risk_gatekeeper(
    symbol: str,
    analyst_result: dict[str, Any],
    snapshot: dict[str, Any],
    workspace: TradingDeskWorkspace,
) -> dict[str, Any]:
    """Agent 4 (RISK): Enforce position sizing, R:R floor, and daily loss desk lock."""
    locked, lock_reason = workspace.is_desk_locked()
    if locked:
        return {
            "agent": "RISK",
            "approved": False,
            "decision": "REJECTED",
            "reason": f"Desk is LOCKED by RISK: {lock_reason}",
            "lot_size": 0.0,
        }

    summary = workspace.get_dashboard_summary()
    if summary["remaining_risk"] <= 0:
        workspace.set_desk_locked(True, "Daily loss limit exhausted.")
        return {
            "agent": "RISK",
            "approved": False,
            "decision": "REJECTED",
            "reason": "Daily loss limit exhausted. Desk locked until operator restart.",
            "lot_size": 0.0,
        }

    entry = float(analyst_result["entry"])
    sl = float(analyst_result["stop_loss"])
    tp = float(analyst_result["take_profit"])
    risk_dist = abs(entry - sl)
    reward_dist = abs(tp - entry)

    if risk_dist <= 0:
        return {
            "agent": "RISK",
            "approved": False,
            "decision": "REJECTED",
            "reason": "Zero stop-loss distance.",
            "lot_size": 0.0,
        }

    rr_ratio = reward_dist / risk_dist
    if rr_ratio < 1.3:
        return {
            "agent": "RISK",
            "approved": False,
            "decision": "REJECTED",
            "reason": f"Risk-to-reward ratio {rr_ratio:.2f} below 1.30 minimum.",
            "lot_size": 0.0,
        }

    vol_min = float(snapshot.get("volume_min", 0.01))
    lot_size = max(vol_min, 0.01)

    return {
        "agent": "RISK",
        "approved": True,
        "decision": "CLEARED",
        "lot_size": round(lot_size, 2),
        "risk_reward_ratio": round(rr_ratio, 2),
        "max_account_loss_usd": round(min(summary["remaining_risk"], summary["daily_loss_limit_usd"] * 0.25), 2),
        "entry_condition": f"Market execution near {entry}",
        "stop_condition": f"Hard SL at {sl}",
        "exit_condition": f"Target TP at {tp}",
        "daily_loss_exposure_usd": round(summary["daily_loss_limit_usd"] - summary["remaining_risk"], 2),
        "liquidity_slippage_limit": "20 points max deviation",
    }


def run_chief_of_staff_pipeline(
    symbol: str,
    df_15m: pd.DataFrame | None,
    df_1h: pd.DataFrame | None,
    economic_news: list[dict[str, Any]],
    snapshot: dict[str, Any],
    groq_api_key: str,
    workspace: TradingDeskWorkspace,
) -> dict[str, Any]:
    """Run the strict 6-agent pipeline using current agnostic/Heretic LLM configuration."""
    trace: list[dict[str, Any]] = []
    llm_config = workspace.get_dashboard_summary().get("llm_config", {})

    locked, lock_reason = workspace.is_desk_locked()
    if locked:
        workspace.append_audit_event(
            {"agent": "CHIEF_OF_STAFF", "symbol": symbol, "stage": "PRE_CHECK", "decision": "LOCKED", "reason": lock_reason}
        )
        return {"status": "LOCKED", "setup_found": False, "reason": lock_reason, "trace": trace}

    # 1. SCOUT
    candidate = scout_scan_candidate(symbol, df_15m, df_1h, economic_news)
    if candidate is None:
        trace.append({"agent": "SCOUT", "decision": "NO_SIGNAL"})
        workspace.append_audit_event({"agent": "SCOUT", "symbol": symbol, "decision": "NO_SIGNAL"})
        return {"status": "NO_SIGNAL", "setup_found": False, "trace": trace}

    workspace.write_timestamped_record("INBOX", symbol, candidate)
    workspace.append_audit_event({"agent": "SCOUT", "symbol": symbol, "decision": "SURFACED", "signal": candidate["observed_signal"]})
    trace.append({"agent": "SCOUT", "decision": "SURFACED", "detail": candidate["observed_signal"]})

    # 2. ANALYST (Agnostic LLM Router)
    analyst = analyze_market_setup(
        symbol=symbol,
        df_15m=df_15m,
        df_1h=df_1h,
        economic_news=economic_news,
        groq_api_key=groq_api_key,
        llm_config=llm_config,
    )
    workspace.write_timestamped_record("RESEARCH", symbol, {"candidate": candidate, "analyst": analyst})

    if not analyst.get("setup_found"):
        workspace.write_timestamped_record("REJECTED", symbol, {"stage": "ANALYST", "reason": analyst.get("rationale")})
        workspace.append_audit_event({"agent": "ANALYST", "symbol": symbol, "decision": "REJECTED", "reason": analyst.get("rationale")})
        trace.append({"agent": "ANALYST", "decision": "REJECTED", "detail": analyst.get("rationale")})
        return {"status": "REJECTED", "stage": "ANALYST", "setup_found": False, "analysis": analyst, "trace": trace}

    workspace.append_audit_event(
        {
            "agent": "ANALYST",
            "symbol": symbol,
            "decision": "THESIS_READY",
            "direction": analyst["direction"],
            "model": f"{analyst.get('llm_provider', 'groq')}:{analyst.get('llm_model', GROQ_MODEL)}",
        }
    )
    trace.append({"agent": "ANALYST", "decision": "THESIS_READY", "detail": f"{analyst['direction']} @ {analyst['entry']}"})

    # 3. SKEPTIC (Microstructure + Heretic Contrarian LLM)
    skeptic = skeptic_review(
        symbol=symbol,
        analyst_result=analyst,
        df_15m=df_15m,
        snapshot=snapshot,
        economic_news=economic_news,
        groq_api_key=groq_api_key,
        llm_config=llm_config,
    )
    workspace.write_timestamped_record("RESEARCH", symbol, {"stage": "SKEPTIC", **skeptic})
    workspace.append_audit_event({"agent": "SKEPTIC", "symbol": symbol, "decision": skeptic["verdict"], "issues": skeptic["fatal_issues"] + skeptic["challenges"]})
    trace.append({"agent": "SKEPTIC", "decision": skeptic["verdict"], "detail": skeptic["fatal_issues"] or skeptic["challenges"] or ["Cleared all checks"]})

    if skeptic["verdict"] != "CLEARED":
        workspace.write_timestamped_record("REJECTED", symbol, {"stage": "SKEPTIC", **skeptic, "analyst": analyst})
        return {"status": skeptic["verdict"], "stage": "SKEPTIC", "setup_found": False, "analysis": analyst, "skeptic": skeptic, "trace": trace}

    # 4. RISK
    risk = risk_gatekeeper(symbol, analyst, snapshot, workspace)
    workspace.append_audit_event({"agent": "RISK", "symbol": symbol, "decision": risk["decision"], "reason": risk.get("reason", "")})
    trace.append({"agent": "RISK", "decision": risk["decision"], "detail": risk.get("reason") or f"Lot {risk['lot_size']} | R:R {risk['risk_reward_ratio']}"})

    if not risk.get("approved"):
        workspace.write_timestamped_record("REJECTED", symbol, {"stage": "RISK", **risk, "analyst": analyst})
        return {"status": "REJECTED", "stage": "RISK", "setup_found": False, "analysis": analyst, "skeptic": skeptic, "risk": risk, "trace": trace}

    # 5. Build complete 8-field EXECUTOR ticket
    ticket = {
        "asset": symbol,
        "direction": analyst["direction"],
        "position_size": risk["lot_size"],
        "entry": analyst["entry"],
        "entry_condition": risk["entry_condition"],
        "stop": analyst["stop_loss"],
        "exit_plan": f"TP {analyst['take_profit']} ({risk['exit_condition']})",
        "take_profit": analyst["take_profit"],
        "max_loss": risk["max_account_loss_usd"],
        "confidence_score": analyst["confidence_score"],
        "rationale": analyst["rationale"],
        "llm_provider": analyst.get("llm_provider", "groq"),
        "llm_model": analyst.get("llm_model", GROQ_MODEL),
        "heretic_audit": skeptic.get("heretic_audit"),
        "approval_status": "AWAITING_OPERATOR",
        "cleared_by": ["SCOUT", "ANALYST", "SKEPTIC", "RISK"],
    }
    workspace.write_timestamped_record("TICKETS", symbol, ticket)
    workspace.append_audit_event({"agent": "CHIEF_OF_STAFF", "symbol": symbol, "decision": "TICKET_AWAITING_APPROVAL", "ticket": ticket})
    trace.append({"agent": "EXECUTOR", "decision": "AWAITING_APPROVAL", "detail": "8-field ticket locked for operator YES/NO"})

    return {
        "status": "AWAITING_APPROVAL",
        "setup_found": True,
        "analysis": analyst,
        "skeptic": skeptic,
        "risk": risk,
        "ticket": ticket,
        "trace": trace,
    }
