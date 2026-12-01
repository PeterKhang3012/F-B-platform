import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { spawn } from 'node:child_process'
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { createInterface } from 'node:readline'
import { test } from 'node:test'
import { advanceDelivery, localTime, shopStatus } from './domain.mjs'
import { MockShippingProvider } from './shipping.mjs'

test('driver assignment preserves the v2 order state', () => {
  const order = { status: 'FINDING_DRIVER' }
  const driver = { name: 'A', phone: '0900000000', plate: '59A1-000.00' }
  assert.equal(advanceDelivery(order, 'DRIVER_ASSIGNED', driver, 1), true)
  assert.equal(order.status, 'FINDING_DRIVER')
  assert.deepEqual(order.driver, driver)
  assert.equal(advanceDelivery(order, 'DRIVER_ASSIGNED', driver, 2), false)
  assert.equal(advanceDelivery(order, 'DRIVER_ARRIVED', null, 3), true)
  assert.equal(advanceDelivery(order, 'DRIVER_ASSIGNED', driver, 4), false)
})

test('busy duration expires and special day overrides weekly hours in Vietnam', () => {
  const now = Date.parse('2026-11-23T03:00Z')
  const shop = { mode: 'SCHEDULE', busyUntil: now + 900000, week: { 1: { from: '08:00', to: '21:00' } }, overrides: {} }
  assert.equal(shopStatus(shop, now), 'BUSY')
  assert.equal(shopStatus(shop, now + 900000), 'OPEN')
  assert.equal(shopStatus({ ...shop, overrides: { '2026-11-23': null } }, now + 900000), 'CLOSED')
  assert.equal(shopStatus({ ...shop, mode: 'OPEN' }, now), 'BUSY')
})

test('mock returns dispatch contract with COD and both addresses', async () => {
  const request = { orderId: 'o1', pickupAddress: 'Quán', deliveryAddress: 'Khách', cod: 70000, note: 'Gọi trước' }
  const shipment = await new MockShippingProvider().dispatch(request)
  assert.equal(shipment.shipmentId, 'mock-o1')
  assert.deepEqual(shipment.request, { pickupAddress: 'Quán', deliveryAddress: 'Khách', cod: 70000, note: 'Gọi trước' })
  assert.ok(shipment.driver.plate)
})

async function startOwnerApi(t, { initialState, recordDispatch = false, seedOrders = true } = {}) {
  const dir = await mkdtemp(join(tmpdir(), 'owner-api-'))
  const statePath = join(dir, 'state.json')
  if (initialState) await writeFile(statePath, JSON.stringify(initialState))
  const dispatchLog = join(dir, 'dispatch.jsonl')
  const args = []
  if (recordDispatch) {
    const preload = join(dir, 'record-dispatch.mjs')
    await writeFile(preload, `
      import { appendFile } from 'node:fs/promises'
      import { MockShippingProvider } from ${JSON.stringify(new URL('./shipping.mjs', import.meta.url).href)}
      const dispatch = MockShippingProvider.prototype.dispatch
      MockShippingProvider.prototype.dispatch = async function (request) {
        const shipment = await dispatch.call(this, request)
        await appendFile(${JSON.stringify(dispatchLog)}, JSON.stringify(shipment.request) + '\\n')
        return shipment
      }
    `)
    args.push('--import', preload)
  }
  args.push(new URL('./server.mjs', import.meta.url).pathname)
  const child = spawn(process.execPath, args, {
    env: { PATH: process.env.PATH, OWNER_DEMO: '1', OWNER_SEED_ORDERS: seedOrders ? '1' : '0', OWNER_STATE_FILE: statePath,
      SHIPPING_WEBHOOK_SECRET: 'test-webhook', INTEGRATION_TOKEN: 'test-integration', PORT: '0' },
    stdio: ['ignore', 'pipe', 'inherit'],
  })
  const exited = new Promise(resolve => child.once('close', resolve))
  t.after(async () => {
    child.kill()
    await exited
    await rm(dir, { recursive: true, force: true })
  })
  const base = await new Promise((resolve, reject) => {
    const output = createInterface({ input: child.stdout })
    output.once('line', line => {
      const port = line.match(/listening on (\d+)$/)?.[1]
      if (port) resolve('http://127.0.0.1:' + port)
      else reject(new Error(line))
    })
    child.once('error', reject)
    child.once('exit', code => reject(new Error('Owner server exited with ' + code)))
  })
  async function call(path, { token, body, method = body ? 'POST' : 'GET', status = 200 } = {}) {
    const headers = { 'Content-Type': 'application/json' }
    if (token) headers.Authorization = 'Bearer ' + token
    const response = await fetch(base + path, { method, headers, body: body && JSON.stringify(body) })
    const payload = await response.json()
    assert.equal(response.status, status, JSON.stringify(payload))
    return payload
  }
  const { token } = await call('/owner/login', { body: { password: 'khang-demo' } })
  const integration = 'test-integration'
  const owner = (path, body, status) => call('/owner/' + path, { token, body, status })
  const partner = (path, body, status) => call('/integration/' + path, { token: integration, body, status })
  const action = (id, operation, body = {}, status) => owner('orders/' + id + '/' + operation, body, status)
  const dispatchRequests = async () => (await readFile(dispatchLog, 'utf8')).trim().split('\n').map(line => JSON.parse(line))
  return { call, token, owner, partner, action, dispatchRequests }
}

test('owner API manages menu, kitchen, refund handoff and delivery', { timeout: 10000 }, async t => {
  const { call, token, owner, partner, action } = await startOwnerApi(t)
  await call('/owner/dashboard', { status: 401 })
  const profile = { name: 'Quán test', phone: '0900000000', address: 'Quận 1', latitude: 10.77, longitude: 106.69 }
  await owner('shop/profile', { ...profile, latitude: 91 }, 400)
  assert.equal((await owner('shop/profile', profile)).latitude, 10.77)
  await owner('shop/mode', { mode: 'OPEN' })
  const group = await owner('groups', { name: 'Món chính' })
  const item = { name: 'Bún riêu', groupId: group.id, price: 50000, sizes: [{ name: 'Lớn', surcharge: 10000 }],
    toppings: [{ name: 'Chả', surcharge: 5000, available: false }], available: true }
  await owner('items', { ...item, sizes: [] }, 400)
  const created = await owner('items', item)
  await owner('items/' + created.id, { ...item, available: false })
  const menu = await partner('menu')
  assert.equal(menu.items[0].available, false)
  assert.equal(menu.items[0].toppings[0].available, false)
  assert.equal(menu.shop.longitude, 106.69)
  await call('/owner/groups/' + group.id, { token, method: 'DELETE', status: 409 })

  await owner('vouchers', {}, 400)
  await partner('voucher', {}, 404)
  const newOrder = { id: 'checkout-1', payment: 'COD', address: 'Quận 2', total: 60000,
    lines: [{ name: 'Bún riêu', size: 'Lớn', toppings: [], note: 'Không hành', quantity: 1 }] }
  await owner('shop/mode', { mode: 'BUSY', minutes: 15 })
  await partner('orders', newOrder, 409)
  await owner('shop/mode', { mode: 'OPEN' })
  assert.equal((await partner('orders', newOrder)).status, 'PENDING')
  await partner('orders', newOrder)

  const dashboard = await owner('dashboard')
  assert.equal(dashboard.orders.find(order => order.id === 'demo-1').lines[0].note, 'Dị ứng đậu phộng')
  await action('demo-1', 'dispatch', {}, 409)
  assert.equal((await action('demo-1', 'accept')).status, 'CONFIRMED')
  await action('demo-1', 'pack')
  const dispatched = await action('demo-1', 'dispatch')
  assert.equal(dispatched.status, 'FINDING_DRIVER')
  const webhook = (status, token = 'test-webhook', expected = 200) => call('/shipping/webhook', {
    token, status: expected, body: { status, shipmentId: dispatched.shipmentId },
  })
  await webhook('DRIVER_ARRIVED', 'bad', 401)
  await webhook('DRIVER_ARRIVED')
  await webhook('DRIVER_ARRIVED')
  for (const status of ['PICKED_UP', 'DELIVERING', 'DELIVERED']) {
    assert.equal((await action('demo-1', 'demo-next')).status, status)
  }
  await webhook('PICKED_UP')
  assert.equal((await partner('orders/demo-1')).status, 'DELIVERED')
  assert.equal((await action('demo-2', 'reject', { reason: 'Hết chả' })).refundStatus, 'REQUESTED')
  assert.equal((await partner('orders/demo-2/refund', { status: 'REFUNDED' })).refundStatus, 'REFUNDED')
  const events = await partner('events')
  assert.equal(events.filter(entry => entry.status === 'DRIVER_ARRIVED').length, 1)
  assert.ok(events.some(entry => entry.status === 'CONFIRMED'))
  assert.ok(events.some(entry => entry.type === 'REFUND_REQUESTED' && entry.amount === 70000))
})

test('§9 1.1–1.2: three menu groups and configured options reach the integration API', { timeout: 10000 }, async t => {
  const { owner, partner } = await startOwnerApi(t)
  const groups = []
  for (const name of ['Món chính', 'Món thêm', 'Thức uống']) {
    groups.push(await owner('groups', { name }))
  }

  const item = {
    name: 'Bún riêu',
    groupId: groups[0].id,
    price: 50000,
    available: true,
    sizes: [{ name: 'Thường', surcharge: 0 }, { name: 'Lớn', surcharge: 10000 }],
    toppings: [
      { name: 'Thêm chả', surcharge: 5000, available: true },
      { name: 'Thêm đậu', surcharge: 3000, available: true },
    ],
  }
  const created = await owner('items', item)
  const changed = {
    ...item,
    available: false,
    toppings: [{ ...item.toppings[0], available: false }, item.toppings[1]],
  }
  await owner('items/' + created.id, changed)

  const menu = await partner('menu')
  assert.deepEqual(menu.groups, groups)
  assert.deepEqual(menu.items, [{ id: created.id, ...changed }])
})

test('§9 3.1–3.3: customer order reaches the kitchen, then emits confirmation or rejection and refund events', { timeout: 10000 }, async t => {
  const { owner, partner, action } = await startOwnerApi(t)
  await owner('shop/mode', { mode: 'OPEN' })
  const lines = [
    { name: 'Bún riêu', size: 'Lớn', toppings: ['Thêm chả'], quantity: 1, note: 'Không cay' },
    { name: 'Bún riêu', size: 'Thường', toppings: [], quantity: 1, note: 'Dị ứng đậu phộng' },
  ]
  const checkout = { id: 'customer-cod', payment: 'COD', total: 90000, address: 'Quận 2', lines }
  await partner('orders', checkout)
  const pending = (await owner('dashboard')).orders.find(order => order.id === checkout.id)
  assert.equal(pending.status, 'PENDING')
  assert.deepEqual(pending.lines, lines)
  assert.equal((await action(checkout.id, 'accept')).status, 'CONFIRMED')
  assert.equal((await action(checkout.id, 'pack')).status, 'PACKED')

  const online = { ...checkout, id: 'customer-online', payment: 'ONLINE', paid: true, paymentReference: 'txn-test' }
  await partner('orders', online)
  await action(online.id, 'reject', { reason: 'Hết chả cá' })
  const rejected = await partner('orders/' + online.id)
  assert.equal(rejected.status, 'REJECTED')
  assert.equal(rejected.reason, 'Hết chả cá')
  assert.equal(rejected.refundStatus, 'REQUESTED')
  await partner('orders/' + online.id + '/refund', { status: 'REFUNDED' })
  assert.equal((await partner('orders/' + online.id)).refundStatus, 'REFUNDED')

  const events = await partner('events')
  assert.ok(events.some(entry => entry.orderId === checkout.id &&
    entry.status === 'CONFIRMED' && entry.message === 'Quán đang chuẩn bị món'))
  assert.ok(events.some(entry => entry.orderId === online.id &&
    entry.status === 'REJECTED' && entry.message === 'Hết chả cá'))
  assert.ok(events.some(entry => entry.orderId === online.id &&
    entry.type === 'REFUND_REQUESTED' && entry.amount === online.total))
})

test('§9 3.4: busy shop rejects checkout and stores weekly and special-day hours', { timeout: 10000 }, async t => {
  const { owner, partner } = await startOwnerApi(t)
  await owner('shop/mode', { mode: 'OPEN' })
  const before = Date.now()
  const busy = await owner('shop/mode', { mode: 'BUSY', minutes: 15 })
  assert.ok(busy.busyUntil >= before + 15 * 60_000)
  assert.ok(busy.busyUntil <= Date.now() + 15 * 60_000)
  assert.equal((await partner('menu')).shop.status, 'BUSY')
  await partner('orders', {
    id: 'order-while-busy',
    payment: 'COD',
    total: 50000,
    address: 'Quận 2',
    lines: [{ name: 'Bún riêu', size: 'Thường', toppings: [], quantity: 1 }],
  }, 409)

  const weeklyHours = { from: '09:00', to: '20:00' }
  const holiday = '2026-12-25'
  const holidayHours = { from: '11:00', to: '15:00' }
  await owner('shop/schedule', { day: 1, hours: weeklyHours })
  await owner('shop/schedule', { date: holiday, hours: holidayHours })
  const { shop } = await partner('menu')
  assert.deepEqual(shop.week[1], weeklyHours)
  assert.deepEqual(shop.overrides[holiday], holidayHours)
  await owner('shop/schedule', { date: holiday, reset: true })
  assert.equal(Object.hasOwn((await partner('menu')).shop.overrides, holiday), false)
})

test('§9 4.1–4.2, 5.2: dispatch a late order, update driver via webhook and record all four delivery stages', { timeout: 10000 }, async t => {
  const createdAt = Date.now() - 46 * 60_000
  const order = {
    id: 'late-order', status: 'PACKED', payment: 'COD', paid: false, total: 70000,
    address: 'Quận 2', note: 'Gọi trước', lines: [], createdAt, updatedAt: createdAt,
  }
  const { call, owner, partner, action } = await startOwnerApi(t, { initialState: {
    shop: { address: 'Quận 1', latitude: 10.77, longitude: 106.69, mode: 'OPEN', busyUntil: 0 },
    groups: [], items: [], orders: [order], events: [],
  } })
  assert.equal((await owner('dashboard')).orders[0].late, false)
  const dispatched = await action(order.id, 'dispatch')
  assert.equal(dispatched.status, 'FINDING_DRIVER')
  assert.equal((await owner('dashboard')).orders[0].late, true)

  const token = 'test-webhook'
  const driver = { name: 'Tài xế sandbox mẫu', phone: '0901234567', plate: '59A1-123.45' }
  const webhook = (status, details) => call('/shipping/webhook', {
    token, body: { shipmentId: dispatched.shipmentId, status, driver: details },
  })
  await webhook('DRIVER_ASSIGNED', driver)
  const assigned = await partner('orders/' + order.id)
  assert.equal(assigned.status, 'FINDING_DRIVER')
  assert.deepEqual(assigned.driver, driver)

  const stages = ['DRIVER_ARRIVED', 'PICKED_UP', 'DELIVERING', 'DELIVERED']
  for (const status of stages) {
    await webhook(status)
    assert.equal((await partner('orders/' + order.id)).status, status)
  }
  await webhook('PICKED_UP')
  const events = await partner('events')
  assert.deepEqual(events.filter(entry => entry.orderId === order.id && stages.includes(entry.status))
    .map(entry => entry.status), stages)
  const delivered = (await owner('dashboard')).orders[0]
  assert.equal(delivered.status, 'DELIVERED')
  assert.equal(delivered.late, false)
})

test('§9 4.1: dispatch sends addresses and note, with zero COD for paid online orders', { timeout: 10000 }, async t => {
  const { action, dispatchRequests } = await startOwnerApi(t, { recordDispatch: true })
  for (const id of ['demo-1', 'demo-2']) {
    await action(id, 'accept')
    await action(id, 'pack')
    assert.equal((await action(id, 'dispatch')).status, 'FINDING_DRIVER')
  }

  const request = {
    pickupAddress: '12 Nguyễn Trãi, TP.HCM',
    deliveryAddress: '25 Lê Lợi, TP.HCM',
    note: 'Gọi khi đến',
  }
  assert.deepEqual(await dispatchRequests(), [
    { ...request, cod: 70000 },
    { ...request, cod: 0 },
  ])
})

test('3.1: customer checkout reaches the owner and confirmation survives a later status', { timeout: 10000 }, async t => {
  const { call, owner, action } = await startOwnerApi(t, { seedOrders: false })
  const token = randomUUID()
  const path = '/customer/orders/customer-checkout'
  const body = {
    id: 'customer-checkout', payment: 'COD', subtotal: 50000, shippingFee: 15000,
    discountAmount: 5000, total: 60000, voucherCode: 'GIAM10', address: 'Quận 2',
    lines: [{ name: 'Bún riêu', size: 'Lớn', toppings: ['Chả'], quantity: 1, note: 'Không cay' }],
  }
  await owner('vouchers', {
    code: 'GIAM10', type: 'PERCENT', discountValue: 10,
    minOrderAmount: 0, expiresAt: Date.now() + 60000, usageLimit: 1,
  })
  assert.deepEqual((await owner('dashboard')).orders, [])
  await owner('shop/mode', { mode: 'CLOSED' })
  await call('/customer/orders', { token, body, status: 409 })
  assert.equal((await owner('dashboard')).vouchers[0].timesUsed, 0)
  await owner('shop/mode', { mode: 'OPEN' })
  const pending = await call('/customer/orders', { token, body })
  assert.equal(pending.status, 'PENDING')
  assert.equal(pending.confirmed, false)
  assert.deepEqual(await call('/customer/orders', { token, body }), pending)
  const dashboard = await owner('dashboard')
  assert.equal(dashboard.orders.length, 1)
  assert.deepEqual(dashboard.orders[0].lines, body.lines)
  assert.equal(dashboard.orders[0].customerKey, undefined)
  assert.equal(dashboard.vouchers[0].timesUsed, 1)
  await call(path, { token: randomUUID(), status: 404 })
  await action(body.id, 'accept')
  assert.equal((await call(path, { token })).status, 'CONFIRMED')
  await action(body.id, 'pack')
  const packed = await call(path, { token })
  assert.equal(packed.status, 'PACKED')
  assert.equal(packed.confirmed, true)
})

test('3.4: customer sees all busy durations, and date exceptions control checkout availability', { timeout: 10000 }, async t => {
  const { call, owner } = await startOwnerApi(t)
  await owner('shop/mode', { mode: 'OPEN' })
  assert.equal((await call('/shop/status')).status, 'OPEN')
  for (const minutes of [15, 30, 60, 1440]) {
    const before = Date.now()
    await owner('shop/mode', { mode: 'BUSY', minutes })
    const busy = await call('/shop/status')
    assert.equal(busy.status, 'BUSY')
    assert.ok(busy.busyUntil >= before + minutes * 60_000)
  }
  await owner('shop/mode', { mode: 'SCHEDULE' })
  const { day, date } = localTime(Date.now())
  const hours = { from: '08:00', to: '21:00' }
  assert.deepEqual((await owner('shop/schedule', { day, hours })).week[day], hours)
  await owner('shop/schedule', { date, hours: null })
  assert.deepEqual(await call('/shop/status'), { status: 'CLOSED', busyUntil: 0 })
  const body = {
    id: 'schedule-checkout', payment: 'COD', subtotal: 45000, shippingFee: 15000, discountAmount: 0,
    total: 60000, address: 'Quận 3', lines: [{ name: 'Món', size: 'Thường', toppings: [], quantity: 1 }],
  }
  await call('/customer/orders', { token: randomUUID(), body, status: 409 })
  const restored = await owner('shop/schedule', { date, reset: true })
  assert.equal(Object.hasOwn(restored.overrides, date), false)
})
