import { chromium } from '/opt/node-tools/node_modules/playwright/index.mjs'
import fs from 'fs'

const axeSource = fs.readFileSync('/root/vm/runs/simpl-open-vocabulary-manager-visctl1/build/work/ui/node_modules/axe-core/axe.min.js', 'utf8')
const browser = await chromium.launch({ executablePath: '/opt/pw-browsers/chromium', args: ['--no-sandbox'] })
const page = await (await browser.newContext()).newPage()

await page.goto('http://localhost:4433/vocabularies')
await page.waitForURL('**/realms/simpl/**', { timeout: 15000 })
await page.fill('#username', 'ga-admin')
await page.fill('#password', 'Password1!')
await page.click('#kc-login')
await page.waitForURL('**/vocabularies**', { timeout: 15000 })
await page.waitForLoadState('networkidle')

async function runAxe(label) {
  await page.evaluate(axeSource)
  const result = await page.evaluate(async () => {
    const r = await window.axe.run(document, { runOnly: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] })
    return r.violations.map(v => ({ id: v.id, impact: v.impact, nodes: v.nodes.length, help: v.help }))
  })
  console.log(label + ':', JSON.stringify(result))
  return result.length
}

let total = 0
total += await runAxe('list')
// details page of an existing vocabulary
const href = await page.locator('a[href^="/vocabularies/"]').first().getAttribute('href')
await page.goto('http://localhost:4433' + href)
await page.waitForLoadState('networkidle')
total += await runAxe('details ' + href)
await page.goto('http://localhost:4433/vocabularies/new')
await page.waitForLoadState('networkidle')
total += await runAxe('create form')
await page.goto('http://localhost:4433/external-vocabularies')
await page.waitForLoadState('networkidle')
total += await runAxe('external list')
await page.goto('http://localhost:4433/external-vocabularies/new')
await page.waitForLoadState('networkidle')
total += await runAxe('external form')
await browser.close()
console.log(total === 0 ? 'AXE OK: 0 violations' : 'AXE VIOLATIONS: ' + total)
