import { chromium } from '/opt/node-tools/node_modules/playwright/index.mjs'

const NAME = 'TestVoc' + Date.now()
const TTL = `@prefix ex: <http://example.com/vocab#> .
@prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .
@prefix owl: <http://www.w3.org/2002/07/owl#> .

ex:Scheme a owl:Ontology ;
    rdfs:label "Test vocabulary" .

ex:Concept a rdfs:Class ;
    rdfs:label "Concept" .
`

async function login(page, user, password) {
  await page.goto('http://localhost:4433/vocabularies')
  await page.waitForURL('**/realms/simpl/**', { timeout: 15000 })
  await page.fill('#username', user)
  await page.fill('#password', password)
  await page.click('#kc-login')
  await page.waitForURL('**/vocabularies**', { timeout: 15000 })
  await page.waitForLoadState('networkidle')
}

const browser = await chromium.launch({ executablePath: '/opt/pw-browsers/chromium', args: ['--no-sandbox'] })
const ctx = await browser.newContext()
const page = await ctx.newPage()
page.on('pageerror', (e) => console.log('PAGEERROR:', String(e).slice(0, 300)))
page.on('console', (m) => { if (m.type() === 'error') console.log('CONSOLE:', m.text().slice(0, 200)) })

await login(page, 'ga-admin', 'Password1!')
console.log('1. admin logged in, url:', page.url())
if (await page.locator('text=New Vocabulary +').count() !== 1) throw new Error('admin button missing')
console.log('2. New Vocabulary + visible')

await page.click('text=New Vocabulary +')
await page.waitForURL('**/vocabularies/new')
await page.fill('#field-name', NAME)
await page.fill('#field-description', 'A test vocabulary.')
await page.setInputFiles('#field-file', { name: 'test.ttl', mimeType: 'text/turtle', buffer: Buffer.from(TTL) })
await page.waitForSelector('text=Syntax check passed.', { timeout: 5000 })
console.log('3. syntax check passed shown')
await page.click('button:has-text("Submit")')
await page.waitForURL('**/vocabularies/' + NAME + '**', { timeout: 15000 })
await page.waitForSelector('text=Version 1 of ' + NAME + ' was created.', { timeout: 10000 })
console.log('4. created, success message shown, url:', page.url())
await page.waitForSelector('text=Version history')
console.log('5. version history table present')

await page.goto('http://localhost:4433/vocabularies')
await page.waitForSelector('text=' + NAME, { timeout: 10000 })
console.log('6. list shows ' + NAME + '')

await page.click('button[aria-label="Actions for ' + NAME + '"]')
await page.click('role=menuitem[name="Deprecate"]')
await page.waitForSelector('role=dialog')
const text = await page.locator('role=dialog').innerText()
if (!text.includes("Do you want to deprecate '" + NAME + "'?")) throw new Error('dialog text: ' + text)
const focused = await page.evaluate(() => document.activeElement.innerText)
if (focused !== 'Cancel') throw new Error('focus not on Cancel: ' + focused)
console.log('7. dialog text ok, focus on Cancel')
await page.click('role=dialog >> button:has-text("Confirm")')
await page.waitForSelector('text=Status of ' + NAME + ' changed to Deprecated.', { timeout: 10000 })
console.log('8. status changed message shown')

const ctx2 = await browser.newContext()
const viewer = await ctx2.newPage()
await login(viewer, 'ga-viewer', 'Password1!')
if (await viewer.locator('text=New Vocabulary +').count() !== 0) throw new Error('viewer sees admin button')
console.log('9. viewer does not see New Vocabulary +')
await viewer.goto('http://localhost:4433/vocabularies/new')
await viewer.waitForSelector('text=You are not authorized to perform this action.', { timeout: 10000 })
console.log('10. viewer blocked from create form with decided text')

await viewer.goto('http://localhost:4433/external-vocabularies')
await viewer.waitForSelector('text=No external vocabularies found.', { timeout: 10000 })
if (await viewer.locator('text=Register external vocabulary +').count() !== 0) throw new Error('viewer sees register')
console.log('11. external list empty state ok, viewer has no register button')

await browser.close()
console.log('UI TEST OK')
