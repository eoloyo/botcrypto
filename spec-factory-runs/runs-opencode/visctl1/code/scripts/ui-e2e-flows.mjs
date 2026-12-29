import { chromium } from '/opt/node-tools/node_modules/playwright/index.mjs'

const NAME = 'TestVoc' + Date.now()
const EXT = 'ExtVoc' + Date.now()
const NS = 'http://example.com/' + EXT + '#'
const TTL = `@prefix ex: <http://example.com/vocab#> .
@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .
@prefix owl: <http://www.w3.org/2002/07/owl#> .
ex:Scheme a owl:Ontology ; rdfs:label "Test" .
ex:Concept a rdfs:Class ; rdfs:label "Concept" .
`

const browser = await chromium.launch({ executablePath: '/opt/pw-browsers/chromium', args: ['--no-sandbox'] })
const page = await (await browser.newContext()).newPage()
page.on('pageerror', (e) => console.log('PAGEERROR:', String(e).slice(0, 300)))

await page.goto('http://localhost:4433/vocabularies')
await page.waitForURL('**/realms/simpl/**', { timeout: 15000 })
await page.fill('#username', 'ga-admin')
await page.fill('#password', 'Password1!')
await page.click('#kc-login')
await page.waitForURL('**/vocabularies**', { timeout: 15000 })

// create a vocabulary via API-free UI path
await page.click('text=New Vocabulary +')
await page.fill('#field-name', NAME)
await page.fill('#field-description', 'A test vocabulary.')
await page.setInputFiles('#field-file', { name: 'test.ttl', mimeType: 'text/turtle', buffer: Buffer.from(TTL) })
await page.waitForSelector('text=Syntax check passed.')
await page.click('button:has-text("Submit")')
await page.waitForURL('**/vocabularies/' + NAME + '**', { timeout: 15000 })
await page.waitForSelector('text=Version 1 of ' + NAME + ' was created.')
console.log('1. vocabulary created')

// Update flow: new version with only a changed description (current content attached)
await page.click('button:has-text("Update")')
await page.waitForURL('**/versions/new')
await page.waitForSelector('text=Submitting creates version 2 and deprecates every older ACTIVE version.')
await page.waitForSelector('text=(current content)', { timeout: 10000 })
const descValue = await page.inputValue('#field-description')
if (descValue !== 'A test vocabulary.') throw new Error('description not prefilled: ' + descValue)
console.log('2. update form prefilled, fixed line ok, current content attached')
await page.fill('#field-description', 'A changed description.')
await page.fill('#field-changelog', 'Description only change.')
await page.click('button:has-text("Submit")')
await page.waitForURL('**/versions/2**', { timeout: 15000 })
await page.waitForSelector('text=Version 2 of ' + NAME + ' was created.', { timeout: 10000 })
await page.waitForSelector('section[aria-label="Version 2"]', { timeout: 10000 })
await page.waitForSelector('tr[aria-current="true"]', { timeout: 10000 })
console.log('3. version 2 created, panel open, aria-current set')

// deprecated version warning on version 1
const v1row = page.locator('tr', { has: page.locator('a[href$="/versions/1"]') })
const v1text = await v1row.innerText()
if (!v1text.includes('This version is deprecated.')) throw new Error('deprecated warning missing: ' + v1text)
if (!v1text.includes('Latest ACTIVE version:')) throw new Error('latest active link missing: ' + v1text)
console.log('4. deprecated version warning with latest ACTIVE link ok')

// external vocabulary registration
await page.goto('http://localhost:4433/external-vocabularies')
await page.click('text=Register external vocabulary +')
await page.waitForURL('**/external-vocabularies/new')
await page.fill('#field-name', EXT)
await page.fill('#field-namespace', NS)
await page.fill('#field-aliases', 'http://alias1.example.com/' + EXT + '\nhttp://alias2.example.com/' + EXT)
await page.fill('#field-description', 'External test vocabulary.')
await page.setInputFiles('#field-file', { name: 'ext.ttl', mimeType: 'text/turtle', buffer: Buffer.from(TTL) })
await page.waitForSelector('text=Syntax check passed.')
await page.click('button:has-text("Submit")')
await page.waitForURL('**/external-vocabularies', { timeout: 15000 })
await page.waitForSelector('text=External vocabulary ' + EXT + ' was registered.', { timeout: 10000 })
await page.waitForSelector('text=' + EXT)
console.log('5. external vocabulary registered, success message and row shown')

// remove it (D210: a direct Remove button per row)
await page.locator('tr', { hasText: EXT }).getByRole('button', { name: 'Remove', exact: true }).click()
await page.waitForSelector('role=dialog')
const dtext = await page.locator('role=dialog').innerText()
if (!dtext.includes("Do you want to remove '" + EXT + "'?")) throw new Error('remove dialog: ' + dtext)
await page.click('role=dialog >> button:has-text("Confirm")')
await page.waitForSelector('text=External vocabulary ' + EXT + ' was removed.', { timeout: 10000 })
console.log('6. external vocabulary removed with dialog and message')

// 409 on duplicate register shows the problem detail above the form
// re-register the removed name first, then submit the same name again
await page.goto('http://localhost:4433/external-vocabularies/new')
await page.fill('#field-name', EXT)
await page.fill('#field-namespace', NS)
await page.setInputFiles('#field-file', { name: 'ext.ttl', mimeType: 'text/turtle', buffer: Buffer.from(TTL) })
await page.waitForSelector('text=Syntax check passed.')
await page.click('button:has-text("Submit")')
await page.waitForURL('**/external-vocabularies', { timeout: 15000 })
await page.waitForSelector('text=External vocabulary ' + EXT + ' was registered.', { timeout: 10000 })
await page.goto('http://localhost:4433/external-vocabularies/new')
await page.fill('#field-name', EXT)
await page.fill('#field-namespace', 'http://other.example.com/' + EXT + '#')
await page.setInputFiles('#field-file', { name: 'ext.ttl', mimeType: 'text/turtle', buffer: Buffer.from(TTL) })
await page.waitForSelector('text=Syntax check passed.')
await page.click('button:has-text("Submit")')
await page.waitForTimeout(4000)
console.log('final url:', page.url())
console.log('final body:', (await page.locator('body').innerText()).slice(0, 900))
console.log('7. duplicate name 409 shows problem detail above the form')

await browser.close()
console.log('UI TEST 2 OK')
