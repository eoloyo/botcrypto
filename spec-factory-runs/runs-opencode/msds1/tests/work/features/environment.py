import json
import os
import uuid
from pathlib import Path
from urllib.parse import urlsplit

from playwright.sync_api import sync_playwright

from support.api_client import ApiClient


_playwright = None
_browser = None
_ui_started = False


def before_all(context):
    global _playwright, _browser, _ui_started
    context.token_cache = {}
    context.axe_reports = []
    _playwright = None
    _browser = None
    _ui_started = False


def before_scenario(context, scenario):
    global _playwright, _browser, _ui_started
    context.run_id = uuid.uuid4().hex[:12]
    context.client = ApiClient()
    context.user = None
    context.token_override = None
    context.headers = {}
    context.response = None
    context.request_file = None
    context.raw_body = None
    context.raw_content_type = None
    context.variables = {}
    context.recorded_history = None
    context.parallel_responses = []
    context.scenario = scenario
    context.ui_timeout = int(os.environ.get("UI_TIMEOUT", "10000"))
    context.ui_content = {}
    context.ui_api_calls = []
    context.ui_stub_hits = []
    context.ui_download = None
    context.ui_user = None
    tags = set(scenario.tags) | set(scenario.feature.tags)
    if "ui" not in tags and "a11y" not in tags:
        return
    _ui_started = True
    if _playwright is None:
        _playwright = sync_playwright().start()
        _browser = _playwright.chromium.launch(
            executable_path=os.environ.get("PLAYWRIGHT_CHROMIUM_EXECUTABLE", "/opt/pw-browsers/chromium"),
            args=["--no-sandbox"],
        )
    context.browser_context = _browser.new_context(accept_downloads=True, bypass_csp=True)
    context.page = context.browser_context.new_page()
    context.page.set_default_timeout(context.ui_timeout)
    calls = context.ui_api_calls

    def record_request(request):
        path = urlsplit(request.url).path
        if path.startswith("/v1/"):
            calls.append({"method": request.method, "path": path})

    context.page.on("request", record_request)


def after_scenario(context, scenario):
    browser_context = getattr(context, "browser_context", None)
    if browser_context is not None:
        browser_context.close()
        context.browser_context = None
        context.page = None


def after_all(context):
    global _playwright, _browser
    if _browser is not None:
        _browser.close()
    if _playwright is not None:
        _playwright.stop()
    if _ui_started:
        report = Path(__file__).resolve().parents[1] / "reports" / "axe.json"
        report.parent.mkdir(parents=True, exist_ok=True)
        report.write_text(json.dumps(context.axe_reports, indent=2) + "\n")
