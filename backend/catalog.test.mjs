import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'

async function startStore(t, { demo = true } = {}) {
  const dir = await mkdtemp(join(tmpdir(), 'store-api-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  let base, ownerToken, stop
  const start = async () => {
    const child = spawn(process.execPath, [new URL('./server.mjs', import.meta.url).pathname], {
      env: {
        PATH: process.env.PATH,
        OWNER_DEMO: demo ? '1' : '0',
        OWNER_PASSWORD: 'owner-test',
        OWNER_STATE_FILE: join(dir, 'state.json'),
        INTEGRATION_TOKEN: 'integration-test',
        PORT: '0',
      },
      stdio: ['ignore', 'pipe', 'inherit'],
    })
    const closed = once(child, 'close')
    stop = async () => {
      child.kill()
      await closed
    }
    const port = await new Promise((resolve, reject) => {
      let message = ''
      child.stdout.on('data', chunk => {
        message += chunk
        const match = message.match(/Owner API listening on (\d+)\n/)
        if (match) resolve(match[1])
      })
      child.once('error', reject)
      child.once('close', code => reject(new Error('Backend exited with ' + code)))
    })
    base = 'http://127.0.0.1:' + port
    ownerToken = (await call('/owner/login', { body: { password: 'owner-test' } })).body.token
  }
  t.after(() => stop?.())
  async function call(path, { token, body, method = body == null ? 'GET' : 'POST' } = {}) {
    const response = await fetch(base + path, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(token && { Authorization: 'Bearer ' + token }),
      },
      body: body == null ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(5000),
    })
    return { status: response.status, body: await response.json() }
  }
  await start()
  return {
    call,
    owner: (path, options) => call('/owner/' + path, { ...options, token: ownerToken }),
    restart: async () => { await stop(); await start() },
  }
}

test('1.1–1.2: actual owner changes feed the public menu and preserve item options', async t => {
  const { call, owner, restart } = await startStore(t)
  assert.equal((await call('/owner/groups', { body: { name: 'Món chính' } })).status, 401)
  const main = (await owner('groups', { body: { name: 'Món chính' } })).body
  const sides = (await owner('groups', { body: { name: 'Món thêm' } })).body
  const drinks = (await owner('groups', { body: { name: 'Thức uống' } })).body
  const form = {
    name: 'Bún riêu đặc biệt', price: 45000, groupId: main.id, available: true,
    sizes: [{ name: 'Thường', surcharge: 0 }, { name: 'Lớn', surcharge: 10000 }],
    toppings: [{ name: 'Thêm chả', surcharge: 5000, available: true }],
  }
  assert.equal((await owner('items', { body: { ...form, sizes: [] } })).status, 400)
  const item = (await owner('items', { body: form })).body
  assert.deepEqual((await call('/menu')).body, { groups: [main, sides, drinks], items: [item] })
  assert.equal((await owner('groups/' + main.id, { method: 'DELETE' })).status, 409)

  const updated = { ...form, available: false, toppings: [{ ...form.toppings[0], available: false }] }
  assert.equal((await owner('items/' + item.id, { body: updated })).status, 200)
  await restart()
  assert.deepEqual((await call('/menu')).body.items, [{ ...updated, id: item.id }])
  assert.equal((await owner('items/' + item.id, { method: 'DELETE' })).status, 200)
  assert.equal((await owner('groups/' + main.id, { method: 'DELETE' })).status, 200)
  assert.deepEqual((await call('/menu')).body, { groups: [sides, drinks], items: [] })
})

const voucherForm = {
  code: 'GIAM10', type: 'PERCENT', discountValue: 10, minOrderAmount: 100000,
  maxDiscount: 15000, usageLimit: 1, expiresAt: Date.now() + 3_600_000,
}

test('1.3: validates both discount types, subtotal, expiration and duplicate codes', async t => {
  const { call, owner } = await startStore(t)
  const validate = (code, subtotal) => call('/vouchers/validate', { body: { code, subtotal } })
  assert.equal((await owner('vouchers', { body: voucherForm })).status, 200)
  assert.equal((await owner('vouchers', { body: { ...voucherForm, code: 'giam10' } })).status, 409)
  assert.equal((await validate('giam10', 99999)).status, 409)
  assert.equal((await validate('giam10', 120000)).body.discountAmount, 12000)
  assert.equal((await validate('GIAM10', 200000)).body.discountAmount, 15000)

  const fixed = { ...voucherForm, code: 'GIAM20K', type: 'FIXED_AMOUNT', discountValue: 20000, maxDiscount: null, minOrderAmount: 0 }
  assert.equal((await owner('vouchers', { body: fixed })).status, 200)
  assert.equal((await validate(fixed.code, 30000)).body.discountAmount, 20000)
  assert.equal((await validate(fixed.code, 15000)).body.discountAmount, 15000)

  assert.equal((await owner('vouchers', { body: { ...fixed, code: 'HETHAN', expiresAt: Date.now() - 1 } })).status, 200)
  assert.match((await validate('HETHAN', 30000)).body.error, /hết hạn/)
  assert.equal((await validate('MISSING', 30000)).status, 404)
})

test('1.3: enforces the last voucher use under concurrency and persists an idempotent receipt', async t => {
  const { call, owner, restart } = await startStore(t)
  const voucher = (await owner('vouchers', { body: voucherForm })).body
  const redeem = (purchaseId, expectedDiscount = 10000) => call('/vouchers/redeem', {
    body: { code: voucher.code, purchaseId, subtotal: 100000, expectedDiscount },
  })
  assert.equal((await redeem('stale-price', 9000)).status, 409)
  const responses = await Promise.all([redeem('checkout-1'), redeem('checkout-2')])
  assert.deepEqual(responses.map(response => response.status).sort(), [200, 409])
  const receipt = responses.find(response => response.status === 200).body
  await restart()
  assert.deepEqual((await redeem(receipt.purchaseId)).body, receipt)
  assert.equal((await redeem(receipt.purchaseId, 9000)).status, 409)
  const exhausted = await call('/vouchers/validate', { body: { code: voucher.code, subtotal: 100000 } })
  assert.equal(exhausted.status, 409)
  assert.match(exhausted.body.error, /hết lượt/)

  const edited = await owner('vouchers/' + voucher.id, { body: { ...voucherForm, usageLimit: 2 } })
  assert.equal(edited.body.timesUsed, 1)
  assert.equal((await redeem('checkout-3')).status, 200)
  assert.equal((await owner('vouchers/' + voucher.id, { method: 'DELETE' })).status, 200)
  assert.equal((await call('/vouchers/validate', { body: { code: voucher.code, subtotal: 100000 } })).status, 404)
})

test('voucher redemption outside demo requires integration authentication', async t => {
  const { call, owner } = await startStore(t, { demo: false })
  assert.equal((await owner('vouchers', { body: voucherForm })).status, 200)
  const body = { code: 'GIAM10', purchaseId: 'checkout-1', subtotal: 100000, expectedDiscount: 10000 }
  assert.equal((await call('/vouchers/redeem', { body })).status, 401)
  assert.equal((await call('/vouchers/redeem', { body, token: 'integration-test' })).status, 200)
})
