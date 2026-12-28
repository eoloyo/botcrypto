import assert from 'node:assert/strict';
import fs from 'node:fs';
import { execSync } from 'node:child_process';
import path from 'node:path';
import { chromium } from '/opt/node22/lib/node_modules/playwright/index.mjs';

const UI = 'http://localhost:4433';
const TOKEN_URL = 'http://localhost:8193/realms/simpl/protocol/openid-connect/token';
const STORE_DOWN_API = 'http://localhost:8199/v1';
const CHROMIUM = '/opt/pw-browsers/chromium';
const WORK_DIR = path.resolve(import.meta.dirname, '../..');
const RUN_ID = Date.now().toString().slice(-8);
const AXE_SOURCE = fs.readFileSync(
  path.resolve(import.meta.dirname, '../node_modules/axe-core/axe.min.js'),
  'utf8',
);

const results = [];
async function test(name, fn) {
  const started = Date.now();
  try {
    await fn();
    results.push({ name, ok: true, ms: Date.now() - started });
    console.log(`PASS ${name}`);
  } catch (error) {
    results.push({ name, ok: false, ms: Date.now() - started, error });
    console.error(`FAIL ${name}: ${error.message}`);
  }
}

async function login(page, username) {
  await page.goto(`${UI}/vocabularies`);
  await page.waitForURL('**/realms/simpl/**', { timeout: 20000 });
  await page.fill('#username', username);
  await page.fill('#password', 'Password1!');
  await page.locator('#kc-login').click();
  await page.waitForURL(`${UI}/vocabularies`, { timeout: 20000 });
  await page.locator('h1', { hasText: 'Vocabularies' }).waitFor({ timeout: 10000 });
}

async function waitText(page, text, timeout = 15000) {
  await page.getByText(text, { exact: false }).first().waitFor({ timeout });
}

async function fetchAdminToken() {
  const body = new URLSearchParams({
    grant_type: 'password',
    client_id: 'vocabulary-tests',
    username: 'ga-admin',
    password: 'Password1!',
    scope: 'openid',
  });
  const response = await fetch(TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  });
  assert.equal(response.status, 200, 'token endpoint returns 200');
  const json = await response.json();
  assert.ok(json.access_token, 'access token present');
  return json.access_token;
}

function largeTurtle(bytes) {
  const head = '@prefix ex: <http://example.org/> .\n';
  let statements = '';
  for (let i = 0; i < 2000; i += 1) {
    statements += `ex:s${i} ex:p ex:o${i} .\n`;
  }
  const used = Buffer.byteLength(head) + Buffer.byteLength(statements);
  const padLength = bytes - used;
  assert.ok(padLength > 2, 'room for padding comment');
  const pad = `#${'x'.repeat(padLength - 2)}\n`;
  const text = head + statements + pad;
  assert.equal(Buffer.byteLength(text), bytes);
  return text;
}

const browser = await chromium.launch({ executablePath: CHROMIUM, args: ['--no-sandbox'] });
let storeDownStarted = false;
try {
  execSync('bash stack.sh store-down-up', { cwd: WORK_DIR, stdio: 'pipe' });
  storeDownStarted = true;

  const adminContext = await browser.newContext({ acceptDownloads: true });
  const adminPage = await adminContext.newPage();
  const pageErrors = [];
  adminPage.on('pageerror', (error) => pageErrors.push(error.message));
  await login(adminPage, 'ga-admin');

  const vocabName = `E2EVocab${RUN_ID}`;
  const turtle = '@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .\n';
  const secondTurtle = '@prefix ex: <http://example.org/> .\nex:a ex:b ex:d .\n';

  await test('admin creates a vocabulary through the form', async () => {
    await adminPage.getByRole('button', { name: 'New Vocabulary +' }).click();
    await adminPage.waitForURL('**/vocabularies/new');
    await adminPage.fill('#vocabulary-name', vocabName);
    await adminPage.fill('#vocabulary-description', 'First e2e description');
    await adminPage.setInputFiles('#vocabulary-file', {
      name: 'vocab.ttl',
      mimeType: 'text/turtle',
      buffer: Buffer.from(turtle),
    });
    await waitText(adminPage, 'Syntax check passed.');
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await adminPage.waitForURL(`**/vocabularies/${vocabName}`, { timeout: 30000 });
    await adminPage.locator('h1', { hasText: vocabName }).waitFor();
    await waitText(adminPage, `Version 1 of ${vocabName} was created.`);
    assert.equal(await adminPage.locator('.badge').first().innerText(), 'Active');
    await waitText(adminPage, 'First e2e description');
    assert.ok((await adminPage.locator('body').innerText()).includes('First e2e description'));
  });

  await test('admin creates a new version with the pre-filled form', async () => {
    await adminPage.getByRole('button', { name: 'Update' }).click();
    await adminPage.waitForURL('**/versions/new');
    await waitText(
      adminPage,
      'Submitting creates version 2 and deprecates every older ACTIVE version.',
    );
    await waitText(adminPage, `${vocabName}.ttl (current content)`);
    assert.equal(await adminPage.inputValue('#version-description'), 'First e2e description');
    assert.ok(
      (await adminPage.locator('body').innerText()).includes(`${vocabName}.ttl (current content)`),
    );
    assert.equal(await adminPage.inputValue('#version-changelog'), '');
    await adminPage.fill('#version-changelog', 'Second e2e change');
    await adminPage.setInputFiles('#version-file', {
      name: 'second.ttl',
      mimeType: 'text/turtle',
      buffer: Buffer.from(secondTurtle),
    });
    await waitText(adminPage, 'Syntax check passed.');
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await adminPage.waitForURL(`**/vocabularies/${vocabName}/versions/2`, { timeout: 30000 });
    await waitText(adminPage, `Version 2 of ${vocabName} was created.`);
    await adminPage.locator('h2', { hasText: 'Version 2' }).waitFor();
    await waitText(adminPage, 'Latest ACTIVE version: 2');
    const bodyText = await adminPage.locator('body').innerText();
    assert.ok(bodyText.includes('This version is deprecated.'));
    assert.ok(bodyText.includes('Latest ACTIVE version: 2'));
  });

  await test('status change asks for confirmation, focuses Cancel, and Escape changes nothing', async () => {
    const dialog = adminPage.locator('[role="dialog"]');
    await adminPage.getByRole('button', { name: 'Deprecate' }).click();
    await dialog.waitFor();
    const text = await dialog.innerText();
    assert.ok(text.includes('Update vocabulary status'));
    assert.ok(text.includes(`Do you want to deprecate '${vocabName}'?`));
    assert.ok(text.includes('Cancel'));
    assert.ok(text.includes('Confirm'));
    const focus = await adminPage.evaluate(() => ({
      tag: document.activeElement?.tagName,
      cancel: document.activeElement?.getAttribute('data-cancel') === 'true',
    }));
    assert.equal(focus.tag, 'BUTTON');
    assert.equal(focus.cancel, true, 'focus starts on Cancel');
    await adminPage.keyboard.press('Escape');
    await dialog.waitFor({ state: 'detached' });
    assert.equal(await adminPage.locator('.badge').first().innerText(), 'Active');

    await adminPage.getByRole('button', { name: 'Deprecate' }).click();
    await dialog.waitFor();
    await dialog.getByRole('button', { name: 'Cancel' }).click();
    await dialog.waitFor({ state: 'detached' });
    assert.equal(await adminPage.locator('.badge').first().innerText(), 'Active');
  });

  await test('confirming the status change sends the PATCH and shows the D60 success text', async () => {
    const dialog = adminPage.locator('[role="dialog"]');
    await adminPage.getByRole('button', { name: 'Deprecate' }).click();
    await dialog.waitFor();
    await dialog.getByRole('button', { name: 'Confirm' }).click();
    await waitText(adminPage, `Status of ${vocabName} changed to Deprecated.`);
    await adminPage.locator('.badge', { hasText: 'Deprecated' }).first().waitFor();
    await waitText(adminPage, 'This vocabulary is deprecated. Its use is discouraged.');
  });

  await test('list status dialog opens with focus on Cancel', async () => {
    await adminPage.goto(`${UI}/vocabularies`);
    await adminPage.getByText('Page 1 of', { exact: false }).waitFor({ timeout: 10000 });
    await adminPage.locator('button[aria-label^="Actions for "]').first().click();
    const item = adminPage.getByRole('menuitem', { name: /^(Deprecate|Activate)$/ }).first();
    await item.waitFor({ timeout: 5000 });
    await item.click();
    const dialog = adminPage.locator('[role="dialog"]');
    await dialog.waitFor({ timeout: 5000 });
    await adminPage.waitForTimeout(200);
    const focus = await adminPage.evaluate(() => ({
      tag: document.activeElement?.tagName,
      cancel: document.activeElement?.getAttribute('data-cancel') === 'true',
    }));
    assert.equal(focus.tag, 'BUTTON');
    assert.equal(focus.cancel, true, 'list status dialog focuses Cancel');
    await adminPage.keyboard.press('Escape');
    await dialog.waitFor({ state: 'detached', timeout: 5000 });
  });

  await test('filling a filter then immediately paging keeps the new page', async () => {
    const token = await fetchAdminToken();
    const prefix = `PageProbe${RUN_ID}`;
    for (let i = 0; i < 21; i += 1) {
      const form = new FormData();
      form.append('name', `${prefix}${String(i).padStart(2, '0')}`);
      form.append('description', 'Pagination probe');
      form.append('changelog', 'Initial version');
      form.append('vocabularyFile', new Blob([turtle], { type: 'text/turtle' }), 'p.ttl');
      const res = await fetch(`${UI}/v1/vocabularies`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
        body: form,
      });
      assert.equal(res.status, 201, 'pagination probe create returns 201');
    }
    await adminPage.goto(`${UI}/vocabularies`);
    await adminPage.getByText('Page 1 of', { exact: false }).waitFor({ timeout: 10000 });
    await adminPage.fill('#filter-name', prefix);
    await adminPage.getByRole('button', { name: 'Next page' }).click();
    await adminPage.waitForFunction(
      () => {
        const span = document.querySelector('nav[aria-label="Pagination"] span');
        return span && /^Page 2 of 2$/.test(span.textContent.trim());
      },
      { timeout: 10000 },
    );
    assert.equal(
      (await adminPage.locator('nav[aria-label="Pagination"] span').innerText()).trim(),
      'Page 2 of 2',
    );
  });

  await test('download of the selected version uses the decided filename', async () => {
    await adminPage.goto(`${UI}/vocabularies/${vocabName}/versions/2`);
    await adminPage.locator('h2', { hasText: 'Version 2' }).waitFor({ timeout: 10000 });
    const [download] = await Promise.all([
      adminPage.waitForEvent('download', { timeout: 15000 }),
      adminPage.getByRole('button', { name: 'Download' }).last().click(),
    ]);
    assert.equal(download.suggestedFilename(), `${vocabName}-v2.ttl`);
  });

  const extName = `E2EExt${RUN_ID}`;
  await test('admin registers and removes an external vocabulary', async () => {
    await adminPage.getByRole('link', { name: 'External vocabularies' }).click();
    await adminPage.waitForURL('**/external-vocabularies');
    await adminPage.getByRole('button', { name: 'Register external vocabulary +' }).click();
    await adminPage.waitForURL('**/external-vocabularies/new');
    await adminPage.fill('#external-name', extName);
    await adminPage.fill('#external-namespace', `https://example.org/e2e/${RUN_ID}#`);
    await adminPage.fill('#external-aliases', `https://example.org/e2e-alias/${RUN_ID}#`);
    await adminPage.fill('#external-description', 'External e2e copy');
    await adminPage.setInputFiles('#external-file', {
      name: 'external.ttl',
      mimeType: 'text/turtle',
      buffer: Buffer.from(turtle),
    });
    await waitText(adminPage, 'Syntax check passed.');
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await adminPage.waitForURL('**/external-vocabularies');
    await waitText(adminPage, `External vocabulary ${extName} was registered.`);
    const row = adminPage.locator('tr', { hasText: extName });
    await row.waitFor();
    const dialog = adminPage.locator('[role="dialog"]');
    await row.getByRole('button', { name: 'Remove' }).click();
    await dialog.waitFor();
    assert.ok((await dialog.innerText()).includes(`Do you want to remove '${extName}'?`));
    await dialog.getByRole('button', { name: 'Confirm' }).click();
    await waitText(adminPage, `External vocabulary ${extName} was removed.`);
    await adminPage
      .locator('tr', { hasText: extName })
      .waitFor({ state: 'detached', timeout: 10000 });
    assert.equal(await adminPage.locator('tr', { hasText: extName }).count(), 0);
  });

  await test('browser syntax check blocks Submit and shows the line', async () => {
    await adminPage.goto(`${UI}/vocabularies/new`);
    await adminPage.setInputFiles('#vocabulary-file', {
      name: 'bad.ttl',
      mimeType: 'text/turtle',
      buffer: Buffer.from('not turtle @@@'),
    });
    await waitText(adminPage, 'Syntax error on line');
    const submit = adminPage.getByRole('button', { name: 'Submit' });
    assert.equal(await submit.isDisabled(), true);
    await adminPage.goto(`${UI}/vocabularies`);
    await adminPage.locator('h1', { hasText: 'Vocabularies' }).waitFor();
  });

  await test('form field validation sends nothing and focuses the first error', async () => {
    await adminPage.goto(`${UI}/vocabularies/new`);
    let posts = 0;
    const countPost = (request) => {
      if (request.method() === 'POST' && new URL(request.url()).pathname === '/v1/vocabularies') {
        posts += 1;
      }
    };
    adminPage.on('request', countPost);
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await waitText(adminPage, 'Name is required.');
    await waitText(adminPage, 'Description is required.');
    await waitText(adminPage, 'Vocabulary file is required.');
    const focusId = await adminPage.evaluate(() => document.activeElement?.id);
    assert.equal(focusId, 'vocabulary-name');
    assert.equal(posts, 0);
    adminPage.off('request', countPost);
  });

  await test('form submit shows 409, 413, 400 report and 403 texts', async () => {
    const errorName = `E2EForm${RUN_ID}`;
    let responseSpec = null;
    await adminPage.route('**/v1/vocabularies', async (route) => {
      if (route.request().method() === 'POST') {
        if (!responseSpec) {
          await route.continue();
          return;
        }
        await route.fulfill({
          status: responseSpec.status,
          contentType: 'application/problem+json',
          body: JSON.stringify(responseSpec.body),
        });
      } else {
        await route.continue();
      }
    });
    await adminPage.goto(`${UI}/vocabularies/new`);
    await adminPage.fill('#vocabulary-name', errorName);
    await adminPage.fill('#vocabulary-description', 'Form error test');
    await adminPage.setInputFiles('#vocabulary-file', {
      name: 'ok.ttl',
      mimeType: 'text/turtle',
      buffer: Buffer.from(turtle),
    });
    await waitText(adminPage, 'Syntax check passed.');

    responseSpec = {
      status: 409,
      body: {
        type: 'urn:problem-type:simpl:conflict',
        title: 'Conflict',
        status: 409,
        detail: `Vocabulary with name '${errorName}' already exists.`,
      },
    };
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await waitText(adminPage, `Vocabulary with name '${errorName}' already exists.`);
    assert.equal(await adminPage.inputValue('#vocabulary-name'), errorName);

    responseSpec = {
      status: 413,
      body: {
        type: 'urn:problem-type:simpl:payloadTooLarge',
        title: 'Payload Too Large',
        status: 413,
        detail: 'The upload is larger than the 5 MB limit.',
      },
    };
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await waitText(adminPage, 'The upload is larger than the 5 MB limit.');

    responseSpec = {
      status: 400,
      body: {
        type: 'urn:problem-type:belgif:badRequest',
        title: 'Bad Request',
        status: 400,
        detail: 'The input message is incorrect',
        issues: [{ in: 'body', name: 'vocabularyFile', detail: 'Syntax issue from server' }],
        truncated: true,
      },
    };
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await waitText(adminPage, '1 error found');
    await waitText(adminPage, 'Syntax issue from server');
    await waitText(adminPage, 'The report was truncated to the first 1000 errors.');

    responseSpec = {
      status: 403,
      body: { type: 'urn:problem-type:simpl:forbidden', title: 'Forbidden', status: 403 },
    };
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await waitText(adminPage, 'You are not authorized to perform this action.');
    await adminPage.unroute('**/v1/vocabularies');
  });

  await test('list, details and form pages have no WCAG 2.1 AA axe violations', async () => {
    async function checkPage(url, heading) {
      await adminPage.goto(`${UI}${url}`);
      if (heading) {
        await adminPage.locator('h1', { hasText: heading }).waitFor();
      } else {
        await adminPage.locator('h1').first().waitFor();
      }
      await adminPage.waitForTimeout(250);
      await adminPage.evaluate(AXE_SOURCE);
      const result = await adminPage.evaluate(async () =>
        window.axe.run(document, {
          runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] },
        }),
      );
      const summary = result.violations.map((v) => ({
        id: v.id,
        impact: v.impact,
        help: v.help,
        nodes: v.nodes.map((n) => n.target),
      }));
      assert.equal(result.violations.length, 0, `${url}: ${JSON.stringify(summary)}`);
    }
    await checkPage('/vocabularies', 'Vocabularies');
    await checkPage(`/vocabularies/${vocabName}`, vocabName);
    await checkPage('/vocabularies/new', 'New vocabulary');
    await checkPage(`/vocabularies/${vocabName}/versions/new`, `New version of ${vocabName}`);
    await checkPage('/external-vocabularies', 'External vocabularies');
    await checkPage('/external-vocabularies/new', 'Register external vocabulary');
  });

  await test('5 MB upload completes within the 30 s D71 budget', async () => {
    await adminPage.goto(`${UI}/vocabularies/${vocabName}`);
    await adminPage.locator('h1', { hasText: vocabName }).waitFor();
    await adminPage.getByRole('button', { name: 'Update' }).click();
    await adminPage.waitForURL('**/versions/new');
    await adminPage.locator('#version-description').waitFor();
    const big = largeTurtle(5242880);
    await adminPage.setInputFiles('#version-file', {
      name: 'large.ttl',
      mimeType: 'text/turtle',
      buffer: Buffer.from(big),
    });
    await adminPage.getByText('Syntax check passed.', { exact: false }).waitFor({ timeout: 30000 });
    await adminPage.fill('#version-changelog', 'Large file version');
    const started = Date.now();
    await adminPage.getByRole('button', { name: 'Submit' }).click();
    await adminPage.waitForURL(`**/vocabularies/${vocabName}/versions/3`, { timeout: 30000 });
    const elapsed = Date.now() - started;
    console.log(`5 MB upload completed in ${elapsed} ms`);
    assert.ok(elapsed <= 30000, `elapsed ${elapsed} <= 30000`);
  });

  await test('each contract problem type shows its decided UI text on the list', async () => {
    let problem = null;
    await adminPage.route('**/v1/vocabularies**', async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      if (request.method() === 'GET' && url.pathname === '/v1/vocabularies' && problem) {
        await route.fulfill({
          status: problem.status,
          contentType: 'application/problem+json',
          body: JSON.stringify(problem.body),
        });
        return;
      }
      await route.continue();
    });
    await adminPage.goto(`${UI}/vocabularies`);
    await adminPage.locator('h1', { hasText: 'Vocabularies' }).waitFor();

    const cases = [
      {
        name: '400 badRequest without issues',
        status: 400,
        type: 'urn:problem-type:belgif:badRequest',
        detail: 'Bad request detail.',
        expect: ['Bad request detail.'],
      },
      {
        name: '400 badRequest with issues',
        status: 400,
        type: 'urn:problem-type:belgif:badRequest',
        detail: 'The input message is incorrect',
        issues: [{ in: 'query', name: 'page', detail: 'Issue detail from server' }],
        truncated: true,
        expect: ['1 error found', 'Issue detail from server', 'first 1000 errors'],
      },
      {
        name: '400 schemaViolation with issues',
        status: 400,
        type: 'urn:problem-type:belgif:input-validation:schemaViolation',
        detail: 'Schema violation',
        issues: [{ detail: 'Schema issue detail' }],
        expect: ['1 error found', 'Schema issue detail'],
      },
      {
        name: '400 invalidInput with issues',
        status: 400,
        type: 'urn:problem-type:belgif:input-validation:invalidInput',
        detail: 'Invalid input',
        issues: [{ detail: 'Invalid input issue detail' }],
        expect: ['1 error found', 'Invalid input issue detail'],
      },
      {
        name: '403 forbidden',
        status: 403,
        type: 'urn:problem-type:simpl:forbidden',
        detail: 'Forbidden detail',
        expect: ['You are not authorized to perform this action.'],
      },
      {
        name: '404 resourceNotFound',
        status: 404,
        type: 'urn:problem-type:belgif:resourceNotFound',
        detail: 'Not found detail',
        expect: ['Vocabulary not found.'],
      },
      {
        name: '409 conflict',
        status: 409,
        type: 'urn:problem-type:simpl:conflict',
        detail: 'Conflict detail from API.',
        expect: ['Conflict detail from API.'],
      },
      {
        name: '413 payloadTooLarge',
        status: 413,
        type: 'urn:problem-type:simpl:payloadTooLarge',
        detail: 'Too large detail from API.',
        expect: ['Too large detail from API.'],
      },
      {
        name: '415 unsupportedMediaType',
        status: 415,
        type: 'urn:problem-type:simpl:unsupportedMediaType',
        detail: 'Unsupported media detail.',
        expect: ['Unsupported media detail.'],
      },
      {
        name: '406 notAcceptable',
        status: 406,
        type: 'urn:problem-type:simpl:notAcceptable',
        detail: 'Not acceptable detail.',
        expect: ['Not acceptable detail.'],
      },
      {
        name: '405 methodNotAllowed',
        status: 405,
        type: 'urn:problem-type:simpl:methodNotAllowed',
        detail: 'Method not allowed detail.',
        expect: ['Method not allowed detail.'],
      },
      {
        name: '414 uriTooLong',
        status: 414,
        type: 'urn:problem-type:simpl:uriTooLong',
        detail: 'URI too long detail.',
        expect: ['URI too long detail.'],
      },
      {
        name: '431 headersTooLarge',
        status: 431,
        type: 'urn:problem-type:simpl:headersTooLarge',
        detail: 'Headers too large detail.',
        expect: ['Headers too large detail.'],
      },
      {
        name: '500 internalServerError',
        status: 500,
        type: 'urn:problem-type:belgif:internalServerError',
        detail: 'Internal detail from API.',
        expect: ['The vocabulary list could not be loaded.', 'Internal detail from API.'],
      },
      {
        name: '503 serviceUnavailable',
        status: 503,
        type: 'urn:problem-type:belgif:serviceUnavailable',
        detail: 'Unavailable detail from API.',
        expect: ['The vocabulary list could not be loaded.', 'Unavailable detail from API.'],
      },
    ];

    for (const item of cases) {
      problem = {
        status: item.status,
        body: {
          type: item.type,
          title: item.name,
          status: item.status,
          detail: item.detail,
          ...(item.issues ? { issues: item.issues } : {}),
          ...(item.truncated ? { truncated: true } : {}),
        },
      };
      await adminPage.reload({ waitUntil: 'domcontentloaded' });
      await adminPage.locator('h1', { hasText: 'Vocabularies' }).waitFor();
      for (const text of item.expect) {
        await waitText(adminPage, text);
      }
    }

    const token = await fetchAdminToken();
    const storeDown = await fetch(`${STORE_DOWN_API}/vocabularies`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(storeDown.status, 503, 'store-down backend answers 503');
    const storeDownBody = await storeDown.text();
    problem = { status: 503, body: JSON.parse(storeDownBody) };
    await adminPage.reload({ waitUntil: 'domcontentloaded' });
    await waitText(adminPage, 'The vocabulary list could not be loaded.');
    await waitText(adminPage, 'The vocabulary store is not available. Retry later.');

    problem = {
      status: 401,
      body: {
        type: 'urn:problem-type:simpl:unauthorized',
        title: 'Unauthorized',
        status: 401,
        detail: 'No token',
      },
    };
    await adminPage.route('**/realms/simpl/protocol/openid-connect/auth**', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'text/html',
        body: '<html><body>Keycloak login placeholder</body></html>',
      });
    });
    await adminPage.reload({ waitUntil: 'domcontentloaded' });
    await adminPage.waitForURL('**/realms/simpl/protocol/openid-connect/auth**', {
      timeout: 15000,
    });
    const loginUrl = new URL(adminPage.url());
    assert.equal(loginUrl.searchParams.get('client_id'), 'vocabulary-manager-ui');
    assert.equal(loginUrl.searchParams.get('response_type'), 'code');
    await adminPage.unroute('**/realms/simpl/protocol/openid-connect/auth**');
    await adminPage.unroute('**/v1/vocabularies**');
  });

  await test('viewer sees no admin actions and direct form URLs show the D18 text', async () => {
    const viewerContext = await browser.newContext();
    const viewerPage = await viewerContext.newPage();
    await login(viewerPage, 'ga-viewer');
    assert.equal(await viewerPage.getByRole('button', { name: 'New Vocabulary +' }).count(), 0);
    const firstRow = viewerPage.locator('table tbody tr').first();
    const rowName = (await firstRow.locator('a').first().innerText()).trim();
    await viewerPage.goto(`${UI}/vocabularies/${encodeURIComponent(rowName)}`);
    await viewerPage.locator('h1', { hasText: rowName }).waitFor();
    assert.equal(await viewerPage.getByRole('button', { name: 'Update' }).count(), 0);
    assert.equal(await viewerPage.getByRole('button', { name: 'Deprecate' }).count(), 0);
    assert.equal(await viewerPage.getByRole('button', { name: 'Activate' }).count(), 0);

    await viewerPage.goto(`${UI}/vocabularies/new`);
    await waitText(viewerPage, 'You are not authorized to perform this action.');
    assert.equal(await viewerPage.locator('form').count(), 0);

    await viewerPage.goto(`${UI}/vocabularies/${encodeURIComponent(rowName)}/versions/new`);
    await waitText(viewerPage, 'You are not authorized to perform this action.');

    await viewerPage.goto(`${UI}/external-vocabularies/new`);
    await waitText(viewerPage, 'You are not authorized to perform this action.');
    await viewerContext.close();
  });

  await test('no token sends the user to the Keycloak login page after an API 401', async () => {
    const context = await browser.newContext();
    const page = await context.newPage();
    await page.goto(`${UI}/vocabularies`);
    await page.waitForURL('**/realms/simpl/**', { timeout: 20000 });
    await context.close();
  });

  assert.equal(pageErrors.length, 0, `browser page errors: ${pageErrors.join('; ')}`);
  await adminContext.close();
} finally {
  if (storeDownStarted) {
    try {
      execSync('bash stack.sh store-down-down', { cwd: WORK_DIR, stdio: 'pipe' });
    } catch {
      // Best effort cleanup.
    }
  }
  await browser.close();
}

const failed = results.filter((r) => !r.ok);
console.log(
  `\nUI e2e: ${results.length - failed.length} passed, ${failed.length} failed, run id ${RUN_ID}`,
);
if (failed.length > 0) {
  process.exitCode = 1;
}
