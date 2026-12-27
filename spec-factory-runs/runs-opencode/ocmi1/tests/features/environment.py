import os
import uuid


def before_scenario(context, scenario):
    context.run_id = uuid.uuid4().hex[:8].upper()
    context.run_prefix = "R" + context.run_id
    context.names = {}
    context.files = {}
    context.files_latest = {}
    context.ext_files = {}
    context.data = {}
    context.auth_mode = "admin"
    context.raw_token = None
    context.resp = None
    context.problem = None
    context.reference_time = None
    context.parallel_responses = None
    tags = list(scenario.tags)
    context.scenario_tags = tags
    if "@store-down" in tags:
        context.base_url = os.environ.get("STORE_DOWN_API_URL", "http://localhost:8199/v1")
    else:
        context.base_url = os.environ.get("API_URL", "http://localhost:8196/v1")
    context.content_base = os.environ.get(
        "CONTENT_BASE_URL", "https://authority.example/vocabulary-manager"
    ).rstrip("/")


def after_scenario(context, scenario):
    try:
        ui_context = getattr(context, "ui_context", None)
        if ui_context is not None:
            ui_context.close()
    except Exception:
        pass
    try:
        ui_browser = getattr(context, "ui_browser", None)
        if ui_browser is not None:
            ui_browser.close()
    except Exception:
        pass
    try:
        ui_pw = getattr(context, "ui_pw", None)
        if ui_pw is not None:
            ui_pw.stop()
    except Exception:
        pass
