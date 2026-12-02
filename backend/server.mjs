import express from 'express'
import { randomUUID, timingSafeEqual } from 'node:crypto'
import { readFileSync, writeFileSync, renameSync } from 'node:fs'
import { advanceDelivery, deliveryStatuses, coordinates, integer, reject, scheduleEntry, shopStatus, text } from './domain.mjs'
import { HttpShippingProvider, MockShippingProvider } from './shipping.mjs'
import { LalamoveProvider, lalamoveStage } from './lalamove.mjs'
import { integrationsFromEnvironment } from './integrations.mjs'
import { voucherCode, voucherDiscount, voucherFields } from './vouchers.mjs'

const demo = process.env.OWNER_DEMO !== '0'
const password = process.env.OWNER_PASSWORD || 'khang-demo'
const webhookSecret = process.env.SHIPPING_WEBHOOK_SECRET
const integrationToken = process.env.INTEGRATION_TOKEN

const statePath = process.env.OWNER_STATE_FILE || 'owner-state.json'
const lalamove = process.env.LALAMOVE_API_KEY || process.env.LALAMOVE_API_SECRET
  ? new LalamoveProvider({
      key: process.env.LALAMOVE_API_KEY, secret: process.env.LALAMOVE_API_SECRET,
      market: process.env.LALAMOVE_MARKET, serviceType: process.env.LALAMOVE_SERVICE_TYPE,
    })
  : null
const provider = lalamove ?? (process.env.SHIPPING_ADAPTER_URL
  ? new HttpShippingProvider(process.env.SHIPPING_PROVIDER, process.env.SHIPPING_ADAPTER_URL, process.env.SHIPPING_ADAPTER_TOKEN)
  : demo ? new MockShippingProvider() : null)
const integrations = integrationsFromEnvironment()
const sessions = new Map()
const ordersBeingDispatched = new Set()
const quotes = new Map()
const shipmentsBeingSynced = new Map()
const lalamoveWebhookSecret = process.env.LALAMOVE_WEBHOOK_SECRET
const sandboxPollInterval = 15000

function seed() {
  const now = Date.now()
  return {
    shop: {
      name: demo ? 'Quán Bún Riêu' : '', phone: demo ? '0900000000' : '',
      address: demo ? '12 Nguyễn Trãi, TP.HCM' : '',
      ...(demo ? { latitude: 10.767, longitude: 106.692 } : {}), mode: 'SCHEDULE', busyUntil: 0,
      week: Array.from({ length: 7 }, () => ({ from: '08:00', to: '21:00' })),
      overrides: {},
    },
    groups: [], items: [], events: [],
    orders: demo && process.env.OWNER_SEED_ORDERS !== '0' ? ['COD', 'ONLINE'].map((payment, index) => ({
      id: 'demo-' + (index + 1), status: 'PENDING', payment, paid: payment === 'ONLINE',
      total: 70000, address: '25 Lê Lợi, TP.HCM', note: 'Gọi khi đến', createdAt: now, updatedAt: now,
      lines: [{ name: 'Bún riêu', size: 'Tô lớn', toppings: ['Thêm chả'], quantity: 1, note: 'Dị ứng đậu phộng' }],
    })) : [],
  }
}

let state
try {
  state = JSON.parse(readFileSync(statePath, 'utf8'))
} catch (error) {
  if (error.code !== 'ENOENT') throw error
  state = seed()
}

state.vouchers ??= []
state.voucherRedemptions ??= []

const legacyStatuses = { PREPARING: 'CONFIRMED', DISPATCHED: 'FINDING_DRIVER' }
for (const row of [...state.orders, ...state.events]) {
  if (Object.hasOwn(legacyStatuses, row.status)) row.status = legacyStatuses[row.status]
}
for (const order of state.orders) {
  if (order.status === 'DRIVER_ASSIGNED') order.status = 'FINDING_DRIVER'
}
for (const item of state.items) {
  for (const topping of item.toppings) topping.available ??= true
}

function save() {
  writeFileSync(statePath + '.tmp', JSON.stringify(state, null, 2), { mode: 0o600 })
  renameSync(statePath + '.tmp', statePath)
}

function secureEquals(actual, expected) {
  if (typeof actual !== 'string' || !expected) return false
  const a = Buffer.from(actual)
  const b = Buffer.from(expected)
  return a.length === b.length && timingSafeEqual(a, b)
}

function bearer(req) {
  return req.headers.authorization?.replace(/^Bearer /, '')
}

async function json(req) {
  let raw = ''
  for await (const chunk of req.setEncoding('utf8')) {
    raw += chunk
    if (Buffer.byteLength(raw) > 65536) reject('Dữ liệu quá lớn', 413)
  }
  try {
    const body = JSON.parse(raw || '{}')
    if (!body || typeof body !== 'object' || Array.isArray(body)) reject('Cần JSON object')
    return body
  } catch {
    reject('JSON không hợp lệ')
  }
}

function event(order, type, data = {}) {
  state.events.push({ id: randomUUID(), orderId: order.id, type, at: Date.now(), ...data })
}

function walletBalance(orders) {
  return orders.reduce((balance, order) =>
    balance - (order.demoWalletRefundedAt == null ? order.demoWalletDebit ?? 0 : 0), 500_000)
}

function refundAmount(order) {
  return order.demoWalletRefundedAt == null ? undefined : order.demoWalletDebit
}

function rejectOwnerOrder(order, body, now) {
  if (order.status === 'REJECTED') return order
  if (order.status !== 'PENDING') reject('Đơn đã được xử lý', 409)
  const reason = text(body.reason, 'Lý do từ chối')
  const rejected = { ...order, status: 'REJECTED', reason, updatedAt: now }
  const eventCount = state.events.length
  event(rejected, 'ORDER_STATUS', { status: rejected.status, message: reason })
  if (order.demoWalletDebit != null) {
    rejected.demoWalletRefundedAt = now
    rejected.refundStatus = 'REFUNDED'
    event(rejected, 'REFUND_STATUS', { status: 'REFUNDED', amount: order.demoWalletDebit })
  } else if (order.paid && order.payment === 'ONLINE') {
    rejected.refundStatus = 'REQUESTED'
    event(rejected, 'REFUND_REQUESTED', { amount: order.total })
  }

  const index = state.orders.indexOf(order)
  state.orders[index] = rejected
  try {
    save()
  } catch (error) {
    state.orders[index] = order
    state.events.length = eventCount
    throw error
  }
  return rejected
}

function ownerOrderView(order) {
  const { customerKey, customerToken, paymentReference, shippingQuote,
    demoWalletDebit, demoWalletRefundedAt, ...visible } = order
  return { ...visible, demoRefundAmount: refundAmount(order) }
}

function orderById(id) {
  const order = state.orders.find(row => row.id === id)
  if (!order) reject('Không tìm thấy đơn', 404)
  return order
}

function matching(id, list) {
  const row = list.find(entry => entry.id === id)
  if (!row) reject('Không tìm thấy dữ liệu', 404)
  return row
}

function options(entries, label, minimum, availability = false) {
  if (!Array.isArray(entries) || entries.length < minimum || entries.length > 30) {
    reject(label + ' không hợp lệ')
  }
  const mapped = entries.map(entry => ({
    name: text(entry?.name, label, 80), surcharge: integer(entry?.surcharge, 'Phụ thu'),
    ...(availability ? { available: entry?.available !== false } : {}),
  }))
  if (new Set(mapped.map(entry => entry.name)).size !== mapped.length) reject(label + ' bị trùng')
  return mapped
}

function pickupPoint() {
  return {
    address: text(state.shop.address, 'Địa chỉ quán', 500),
    ...coordinates(state.shop.latitude, state.shop.longitude),
  }
}

function samePoint(first, second) {
  return first.address === second.address && first.latitude === second.latitude &&
    first.longitude === second.longitude
}

async function dispatchSandbox(order) {
  if (order.dispatchUncertain) reject('Cần đối soát chuyến trong Lalamove Portal trước khi gọi lại', 409)
  if (!order.paid) reject('Chưa cấu hình thu hộ COD cho Lalamove Sandbox', 409)
  if (!order.deliveryCoordinates || !order.customerName || !order.customerPhone) {
    reject('Đơn thiếu tọa độ hoặc thông tin liên hệ người nhận', 409)
  }
  const pickup = pickupPoint()
  const delivery = { address: order.address, ...order.deliveryCoordinates }
  const stored = order.shippingQuote
  if (!stored) reject('Đơn cần được đặt bằng báo giá Lalamove Sandbox', 409)
  if (!samePoint(stored.pickup, pickup)) reject('Địa chỉ lấy hàng đã đổi sau khi khách đặt đơn', 409)
  const quote = stored.expiresAt > Date.now() ? stored : await lalamove.quote(pickup, delivery)
  if (quote.fee !== order.shippingFee) reject('Báo giá đã đổi. Cần xác nhận lại phí với khách trước khi giao.', 409)

  const request = {
    quote,
    pickupName: text(state.shop.name, 'Tên người gửi', 100),
    pickupPhone: lalamove.phone(text(state.shop.phone, 'SĐT người gửi', 32), 'SĐT người gửi'),
    deliveryName: order.customerName,
    deliveryPhone: lalamove.phone(order.customerPhone, 'SĐT người nhận'),
    cod: 0,
    note: order.note,
  }
  // Preserve an ambiguous attempt across restarts. A timeout can occur after Lalamove creates a trip.
  order.dispatchUncertain = true
  try {
    save()
  } catch (error) {
    delete order.dispatchUncertain
    throw error
  }
  try {
    const shipment = await lalamove.dispatch(request)
    order.shippingProvider = 'lalamove'
    delete order.dispatchUncertain
    return shipment
  } catch (error) {
    if (error.providerStatus >= 400 && error.providerStatus < 500 && ![408, 409].includes(error.providerStatus)) {
      delete order.dispatchUncertain
      save()
      throw error
    }
    reject('Chưa rõ Lalamove đã tạo chuyến hay chưa. Kiểm tra Portal trước khi thử lại.', 502)
  }
}

async function updateSandboxShipment(order, eventType) {
  const snapshot = await lalamove.getOrder(order.shipmentId)
  const now = Date.now()
  let stage = lalamoveStage(snapshot.status)
  if (eventType === 'DRIVER_ARRIVED' && snapshot.status === 'ON_GOING') stage = 'DRIVER_ARRIVED'
  if (snapshot.status === 'PICKED_UP') {
    // Sandbox can report PICKED_UP throughout transit. Keep pickup visible before marking transit.
    const pickupAlreadyObserved = order.status === 'PICKED_UP' && order.providerStatus === 'PICKED_UP'
    if (eventType === 'DELIVERING' ||
        (pickupAlreadyObserved && now - (order.pickedUpAt ?? order.updatedAt) >= sandboxPollInterval)) {
      stage = 'DELIVERING'
    }
  }
  let changed = order.providerStatus !== snapshot.status
  order.providerStatus = snapshot.status
  if (snapshot.driverId && (!order.driver?.name || !order.driver?.phone || !order.driver?.plate ||
      snapshot.driverId !== order.providerDriverId)) {
    try {
      const driver = await lalamove.getDriver(order.shipmentId, snapshot.driverId)
      if (JSON.stringify(driver) !== JSON.stringify(order.driver)) {
        order.driver = driver
        changed = true
      }
      order.providerDriverId = snapshot.driverId
    } catch {
      // Driver data can become available after the first status update.
    }
  }
  if (stage === 'DRIVER_ASSIGNED' && order.status === 'FINDING_DRIVER' && !order.driverAssigned) {
    order.driverAssigned = true
    event(order, 'ORDER_STATUS', { status: stage })
    changed = true
  } else if (deliveryStatuses.indexOf(stage) > deliveryStatuses.indexOf(order.status)) {
    order.status = stage
    if (stage === 'PICKED_UP') order.pickedUpAt = now
    event(order, 'ORDER_STATUS', { status: stage })
    changed = true
  }
  if (changed) {
    order.updatedAt = now
    save()
  }
}

function syncSandboxShipment(order, eventType) {
  const existing = shipmentsBeingSynced.get(order.id)
  if (existing) return eventType ? existing.then(() => syncSandboxShipment(order, eventType)) : existing
  const pending = updateSandboxShipment(order, eventType).finally(() => shipmentsBeingSynced.delete(order.id))
  shipmentsBeingSynced.set(order.id, pending)
  return pending
}

async function ownerOrderAction(order, action, body) {
  const now = Date.now()
  switch (action) {
    case 'accept':
      if (order.status !== 'PENDING') reject('Đơn đã được xử lý', 409)
      order.status = 'CONFIRMED'
      event(order, 'ORDER_STATUS', { status: order.status, message: 'Quán đang chuẩn bị món' })
      break
    case 'reject':
      return rejectOwnerOrder(order, body, now)
    case 'pack':
      if (order.status !== 'CONFIRMED') reject('Đơn chưa được xác nhận', 409)
      order.status = 'PACKED'
      break
    case 'dispatch':
      if (!provider) reject('Chưa cấu hình đối tác vận chuyển', 503)
      if (order.status !== 'PACKED' || ordersBeingDispatched.has(order.id)) reject('Đơn chưa sẵn sàng gọi shipper', 409)
      ordersBeingDispatched.add(order.id)
      try {
        const shipment = lalamove ? await dispatchSandbox(order) : await provider.dispatch({
          orderId: order.id, pickupAddress: state.shop.address, deliveryAddress: order.address,
          pickupCoordinates: coordinates(state.shop.latitude, state.shop.longitude),
          deliveryCoordinates: order.deliveryCoordinates,
          cod: order.paid ? 0 : order.total, note: order.note,
        })
        const dispatched = { ...order, shipmentId: text(shipment.shipmentId, 'Mã chuyến giao'), status: 'FINDING_DRIVER' }
        if (shipment.driver && advanceDelivery(dispatched, 'DRIVER_ASSIGNED', shipment.driver, now)) {
          event(order, 'ORDER_STATUS', { status: 'DRIVER_ASSIGNED', driver: dispatched.driver })
        }
        Object.assign(order, dispatched)
      } finally {
        ordersBeingDispatched.delete(order.id)
      }
      break
    case 'demo-next': {
      if (!demo || lalamove || provider instanceof HttpShippingProvider) reject('Không tìm thấy thao tác', 404)
      const index = deliveryStatuses.indexOf(order.status)
      const next = deliveryStatuses[index + 1]
      if (index < 0 || !next) reject('Đơn không còn bước giao tiếp theo', 409)
      if (advanceDelivery(order, next, null, now)) event(order, 'ORDER_STATUS', { status: order.status })
      break
    }
    default: reject('Không tìm thấy thao tác', 404)
  }
  order.updatedAt = now
  save()
  return order
}

function newOrder(body, orderId, now) {
  if (shopStatus(state.shop, now) !== 'OPEN') reject('Quán chưa nhận đơn', 409)
  if (!Array.isArray(body.lines) || !body.lines.length || body.lines.length > 100) reject('Thiếu dòng món')
  if (!['COD', 'ONLINE'].includes(body.payment) || (body.payment === 'ONLINE' && body.paid !== true)) {
    reject('Trạng thái thanh toán không hợp lệ')
  }
  const lines = body.lines.map(line => ({
    name: text(line?.name, 'Tên món'), size: text(line?.size, 'Kích cỡ'),
    toppings: options(Array.isArray(line?.toppings) ? line.toppings.map(name => ({ name, surcharge: 0 })) : null, 'Món thêm', 0).map(row => row.name),
    quantity: integer(line?.quantity, 'Số lượng', 1, 100), note: String(line?.note ?? '').slice(0, 500),
  }))
  const order = {
    id: orderId, status: 'PENDING', payment: body.payment, paid: body.payment === 'ONLINE',
    total: integer(body.total, 'Tổng tiền'), address: text(body.address, 'Địa chỉ giao', 500),
    note: String(body.note ?? '').slice(0, 500), lines, createdAt: now, updatedAt: now,
  }
  if (body.customerToken) order.customerToken = text(body.customerToken, 'FCM token', 4096)
  if (body.paymentReference) order.paymentReference = text(body.paymentReference, 'Mã thanh toán', 500)
  if (body.deliveryCoordinates) {
    order.deliveryCoordinates = coordinates(body.deliveryCoordinates.latitude, body.deliveryCoordinates.longitude)
  }
  return order
}

function checkoutItems(order, lines) {
  if (!lines.some(line => line.menuItemId)) return null
  return order.lines.map((line, index) => {
    const item = state.items.find(row => row.id === lines[index].menuItemId)
    const size = item?.sizes.find(option => option.name === line.size)
    const toppings = line.toppings.map(name => item?.toppings.find(option => option.name === name && option.available))
    if (!item?.available || !size || toppings.some(option => !option)) {
      reject('Thực đơn đã thay đổi. Vui lòng cập nhật giỏ hàng.', 409)
    }
    return {
      menuItemId: item.id, menuItemName: item.name, basePrice: item.price,
      size, toppings, note: line.note, quantity: line.quantity,
    }
  })
}

function customerOrderView(order) {
  const confirmed = state.events.some(entry => entry.orderId === order.id && entry.status === 'CONFIRMED')
  return {
    id: order.id, status: order.status, confirmed, updatedAt: order.updatedAt,
    reason: order.reason, refundStatus: order.refundStatus, demoRefundAmount: refundAmount(order), driver: order.driver,
    providerStatus: order.providerStatus, createdAt: order.createdAt,
    address: order.address, note: order.note, customerName: order.customerName, customerPhone: order.customerPhone,
    items: order.checkoutItems, subtotal: order.subtotal, shippingFee: order.shippingFee,
    discountAmount: order.discountAmount, voucherCode: order.voucherCode, total: order.total,
    payment: order.payment, paid: order.paid, rating: order.rating, reviewComment: order.reviewComment,
  }
}

async function route(req) {
  const url = new URL(req.url, 'http://localhost')
  const [area, resource, id, action] = url.pathname.split('/').slice(1).map(decodeURIComponent)
  const method = req.method
  const now = Date.now()

  if (url.pathname === '/health' && method === 'GET') return { ok: true }
  if (url.pathname === '/shipping/config' && method === 'GET') {
    return { provider: lalamove ? 'lalamove' : 'demo', supportsCod: !lalamove }
  }
  if (url.pathname === '/shipping/quote' && method === 'POST') {
    if (!lalamove) reject('Chưa cấu hình Lalamove Sandbox', 503)
    const body = await json(req)
    const delivery = {
      address: text(body.address, 'Địa chỉ giao', 500),
      ...coordinates(body.latitude, body.longitude),
    }
    const pickup = pickupPoint()
    for (const [id, quote] of quotes) if (quote.expiresAt <= now) quotes.delete(id)
    if (quotes.size >= 2000) reject('Máy chủ đang có quá nhiều báo giá. Vui lòng thử lại sau.', 503)
    const quote = await lalamove.quote(pickup, delivery)
    const quoteId = randomUUID()
    quotes.set(quoteId, { ...quote, pickup, delivery })
    const { fee, distanceKm, expiresAt } = quote
    return { quoteId, fee, distanceKm, expiresAt, provider: 'lalamove' }
  }
  if (area === 'shipping' && resource === 'lalamove' && id && !action && method === 'POST') {
    if (!lalamove || !secureEquals(id, lalamoveWebhookSecret)) reject('Webhook chưa xác thực', 401)
    const body = await json(req)
    const shipmentId = String(body.data?.order?.orderId ?? '')
    const order = state.orders.find(row => row.shippingProvider === 'lalamove' && row.shipmentId === shipmentId)
    if (order) await syncSandboxShipment(order, body.eventType)
    return { ok: true }
  }
  if (url.pathname === '/shop/status' && method === 'GET') {
    const status = shopStatus(state.shop, now)
    return { status, busyUntil: status === 'BUSY' ? state.shop.busyUntil : 0 }
  }
  if (demo && area === 'customer' && ['orders', 'notifications'].includes(resource)) {
    const key = text(bearer(req), 'Khóa đơn', 100)
    if (!/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(key)) reject('Khóa đơn không hợp lệ', 401)
    if (resource === 'notifications' && method === 'POST' && !id) {
      const body = await json(req)
      const token = text(body.token, 'Token FCM', 4096)
      const own = state.orders.filter(row => secureEquals(key, row.customerKey) && row.customerToken !== token)
      for (const order of own) order.customerToken = token
      if (own.length) save()
      return { ok: true }
    }
    if (resource !== 'orders') reject('Không tìm thấy đường dẫn', 404)
    if (method === 'GET' && !id) {
      const orders = state.orders.filter(row => secureEquals(key, row.customerKey))
      return { orders: orders.map(customerOrderView), walletBalance: walletBalance(orders) }
    }
    if (id) {
      const order = state.orders.find(row => row.id === id && secureEquals(key, row.customerKey))
      if (!order) reject('Không tìm thấy đơn', 404)
      if (method === 'GET' && !action) return customerOrderView(order)
      if (method === 'POST' && action === 'review') {
        if (order.status !== 'DELIVERED') reject('Chỉ đánh giá đơn đã giao', 409)
        if (order.rating) reject('Đơn đã được đánh giá', 409)
        const body = await json(req)
        const rating = integer(body.rating, 'Số sao', 1, 5)
        if (order.rating) reject('Đơn đã được đánh giá', 409)
        order.rating = rating
        order.reviewComment = typeof body.comment === 'string' ? body.comment.trim().slice(0, 1000) : ''
        try {
          save()
        } catch (error) {
          delete order.rating
          delete order.reviewComment
          throw error
        }
        return customerOrderView(order)
      }
    }
    if (method === 'POST' && !id) {
      const body = await json(req)
      const orderId = text(body.id, 'Mã đơn', 100)
      const orders = state.orders.filter(row => secureEquals(key, row.customerKey))
      const balance = walletBalance(orders)
      const existing = state.orders.find(row => row.id === orderId)
      if (existing) {
        if (!secureEquals(key, existing.customerKey)) reject('Mã đơn đã được sử dụng', 409)
        return { ...customerOrderView(existing), walletBalance: balance }
      }

      const order = newOrder(body, orderId, Date.now())
      const subtotal = integer(body.subtotal, 'Tổng tiền món')
      const fee = integer(body.shippingFee, 'Phí giao hàng')
      if (lalamove) {
        if (!order.paid) reject('Chưa cấu hình thu hộ COD cho Lalamove Sandbox', 409)
        const quote = quotes.get(body.quoteId)
        if (!quote || quote.expiresAt <= Date.now() || quote.fee !== fee ||
            quote.delivery.address !== order.address || !samePoint(quote.pickup, pickupPoint())) {
          reject('Báo giá không còn hiệu lực. Hãy lấy báo giá mới.', 409)
        }
        order.shippingQuote = quote
        order.deliveryCoordinates = coordinates(quote.delivery.latitude, quote.delivery.longitude)
        order.customerName = text(body.customerName, 'Tên người nhận', 100)
        order.customerPhone = text(body.customerPhone, 'SĐT người nhận', 32)
      }
      order.shippingFee = fee
      order.checkoutItems = checkoutItems(order, body.lines)
      if (order.checkoutItems) {
        const currentSubtotal = order.checkoutItems.reduce((sum, item) => sum + item.quantity *
          (item.basePrice + item.size.surcharge + item.toppings.reduce((extra, option) => extra + option.surcharge, 0)), 0)
        if (currentSubtotal !== subtotal) reject('Giá món đã thay đổi. Vui lòng cập nhật giỏ hàng.', 409)
      } else if (lalamove) {
        reject('Thiếu mã món của thực đơn', 400)
      }
      order.subtotal = subtotal
      const discount = integer(body.discountAmount, 'Giảm giá')
      const voucher = body.voucherCode && state.vouchers.find(row => row.code === voucherCode(body.voucherCode))
      if (body.voucherCode && !voucher) reject('Mã voucher không tồn tại', 404)
      const amount = voucher ? voucherDiscount(voucher, subtotal, Date.now()) : 0
      if (discount !== amount || order.total !== subtotal - amount + fee) {
        reject('Tổng tiền hoặc mức giảm đã đổi. Vui lòng kiểm tra lại giỏ hàng.', 409)
      }
      if (order.payment === 'ONLINE' && order.paid) {
        if (balance < order.total) reject('Số dư ví demo không đủ (' + balance + 'đ)', 409)
        order.demoWalletDebit = order.total
      }
      order.customerKey = key
      order.discountAmount = discount
      if (voucher) order.voucherCode = voucher.code
      if (voucher) voucher.timesUsed++
      state.orders.unshift(order)
      try {
        save()
      } catch (error) {
        state.orders.shift()
        if (voucher) voucher.timesUsed--
        throw error
      }
      if (lalamove) quotes.delete(body.quoteId)
      return { ...customerOrderView(order), walletBalance: balance - (order.demoWalletDebit ?? 0) }
    }
  }
  if (url.pathname === '/menu' && method === 'GET') {
    return { groups: state.groups, items: state.items }
  }
  if (['/vouchers/validate', '/vouchers/redeem'].includes(url.pathname) && method === 'POST') {
    const redeem = url.pathname === '/vouchers/redeem'
    if (redeem && !demo && !secureEquals(bearer(req), integrationToken)) {
      reject('Chưa xác thực tích hợp', 401)
    }
    const body = await json(req)
    const code = voucherCode(body.code)
    const subtotal = integer(body.subtotal, 'Tổng tiền món')
    const purchaseId = redeem ? text(body.purchaseId, 'Mã giao dịch', 100) : null
    const expectedDiscount = redeem ? integer(body.expectedDiscount, 'Tiền giảm') : null
    const receipt = redeem && state.voucherRedemptions.find(row => row.purchaseId === purchaseId)
    if (receipt) {
      if (receipt.code !== code || receipt.subtotal !== subtotal || receipt.discountAmount !== expectedDiscount) {
        reject('Mã giao dịch đã được sử dụng', 409)
      }
      return receipt
    }
    const voucher = state.vouchers.find(row => row.code === code)
    if (!voucher) reject('Mã voucher không tồn tại', 404)
    const discountAmount = voucherDiscount(voucher, subtotal, Date.now())
    if (!redeem) return { voucher, discountAmount }
    if (discountAmount !== expectedDiscount) reject('Mức giảm đã thay đổi. Vui lòng áp dụng lại mã.', 409)
    const redemption = { purchaseId, code, subtotal, discountAmount }
    voucher.timesUsed++
    state.voucherRedemptions.push(redemption)
    try {
      save()
    } catch (error) {
      state.voucherRedemptions.pop()
      voucher.timesUsed--
      throw error
    }
    return redemption
  }
  if (url.pathname === '/owner/login' && method === 'POST') {
    const body = await json(req)
    if (!secureEquals(body.password, password)) reject('Sai mật khẩu chủ quán', 401)
    for (const [token, expires] of sessions) if (expires <= now) sessions.delete(token)
    const token = randomUUID()
    sessions.set(token, now + 12 * 3600_000)
    return { token }
  }

  if (url.pathname === '/shipping/webhook' && method === 'POST') {
    if (!secureEquals(bearer(req), webhookSecret)) reject('Webhook chưa xác thực', 401)
    const body = await json(req)
    text(body.shipmentId, 'Mã chuyến giao')
    const order = state.orders.find(row => row.shipmentId && row.shipmentId === body.shipmentId)
    if (!order || order.shippingProvider === 'lalamove') reject('Không tìm thấy chuyến giao', 404)
    if (advanceDelivery(order, body.status, body.driver, now)) {
      event(order, 'ORDER_STATUS', { status: body.status, driver: order.driver })
      save()
    }
    return { ok: true }
  }

  if (area === 'integration') {
    if (!secureEquals(bearer(req), integrationToken)) reject('Chưa xác thực tích hợp', 401)
    if (resource === 'events' && method === 'GET') return state.events
    if (resource === 'orders' && method === 'GET' && id) return orderById(id)
    if (resource === 'orders' && method === 'POST' && id && action === 'refund') {
      const order = orderById(id)
      const body = await json(req)
      if (!['REFUNDED', 'FAILED'].includes(body.status)) reject('Kết quả hoàn tiền không hợp lệ')
      if (order.refundStatus === body.status) return order
      if (!['REQUESTED', 'FAILED'].includes(order.refundStatus)) reject('Đơn không chờ hoàn tiền', 409)
      order.refundStatus = body.status
      event(order, 'REFUND_STATUS', { status: body.status })
      save()
      return order
    }
    if (resource === 'orders' && method === 'POST' && !id) {
      const body = await json(req)
      const orderId = text(body.id, 'Mã đơn', 100)
      const existing = state.orders.find(order => order.id === orderId)
      if (existing) return existing
      const order = newOrder(body, orderId, Date.now())
      state.orders.unshift(order)
      save()
      return order
    }
    if (resource === 'menu' && method === 'GET') {
      return { shop: { ...state.shop, status: shopStatus(state.shop, now) }, groups: state.groups, items: state.items }
    }
    reject('Không tìm thấy tích hợp', 404)
  }

  if (area !== 'owner') reject('Không tìm thấy đường dẫn', 404)
  if (!(sessions.get(bearer(req)) > now)) reject('Vui lòng đăng nhập lại', 401)

  if (resource === 'dashboard' && method === 'GET') {
    return {
      shop: { ...state.shop, status: shopStatus(state.shop, now) },
      groups: state.groups, items: state.items, vouchers: state.vouchers, demo: demo && provider instanceof MockShippingProvider,
      orders: state.orders.map(order => ({
        ...ownerOrderView(order), late: deliveryStatuses.includes(order.status) && order.status !== 'DELIVERED'
          && now - order.createdAt >= 45 * 60_000,
      })),
    }
  }
  if (resource === 'orders' && method === 'POST' && id && action) {
    const body = await json(req)
    return ownerOrderView(await ownerOrderAction(orderById(id), action, body))
  }
  if (resource === 'shop' && method === 'POST') {
    const body = await json(req)
    if (id === 'profile') {
      const name = text(body.name, 'Tên quán')
      const phone = text(body.phone, 'Số điện thoại', 32)
      const address = text(body.address, 'Địa chỉ', 500)
      Object.assign(state.shop, { name, phone, address }, coordinates(body.latitude, body.longitude))
    } else if (id === 'mode') {
      if (!['OPEN', 'CLOSED', 'BUSY', 'SCHEDULE'].includes(body.mode)) reject('Trạng thái quán không hợp lệ')
      if (body.mode === 'BUSY' && ![15, 30, 60, 1440].includes(body.minutes)) reject('Thời lượng bận không hợp lệ')
      if (body.mode !== 'BUSY') state.shop.mode = body.mode
      state.shop.busyUntil = body.mode === 'BUSY' ? now + body.minutes * 60_000 : 0
    } else if (id === 'schedule') {
      if (body.date !== undefined) {
        const date = text(body.date, 'Ngày', 10)
        const parsed = new Date(date)
        if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(+parsed) || parsed.toISOString().slice(0, 10) !== date) {
          reject('Ngày phải có định dạng YYYY-MM-DD')
        }
        if (body.reset === true) delete state.shop.overrides[date]
        else state.shop.overrides[date] = scheduleEntry(body.hours)
      } else {
        state.shop.week[integer(body.day, 'Ngày trong tuần', 0, 6)] = scheduleEntry(body.hours)
      }
    } else reject('Không tìm thấy thao tác', 404)
    save()
    return state.shop
  }
  if (resource === 'vouchers' && !action) {
    if (method === 'DELETE' && id) {
      const row = matching(id, state.vouchers)
      state.vouchers.splice(state.vouchers.indexOf(row), 1)
      save()
      return { ok: true }
    }
    if (method === 'POST') {
      const fields = voucherFields(await json(req))
      const existing = id && matching(id, state.vouchers)
      if (state.vouchers.some(row => row.id !== id && row.code === fields.code)) reject('Mã voucher đã tồn tại', 409)
      if (existing && fields.usageLimit < existing.timesUsed) reject('Giới hạn thấp hơn số lượt đã dùng', 409)
      const row = { ...fields, id: existing ? existing.id : randomUUID(), timesUsed: existing ? existing.timesUsed : 0 }
      if (existing) Object.assign(existing, row)
      else state.vouchers.push(row)
      save()
      return row
    }
  }
  if (resource === 'groups' || resource === 'items') {
    const list = state[resource]
    if (method === 'DELETE' && id) {
      const row = matching(id, list)
      if (resource === 'groups' && state.items.some(item => item.groupId === id)) reject('Nhóm vẫn còn món', 409)
      list.splice(list.indexOf(row), 1)
      save()
      return { ok: true }
    }
    if (method === 'POST') {
      const body = await json(req)
      const row = { id: id ? matching(id, list).id : randomUUID(), name: text(body.name, 'Tên') }
      if (resource === 'groups' && list.some(group => group.id !== row.id && group.name.toLowerCase() === row.name.toLowerCase())) {
        reject('Tên nhóm đã tồn tại', 409)
      }
      if (resource === 'items') {
        row.groupId = matching(body.groupId, state.groups).id
        row.price = integer(body.price, 'Giá món')
        row.sizes = options(body.sizes, 'Kích cỡ', 1)
        row.toppings = options(body.toppings, 'Món thêm', 0, true)
        row.available = body.available === true
      }
      if (id) Object.assign(matching(id, list), row)
      else list.push(row)
      save()
      return row
    }
  }
  reject('Không tìm thấy đường dẫn', 404)
}

// Retry failed deliveries without blocking owner requests. The receiver can deduplicate by event ID.
let processingEvents = false
async function deliverEvents() {
  if (processingEvents) return
  processingEvents = true
  try {
    for (const entry of [...state.events]) {
      if (entry.sentAt || entry.retryAt > Date.now()) continue
      const order = orderById(entry.orderId)
      if (entry.type === 'REFUND_REQUESTED' && order.refundStatus !== 'REQUESTED') continue
      const deliver = entry.type === 'ORDER_STATUS' ? integrations.notify
        : entry.type === 'REFUND_REQUESTED' ? integrations.refund : null
      if (!deliver) continue
      try {
        if (await deliver(entry, order)) entry.sentAt = Date.now()
        else continue
      } catch {
        entry.retryAt = Date.now() + 30000
      }
      save()
    }
  } finally {
    processingEvents = false
  }
}
if (integrations.notify || integrations.refund) {
  setInterval(() => deliverEvents().catch(error => console.error(error.message)), 2000).unref()
}

setInterval(() => {
  if (state.shop.busyUntil > 0 && state.shop.busyUntil <= Date.now()) {
    const expired = state.shop.busyUntil
    state.shop.busyUntil = 0
    try {
      save()
    } catch (error) {
      state.shop.busyUntil = expired
      console.error(error.message)
    }
  }
}, 15000).unref()

if (lalamove) setInterval(() => {
  for (const order of state.orders.filter(row =>
    row.shippingProvider === 'lalamove' && row.shipmentId &&
    (row.status !== 'DELIVERED' || !row.driver?.plate) &&
    !['CANCELED', 'CANCELLED', 'REJECTED', 'EXPIRED'].includes(row.providerStatus)
  )) {
    syncSandboxShipment(order).catch(error => console.error('Không đồng bộ được đơn Lalamove:', error.message))
  }
}, sandboxPollInterval).unref()

const app = express()
app.disable('x-powered-by')
app.use(async (req, res) => {
  res.set('Cache-Control', 'no-store')
  try {
    res.json(await route(req))
  } catch (error) {
    if (!error.status) console.error(error)
    res.status(error.status || 500).json({ error: error.status ? error.message : 'Lỗi máy chủ' })
  }
})
const server = app.listen(Number(process.env.PORT || 8787), process.env.OWNER_HOST || '127.0.0.1', () => {
  console.log('Owner API listening on', server.address().port)
})
