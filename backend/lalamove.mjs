import { createHmac } from 'node:crypto'
import { reject } from './domain.mjs'

const sandbox = 'https://rest.sandbox.lalamove.com'

export class LalamoveProvider {
  constructor({ key, secret, market = 'VN', serviceType = 'MOTORCYCLE', request = fetch, clock = Date.now }) {
    if (!key || !secret) throw new Error('Cần cả LALAMOVE_API_KEY và LALAMOVE_API_SECRET')
    this.key = key
    this.secret = secret
    this.market = market
    this.serviceType = serviceType
    this.request = request
    this.clock = clock
  }

  async call(method, path, data) {
    const body = data ? JSON.stringify({ data }) : ''
    const timestamp = this.clock().toString()
    const signature = createHmac('sha256', this.secret)
      .update([timestamp, method, path, '', body].join('\r\n')).digest('hex')
    const response = await this.request(sandbox + path, {
      method,
      headers: {
        Authorization: 'hmac ' + this.key + ':' + timestamp + ':' + signature,
        Market: this.market,
        'Content-Type': 'application/json',
      },
      body: body || undefined,
      redirect: 'error',
      signal: AbortSignal.timeout(10000),
    })
    if (!response.ok) {
      const error = new Error('Lalamove Sandbox trả HTTP ' + response.status)
      error.status = 502
      error.providerStatus = response.status
      throw error
    }
    const { data: result } = await response.json()
    if (!result || typeof result !== 'object') reject('Phản hồi Lalamove không hợp lệ', 502)
    return result
  }

  async quote(pickup, delivery) {
    const stops = [pickup, delivery].map(({ address, latitude, longitude }) => ({
      address,
      coordinates: { lat: String(latitude), lng: String(longitude) },
    }))
    const result = await this.call('POST', '/v3/quotations', {
      serviceType: this.serviceType, language: 'vi_VN', stops,
    })
    const fee = Number(result.priceBreakdown?.total)
    const distance = Number(result.distance?.value)
    const unit = result.distance?.unit?.toLowerCase()
    const expiresAt = Date.parse(result.expiresAt)
    if (!result.quotationId || !result.stops?.[0]?.stopId || !result.stops?.[1]?.stopId ||
        !Number.isSafeInteger(fee) || fee < 0 || !Number.isFinite(distance) || distance < 0 ||
        !['m', 'km'].includes(unit) || result.priceBreakdown?.currency !== 'VND' ||
        !Number.isFinite(expiresAt) || expiresAt <= this.clock()) {
      reject('Báo giá Lalamove thiếu thông tin hợp lệ', 502)
    }
    return {
      quotationId: result.quotationId, fee, distanceKm: unit === 'm' ? distance / 1000 : distance,
      expiresAt, pickupStopId: result.stops[0].stopId, deliveryStopId: result.stops[1].stopId,
    }
  }

  async dispatch({ quote, pickupName, pickupPhone, deliveryName, deliveryPhone, cod, note }) {
    if (cod !== 0) reject('Sandbox Lalamove hiện chỉ hỗ trợ luồng đơn không thu hộ trong app này', 409)
    const result = await this.call('POST', '/v3/orders', {
      quotationId: quote.quotationId,
      sender: { stopId: quote.pickupStopId, name: pickupName, phone: pickupPhone },
      recipients: [{ stopId: quote.deliveryStopId, name: deliveryName, phone: deliveryPhone, remarks: note }],
      isPODEnabled: false,
    })
    if (!result.orderId) reject('Lalamove không trả mã chuyến', 502)
    return { shipmentId: result.orderId }
  }

  getOrder(id) {
    return this.call('GET', '/v3/orders/' + encodeURIComponent(id))
  }

  async getDriver(id, driverId) {
    const data = await this.call('GET', '/v3/orders/' + encodeURIComponent(id) + '/drivers/' + encodeURIComponent(driverId))
    return {
      name: data.name || '',
      phone: data.phone || '',
      plate: data.plateNumber || data.licensePlate || '',
    }
  }
}

export function lalamoveStage(status) {
  switch (status) {
    case 'ON_GOING': return 'DRIVER_ASSIGNED'
    case 'DRIVER_ARRIVED': return 'DRIVER_ARRIVED'
    case 'PICKED_UP': return 'PICKED_UP'
    case 'DELIVERING': return 'DELIVERING'
    case 'COMPLETED': return 'DELIVERED'
    default: return null
  }
}
