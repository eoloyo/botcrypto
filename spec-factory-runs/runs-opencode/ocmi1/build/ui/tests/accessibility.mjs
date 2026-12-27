import { writeFile } from "node:fs/promises";
import AxeBuilder from "@axe-core/playwright";
import { chromium } from "playwright-core";

const ui = (process.env.UI_URL || "http://localhost:4433").replace(/\/$/, "");
const api = (process.env.API_URL || "http://localhost:8196/v1").replace(
  /\/$/,
  "",
);
const tokenUrl =
  process.env.TOKEN_URL ||
  "http://localhost:8193/realms/simpl/protocol/openid-connect/token";
const reportUrl = new URL(
  "../../docs/accessibility-evidence.json",
  import.meta.url,
);
const name = `Axe${Date.now()}${Math.random().toString(16).slice(2, 8)}`;

async function accessToken() {
  const response = await fetch(tokenUrl, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "password",
      client_id: "vocabulary-tests",
      username: "ga-admin",
      password: "Password1!",
    }),
  });
  if (!response.ok) throw new Error(`Token request failed: ${response.status}`);
  return (await response.json()).access_token;
}

async function createVocabulary(token) {
  const body = new FormData();
  body.set("name", name);
  body.set("description", "Accessibility test vocabulary");
  body.set("changelog", "Initial version.");
  body.set(
    "vocabularyFile",
    new Blob(
      [
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n" +
          `<urn:axe:${name}> a skos:Concept ; skos:prefLabel "Accessibility"@en .\n`,
      ],
      { type: "text/turtle" },
    ),
    `${name}.ttl`,
  );
  const response = await fetch(`${api}/vocabularies`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}` },
    body,
  });
  if (response.status !== 201) {
    throw new Error(
      `Vocabulary creation failed: ${response.status} ${await response.text()}`,
    );
  }
}

async function login(page) {
  await page.goto(`${ui}/vocabularies`, { waitUntil: "domcontentloaded" });
  await page
    .locator("main#main-content h1, #username")
    .first()
    .waitFor({ timeout: 30000 });
  const username = page.locator("#username");
  if (await username.count()) {
    await username.fill("ga-admin");
    await page.locator("#password").fill("Password1!");
    await page.locator("#kc-login").click();
    await page.waitForURL((url) => url.origin === new URL(ui).origin, {
      timeout: 30000,
    });
  }
  await page
    .locator("main#main-content h1")
    .first()
    .waitFor({ timeout: 30000 });
}

async function open(page, path, ready) {
  if (
    new URL(page.url()).origin === new URL(ui).origin &&
    (await page.locator("main#main-content").count())
  ) {
    await page.evaluate((target) => {
      window.history.pushState({}, "", target);
      window.dispatchEvent(new PopStateEvent("popstate"));
    }, path);
  } else {
    await page.goto(`${ui}${path}`, { waitUntil: "domcontentloaded" });
  }
  await page
    .locator(`main#main-content ${ready}`)
    .first()
    .waitFor({ timeout: 30000 });
  await page.waitForTimeout(250);
}

async function chooseAction(page, label) {
  const actions = page.getByRole("button", {
    name: `Actions for ${name}`,
    exact: true,
  });
  await actions.focus();
  await page.keyboard.press("ArrowDown");
  for (let index = 0; index < 8; index++) {
    const active = await page.evaluate(() =>
      document.activeElement?.textContent?.trim(),
    );
    if (active === label) {
      await page.keyboard.press("Enter");
      return;
    }
    await page.keyboard.press("Tab");
  }
  throw new Error(`Keyboard did not reach action ${label}`);
}

async function openStatusDialog(page) {
  await chooseAction(page, "Deprecate");
  const dialog = page.getByRole("dialog", { name: "Update vocabulary status" });
  await dialog.waitFor();
  const focused = await page.evaluate(() =>
    document.activeElement?.textContent?.trim(),
  );
  if (focused !== "Cancel")
    throw new Error(`Dialog focus was ${focused}, not Cancel`);
}

const token = await accessToken();
await createVocabulary(token);
const browser = await chromium.launch({
  executablePath: "/opt/pw-browsers/chromium",
  args: ["--no-sandbox"],
});
const context = await browser.newContext();
const page = await context.newPage();
const evidence = {
  tool: "@axe-core/playwright 4.14.1",
  browser: browser.version(),
  vocabulary: name,
  startedAt: new Date().toISOString(),
  pages: [],
  keyboard: [],
  manualReview: [],
};
let failed = false;

try {
  await login(page);
  const routes = [
    ["vocabulary list", "/vocabularies", "h1"],
    ["vocabulary details", `/vocabularies/${name}`, "table"],
    ["create form", "/vocabularies/new", "h1"],
    ["update form", `/vocabularies/${name}/versions/new`, "form"],
    ["external list", "/external-vocabularies", "table"],
    ["external form", "/external-vocabularies/new", "form"],
  ];
  for (const [route, path, ready] of routes) {
    await open(page, path, ready);
    const result = await new AxeBuilder({ page })
      .setLegacyMode()
      .options({ iframes: false })
      .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa"])
      .analyze();
    const violations = result.violations.map((violation) => ({
      id: violation.id,
      impact: violation.impact,
      description: violation.description,
      nodes: violation.nodes.map((node) => ({
        target: node.target,
        failureSummary: node.failureSummary,
      })),
    }));
    evidence.pages.push({
      route,
      path,
      violations,
      violationCount: violations.length,
      passCount: result.passes.length,
      incomplete: result.incomplete.map((item) => ({
        id: item.id,
        nodes: item.nodes.map((node) => ({
          target: node.target,
          failureSummary: node.failureSummary,
        })),
      })),
    });
    if (violations.length) failed = true;
    if (route === "vocabulary list") {
      const combobox = page.getByRole("combobox", {
        name: "Vocabulary status",
      });
      const controls = await combobox.getAttribute("aria-controls");
      if (!controls)
        throw new Error("The status combobox has no aria-controls value");
      await combobox.click();
      await page.locator(`#${controls}`).waitFor();
      evidence.manualReview.push({
        id: "aria-valid-attr-value",
        result: "PASS",
        detail: `#${controls} exists while the combobox is open`,
      });
      await page.keyboard.press("Escape");
      const decorative = await page
        .locator("th[aria-sort] span[aria-hidden='true']")
        .first()
        .getAttribute("aria-hidden");
      if (decorative !== "true")
        throw new Error("The sort marker is not hidden");
      evidence.manualReview.push({
        id: "color-contrast",
        result: "PASS",
        detail:
          "The sort arrow is decorative, aria-hidden, and contains no text",
      });
    }
  }

  await open(page, "/vocabularies", "h1");
  await page.locator("#filter-name").fill(name);
  await page.getByRole("button", { name: "Apply filters" }).click();
  await page
    .getByRole("button", { name: `Actions for ${name}`, exact: true })
    .waitFor();
  let patches = 0;
  page.on("request", (request) => {
    if (
      request.method() === "PATCH" &&
      request.url().includes(`/v1/vocabularies/${name}`)
    ) {
      patches++;
    }
  });

  await openStatusDialog(page);
  await page.keyboard.press("Escape");
  await page.getByRole("dialog").waitFor({ state: "detached" });
  if (patches !== 0) throw new Error("Escape sent a PATCH");
  evidence.keyboard.push(
    "Escape closes without a request and Cancel receives initial focus",
  );

  await openStatusDialog(page);
  await page.keyboard.press("Tab");
  const trapped = await page.evaluate(() =>
    document.activeElement?.getAttribute("aria-label"),
  );
  if (trapped !== "Close dialog") throw new Error("Dialog focus trap failed");
  await page.keyboard.press("Enter");
  await page.getByRole("dialog").waitFor({ state: "detached" });
  if (patches !== 0) throw new Error("Close sent a PATCH");
  evidence.keyboard.push("Tab is trapped and Close sends no request");

  await openStatusDialog(page);
  await page.keyboard.press("Enter");
  await page.getByRole("dialog").waitFor({ state: "detached" });
  if (patches !== 0) throw new Error("Cancel sent a PATCH");
  evidence.keyboard.push("Cancel sends no request");

  await openStatusDialog(page);
  await page.keyboard.press("Shift+Tab");
  const confirmFocused = await page.evaluate(() =>
    document.activeElement?.textContent?.trim(),
  );
  if (confirmFocused !== "Confirm")
    throw new Error("Confirm is not keyboard reachable");
  await page.keyboard.press("Enter");
  await page
    .getByRole("status")
    .filter({ hasText: `Status of ${name} changed` })
    .waitFor();
  if (patches !== 1) throw new Error(`Confirm sent ${patches} PATCH requests`);
  evidence.keyboard.push(
    "Confirm sends one PATCH and shows the success message",
  );
  evidence.keyboard.push(
    "Action menu items are reachable with ArrowDown, Tab, and Enter",
  );
} catch (error) {
  failed = true;
  evidence.error = error instanceof Error ? error.message : String(error);
} finally {
  evidence.finishedAt = new Date().toISOString();
  evidence.result = failed ? "FAIL" : "PASS";
  await writeFile(reportUrl, `${JSON.stringify(evidence, null, 2)}\n`);
  await browser.close();
}

console.log(JSON.stringify(evidence, null, 2));
if (failed) process.exitCode = 1;
