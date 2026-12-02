import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import { randomUUID } from 'node:crypto'
import { mkdtemp, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'

async function startStore(t, { demo = true, fakeLalamove = false } = {}) {
  const dir = await mkdtemp(join(tmpdir(), 'store-api-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  const statusPath = join(dir, 'sandbox-status')
  const clockPath = join(dir, 'sandbox-clock-offset')
  const args = []
  if (fakeLalamove) {
    const preload = join(dir, 'sandbox.mjs')
    await writeFile(statusPath, 'ASSIGNING_DRIVER')
    await writeFile(clockPath, '0')
    await writeFile(preload, `
      import { readFileSync } from 'node:fs'
      const systemTime = Date.now
      Date.now = () => systemTime() + Number(readFileSync(process.env.TEST_SANDBOX_CLOCK, 'utf8'))
      globalThis.fetch = async (url, request) => {
        const pathname = new URL(url).pathname
        if (pathname === '/v3/quotations') {
          const body = JSON.parse(request.body).data
          return Response.json({ data: { quotationId: 'quote-1',
            priceBreakdown: { total: '20000', currency: 'VND' }, distance: { value: '2500', unit: 'm' },
            expiresAt: new Date(Date.now() + 60000).toISOString(),
            stops: body.stops.map((stop, index) => ({ ...stop, stopId: String(index + 1) })) } })
        }
        if (pathname === '/v3/orders' && request.method === 'POST') {
          const { quotationId, sender, recipients } = JSON.parse(request.body).data
          if (readFileSync(process.env.TEST_SANDBOX_STATUS, 'utf8') === 'VALIDATION_ERROR') {
            return Response.json({ errors: [{ id: 'ERR_INVALID_PHONE_NUMBER',
              detail: { field: 'recipients[0].phone', value: '0900000000' } }] }, { status: 422 })
          }
          if (quotationId !== 'quote-1' || sender.stopId !== '1' || recipients[0].stopId !== '2' ||
              sender.phone !== '+84900000000' || recipients[0].phone !== '+84900000000') {
            return Response.json({}, { status: 400 })
          }
          return Response.json({ data: { orderId: 'shipment-1' } })
        }
        if (pathname === '/v3/orders/shipment-1') return Response.json({
          data: { status: readFileSync(process.env.TEST_SANDBOX_STATUS, 'utf8'), driverId: 'driver-1' },
        })
        if (pathname === '/v3/orders/shipment-1/drivers/driver-1') return Response.json({
          data: { name: 'Tài xế Sandbox', phone: '0900000000', plateNumber: '59A1-12345' },
        })
        return Response.json({}, { status: 404 })
      }
    `)
    args.push('--import', preload)
  }
  args.push(new URL('./server.mjs', import.meta.url).pathname)
  let base, ownerToken, stop
  const start = async () => {
    const child = spawn(process.execPath, args, {
      env: {
        PATH: process.env.PATH,
        OWNER_DEMO: demo ? '1' : '0',
        OWNER_PASSWORD: 'owner-test',
        OWNER_STATE_FILE: join(dir, 'state.json'),
        INTEGRATION_TOKEN: 'integration-test',
        PORT: '0',
        ...(fakeLalamove && {
          LALAMOVE_API_KEY: 'fixture-key',
          LALAMOVE_API_SECRET: 'fixture-secret',
          LALAMOVE_WEBHOOK_SECRET: 'fixture-webhook',
          TEST_SANDBOX_STATUS: statusPath,
          TEST_SANDBOX_CLOCK: clockPath,
        }),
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
    sandboxStatus: value => writeFile(statusPath, value),
    sandboxClockOffset: value => writeFile(clockPath, String(value)),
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

test('Lalamove quote binds checkout, synchronizes a shipment, and preserves review and reorder data', async t => {
  const { call, owner, restart, sandboxStatus, sandboxClockOffset } = await startStore(t, { fakeLalamove: true })
  assert.deepEqual((await call('/shipping/config')).body, { provider: 'lalamove', supportsCod: false })
  await owner('shop/mode', { body: { mode: 'OPEN' } })
  const group = (await owner('groups', { body: { name: 'Món chính' } })).body
  const item = (await owner('items', { body: {
    groupId: group.id, name: 'Bún riêu', price: 45000, available: true,
    sizes: [{ name: 'Thường', surcharge: 0 }],
    toppings: [{ name: 'Chả', surcharge: 5000, available: true }],
  } })).body
  const address = '25 Lê Lợi, TP.HCM'
  const quote = (await call('/shipping/quote', { body: { address, latitude: 10.77, longitude: 106.7 } })).body
  assert.equal(quote.fee, 20000)
  assert.equal(quote.distanceKm, 2.5)

  const token = randomUUID()
  const checkout = {
    id: 'sandbox-checkout', payment: 'ONLINE', paid: true, address,
    customerName: 'Khách demo', customerPhone: '0900000000',
    subtotal: 50000, shippingFee: quote.fee, discountAmount: 0, total: 70000, quoteId: quote.quoteId,
    lines: [{ menuItemId: item.id, name: item.name, size: 'Thường', toppings: ['Chả'], quantity: 1, note: 'Không cay' }],
  }
  const place = body => call('/customer/orders', { token, body })
  assert.equal((await place({ ...checkout, payment: 'COD' })).status, 409)
  assert.equal((await place({ ...checkout, shippingFee: 1000 })).status, 409)
  assert.equal((await place({ ...checkout, subtotal: 1, total: 20001 })).status, 409)
  assert.equal((await place(checkout)).body.status, 'PENDING')
  assert.equal((await place(checkout)).body.status, 'PENDING')
  const path = '/customer/orders/' + checkout.id
  assert.equal((await call(path + '/review', { token, body: { rating: 5 } })).status, 409)
  for (const action of ['accept', 'pack']) {
    assert.equal((await owner('orders/' + checkout.id + '/' + action, { body: {} })).status, 200)
  }
  await sandboxStatus('VALIDATION_ERROR')
  const rejected = await owner('orders/' + checkout.id + '/dispatch', { body: {} })
  assert.equal(rejected.status, 502)
  assert.match(rejected.body.error, /422.*ERR_INVALID_PHONE_NUMBER.*SĐT người nhận/)
  assert.doesNotMatch(rejected.body.error, /0900000000/)
  await sandboxStatus('ASSIGNING_DRIVER')
  assert.equal((await owner('orders/' + checkout.id + '/dispatch', { body: {} })).status, 200)

  const webhook = (eventType, secret = 'fixture-webhook') => call('/shipping/lalamove/' + secret, {
    body: { eventType, data: { order: { orderId: 'shipment-1' } } },
  })
  assert.equal((await webhook('ORDER_STATUS_CHANGED', 'wrong')).status, 401)
  await sandboxStatus('ON_GOING')
  assert.equal((await webhook('DRIVER_ARRIVED')).status, 200)
  assert.equal((await call(path, { token })).body.status, 'DRIVER_ARRIVED')

  await sandboxStatus('PICKED_UP')
  assert.equal((await webhook('ORDER_STATUS_CHANGED')).status, 200)
  assert.equal((await call(path, { token })).body.status, 'PICKED_UP')
  assert.equal((await webhook('ORDER_STATUS_CHANGED')).status, 200)
  assert.equal((await call(path, { token })).body.status, 'PICKED_UP')

  await sandboxClockOffset(16000)
  assert.equal((await webhook('ORDER_STATUS_CHANGED')).status, 200)
  assert.equal((await call(path, { token })).body.status, 'DELIVERING')
  assert.equal((await webhook('ORDER_STATUS_CHANGED')).status, 200)
  assert.equal((await call(path, { token })).body.status, 'DELIVERING')

  await sandboxStatus('COMPLETED')
  assert.equal((await webhook('ORDER_STATUS_CHANGED')).status, 200)
  assert.equal((await call(path, { token })).body.status, 'DELIVERED')
  assert.deepEqual((await call(path, { token })).body.driver,
    { name: 'Tài xế Sandbox', phone: '0900000000', plate: '59A1-12345' })
  assert.equal((await call(path + '/review', { token, body: { rating: 6 } })).status, 400)
  assert.equal((await call(path + '/review', { token, body: { rating: 5, comment: 'Đúng giờ' } })).status, 200)
  assert.equal((await call(path + '/review', { token, body: { rating: 4 } })).status, 409)
  await restart()
  assert.deepEqual((await call('/customer/orders', { token: randomUUID() })).body.orders, [])
  const history = (await call('/customer/orders', { token })).body.orders
  assert.equal(history.length, 1)
  assert.equal(history[0].rating, 5)
  assert.equal(history[0].reviewComment, 'Đúng giờ')
  assert.equal(history[0].items[0].menuItemId, item.id)
  assert.equal(history[0].items[0].toppings[0].name, 'Chả')
})

test('demo checkout debits the wallet and rejection refunds exactly once across a restart', async t => {
  const { call, owner, restart } = await startStore(t)
  const token = randomUUID()
  const history = async () => (await call('/customer/orders', { token })).body
  await owner('shop/mode', { body: { mode: 'OPEN' } })
  const order = {
    id: 'wallet-online', payment: 'ONLINE', paid: true, address: 'Quận 1',
    subtotal: 10000, shippingFee: 12000, discountAmount: 0, total: 22000,
    lines: [{ name: 'Chả', size: 'Thường', toppings: [], quantity: 1 }],
  }
  assert.equal((await history()).walletBalance, 500000)
  const placed = await call('/customer/orders', { token, body: order })
  assert.equal(placed.status, 200)
  assert.equal(placed.body.walletBalance, 478000)
  assert.equal((await call('/customer/orders', { token, body: order })).body.walletBalance, 478000)
  await restart()
  assert.equal((await history()).walletBalance, 478000)

  const rejection = 'orders/' + order.id + '/reject'
  const rejected = await owner(rejection, { body: { reason: 'Hết chả' } })
  assert.equal(rejected.status, 200)
  assert.equal(rejected.body.refundStatus, 'REFUNDED')
  assert.equal(rejected.body.demoRefundAmount, 22000)
  await restart()
  const repeated = (await owner(rejection, { body: { reason: 'Lý do khác' } })).body
  assert.equal(repeated.reason, 'Hết chả')
  assert.equal(repeated.demoRefundAmount, 22000)
  const refunded = await history()
  assert.equal(refunded.walletBalance, 500000)
  assert.equal(refunded.orders[0].status, 'REJECTED')
  assert.equal(refunded.orders[0].refundStatus, 'REFUNDED')
  assert.equal(refunded.orders[0].demoRefundAmount, 22000)
  const events = (await call('/integration/events', { token: 'integration-test' })).body
  assert.equal(events.filter(entry =>
    entry.orderId === order.id && entry.type === 'REFUND_STATUS' && entry.amount === 22000
  ).length, 1)
  assert.equal(events.some(entry => entry.orderId === order.id && entry.type === 'REFUND_REQUESTED'), false)

  const cod = await call('/customer/orders', { token, body: { ...order, id: 'wallet-cod', payment: 'COD', paid: false } })
  assert.equal(cod.body.walletBalance, 500000)
  const codRejected = await owner('orders/wallet-cod/reject', { body: { reason: 'Hết chả' } })
  assert.equal(codRejected.body.refundStatus, undefined)
  assert.equal((await history()).walletBalance, 500000)
})

test('concurrent online checkouts cannot overspend the same demo wallet', async t => {
  const { call, owner } = await startStore(t)
  const token = randomUUID()
  await owner('shop/mode', { body: { mode: 'OPEN' } })
  const order = {
    payment: 'ONLINE', paid: true, address: 'Quận 1',
    subtotal: 300000, shippingFee: 0, discountAmount: 0, total: 300000,
    lines: [{ name: 'Món mẫu', size: 'Lớn', toppings: [], quantity: 1 }],
  }
  const place = id => call('/customer/orders', { token, body: { ...order, id } })
  const results = await Promise.all([place('wallet-race-1'), place('wallet-race-2')])
  assert.deepEqual(results.map(response => response.status).sort(), [200, 409])
  const history = (await call('/customer/orders', { token })).body
  assert.equal(history.orders.length, 1)
  assert.equal(history.walletBalance, 200000)
  const other = (await call('/customer/orders', { token: randomUUID() })).body
  assert.deepEqual(other, { orders: [], walletBalance: 500000 })
})
