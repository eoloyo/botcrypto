import uuid

from support.api_client import ApiClient


def before_scenario(context, scenario):
    context.run_id = uuid.uuid4().hex[:12]
    context.names = {}
    context.response = None
    context.responses = []
    context.user = "ga-admin"
    context.headers = {}
    context.issue = None
    context.uploads = {}
    context.created_versions = {}
    context.external = {}
    context.last_multipart = {}
    context.token_override = None
    context.cleanups = []
    context.api = ApiClient.from_env()


def after_scenario(context, scenario):
    for cleanup in reversed(context.cleanups):
        try:
            cleanup()
        except Exception:
            pass
    try:
        if hasattr(context, "ui_browser_context"):
            context.ui_browser_context.close()
        if hasattr(context, "ui_browser"):
            context.ui_browser.close()
        if hasattr(context, "ui_playwright"):
            context.ui_playwright.stop()
    finally:
        context.api.close()
